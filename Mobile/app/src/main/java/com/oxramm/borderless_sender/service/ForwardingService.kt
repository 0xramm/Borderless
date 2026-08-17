package com.oxramm.borderless_sender.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.view.KeyEvent
import androidx.core.app.NotificationCompat
import androidx.core.content.getSystemService
import com.oxramm.borderless_sender.HotkeyPrefs
import com.oxramm.borderless_sender.MainActivity
import com.oxramm.borderless_sender.R
import com.oxramm.borderless_sender.input.KeycodeMap
import com.oxramm.borderless_sender.net.ForwardingSession
import com.oxramm.borderless_sender.net.Modifiers

private const val KEY_REPEAT_INITIAL_DELAY_MS = 400L
private const val KEY_REPEAT_INTERVAL_MS = 40L

/**
 * Foreground service that owns the TCP/UDP session so the connection survives the phone screen
 * turning off or the app being backgrounded, and shows a persistent notification with a
 * PC/Mobile mode toggle. Also owns the shared key-handling logic (hotkey detection + forwarding)
 * so both MainActivity (foreground) and KeyForwardingAccessibilityService (background) reach the
 * same decision from the same source of truth instead of duplicating/racing.
 */
class ForwardingService : Service() {

    companion object {
        private const val CHANNEL_ID = "borderless_forwarding"
        private const val NOTIFICATION_ID = 1
        const val ACTION_TOGGLE_MODE = "com.oxramm.borderless_sender.TOGGLE_MODE"
    }

    val session = ForwardingSession()
    var forwardingEnabled = false
        private set
    var pcLabel: String = ""
    var onModeChanged: ((Boolean) -> Unit)? = null

    /** Fired whenever the underlying connection drops or auto-reconnects, so the UI can refresh without polling. */
    var onConnectionStateChanged: (() -> Unit)? = null

    /** Set true while KeyForwardingAccessibilityService is bound and active, so MainActivity defers keyboard handling to it instead of double-processing the same event. */
    var accessibilityActive = false

    // Android's normal auto-repeat-while-held is synthesized by the focused window, downstream
    // of where the accessibility key filter intercepts events - once that filter consumes the
    // initial press, the window never sees it and never starts repeating. We own repeat
    // ourselves instead, uniformly for both the foreground and background (accessibility) paths.
    private val repeatHandler = Handler(Looper.getMainLooper())
    private var repeatRunnable: Runnable? = null
    private var repeatingHidUsage: Byte? = null
    private var wakeLock: PowerManager.WakeLock? = null

    // Some keys (observed with Space) can arrive as an ACTION_UP with no matching ACTION_DOWN
    // ever delivered. A lone KEY_UP is a no-op on the receiver (nothing was held), which makes
    // the keystroke silently vanish. Track what we've actually sent DOWN for for so an
    // unmatched UP can be turned into a full synthesized tap instead of doing nothing.
    private val heldHidUsages = mutableSetOf<Byte>()

    private val binder = LocalBinder()

    inner class LocalBinder : Binder() {
        fun getService(): ForwardingService = this@ForwardingService
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_TOGGLE_MODE) toggleMode()
        return START_NOT_STICKY
    }

    /** Promotes the service to foreground with a persistent notification. Call once connected. Starts in Mobile mode - forwarding is opt-in via the hotkey/notification, not automatic. */
    fun start(pcLabel: String) {
        this.pcLabel = pcLabel
        forwardingEnabled = false
        session.onConnectionStateChanged = {
            updateNotification()
            onConnectionStateChanged?.invoke()
        }
        startForeground(NOTIFICATION_ID, buildNotification())
        // Keep the CPU awake for as long as we're connected so keyboard forwarding (via the
        // accessibility path) keeps working with the screen off, not just while foregrounded.
        val pm = getSystemService<PowerManager>()
        wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "borderless:forwarding")
        wakeLock?.acquire()
    }

    fun toggleMode() {
        forwardingEnabled = !forwardingEnabled
        onModeChanged?.invoke(forwardingEnabled)
        updateNotification()
    }

    /**
     * Single decision point for a physical key event: hotkey -> toggle mode (consumed);
     * otherwise forward if currently in PC mode. Returns true if the event was consumed
     * (shouldn't reach the local phone UI), false to let it behave normally.
     */
    fun handleKeyEvent(event: KeyEvent): Boolean {
        if (!session.isConnected) return false

        if (HotkeyPrefs.matches(this, event)) {
            if (event.action == KeyEvent.ACTION_DOWN) toggleMode()
            return true
        }
        if (!forwardingEnabled) return false

        val hidUsage = KeycodeMap.toHidUsage(event.keyCode)
        if (hidUsage != null) {
            val modifiers = Modifiers.fromKeyEvent(event)
            when (event.action) {
                KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) {
                    // Only the genuine first press starts our repeat timer; ignore any
                    // natively-synthesized repeat events (foreground path) since our timer
                    // already covers that ground uniformly.
                    session.sendKeyDown(hidUsage, modifiers)
                    heldHidUsages.add(hidUsage)
                    startKeyRepeat(hidUsage, modifiers)
                }
                KeyEvent.ACTION_UP -> {
                    if (heldHidUsages.remove(hidUsage)) {
                        session.sendKeyUp(hidUsage, modifiers)
                    } else {
                        // Never saw the matching DOWN (observed with Space) - a lone UP is a
                        // no-op on the receiver, so synthesize a full tap instead of dropping
                        // the keystroke entirely.
                        session.sendKeyDown(hidUsage, modifiers)
                        session.sendKeyUp(hidUsage, modifiers)
                    }
                    stopKeyRepeat(hidUsage)
                }
            }
        }
        return true
    }

    private fun startKeyRepeat(hidUsage: Byte, modifiers: Byte) {
        stopKeyRepeatInternal()
        repeatingHidUsage = hidUsage
        val runnable = object : Runnable {
            override fun run() {
                session.sendKeyDown(hidUsage, modifiers)
                repeatHandler.postDelayed(this, KEY_REPEAT_INTERVAL_MS)
            }
        }
        repeatRunnable = runnable
        repeatHandler.postDelayed(runnable, KEY_REPEAT_INITIAL_DELAY_MS)
    }

    private fun stopKeyRepeat(hidUsage: Byte) {
        if (repeatingHidUsage == hidUsage) stopKeyRepeatInternal()
    }

    private fun stopKeyRepeatInternal() {
        repeatRunnable?.let { repeatHandler.removeCallbacks(it) }
        repeatRunnable = null
        repeatingHidUsage = null
    }

    fun updateNotification() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    fun stop() {
        stopKeyRepeatInternal()
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        session.disconnect()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(): Notification {
        val toggleIntent = Intent(this, ForwardingService::class.java).setAction(ACTION_TOGGLE_MODE)
        val togglePendingIntent = PendingIntent.getService(
            this, 0, toggleIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openAppPendingIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val modeLabel = if (forwardingEnabled) "PC" else "Mobile"
        val switchLabel = if (forwardingEnabled) "Switch to Mobile" else "Switch to PC"
        val statusSuffix = if (session.isConnected) "" else " (disconnected)"
        val modeIcon = if (forwardingEnabled) R.drawable.ic_mode_pc else R.drawable.ic_mode_mobile

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(modeIcon)
            .setContentTitle("Borderless - $pcLabel")
            .setContentText("Mode: $modeLabel$statusSuffix")
            .setContentIntent(openAppPendingIntent)
            .addAction(0, switchLabel, togglePendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(CHANNEL_ID, "Borderless forwarding", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onDestroy() {
        stopKeyRepeatInternal()
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        session.disconnect()
        super.onDestroy()
    }
}
