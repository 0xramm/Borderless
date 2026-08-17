package com.oxramm.borderless_sender

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import com.oxramm.borderless_sender.net.DiscoveredHost
import com.oxramm.borderless_sender.net.Discovery
import com.oxramm.borderless_sender.net.MouseButton
import com.oxramm.borderless_sender.service.ForwardingService
import com.oxramm.borderless_sender.service.KeyForwardingAccessibilityService
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private var service: ForwardingService? = null
    private lateinit var statusText: TextView
    private lateinit var statusIcon: ImageView
    private lateinit var root: View
    private lateinit var hostInput: AutoCompleteTextView
    private lateinit var portInput: EditText
    private lateinit var scanButton: Button
    private lateinit var hotkeyButton: Button
    private lateinit var accessibilityButton: Button
    private var lastButtonState = 0
    private var recordingHotkey = false
    private var discoveredHosts: List<DiscoveredHost> = emptyList()

    private val scanExecutor = Executors.newSingleThreadExecutor()

    // Captured pointer deltas arrive as floats; truncating each event to Int drops slow/precise
    // movement entirely (e.g. repeated 0.6px deltas always truncate to 0). Accumulate the
    // fractional remainder and only send whole pixels.
    private var accumX = 0f
    private var accumY = 0f

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            service = (binder as ForwardingService.LocalBinder).getService()
            service?.onModeChanged = { enabled -> runOnUiThread { onModeChanged(enabled) } }
            service?.onConnectionStateChanged = { runOnUiThread { updateStatusText() } }
            updateStatusText()
        }

        override fun onServiceDisconnected(name: ComponentName) {
            service = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        root = findViewById(R.id.root)
        hostInput = findViewById(R.id.hostInput)
        portInput = findViewById(R.id.portInput)
        scanButton = findViewById(R.id.scanButton)
        statusText = findViewById(R.id.statusText)
        statusIcon = findViewById(R.id.statusIcon)
        hotkeyButton = findViewById(R.id.hotkeyButton)
        accessibilityButton = findViewById(R.id.accessibilityButton)

        root.setOnCapturedPointerListener { _, event -> handleCapturedPointerEvent(event) }

        loadConnectionPrefs()

        scanButton.setOnClickListener { scanNetwork() }

        hotkeyButton.text = "Switch key: ${HotkeyPrefs.label(this)}"
        hotkeyButton.setOnClickListener { startRecordingHotkey() }

        accessibilityButton.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS)
            != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        requestBatteryExemptionOnce()

        val serviceIntent = Intent(this, ForwardingService::class.java)
        bindService(serviceIntent, serviceConnection, Context.BIND_AUTO_CREATE)

        findViewById<Button>(R.id.connectButton).setOnClickListener {
            val svc = service ?: return@setOnClickListener
            if (svc.session.isConnected) {
                svc.stop()
                root.releasePointerCapture()
                statusText.text = "Not connected"
                return@setOnClickListener
            }
            val host = hostInput.text.toString().trim()
            val port = portInput.text.toString().trim().toIntOrNull()
            if (host.isEmpty() || port == null) {
                statusText.text = "Enter a valid IP and port"
                return@setOnClickListener
            }
            statusText.text = "Connecting..."
            svc.session.connect(host, port) { success ->
                runOnUiThread {
                    if (success) {
                        saveConnectionPrefs(host, port)
                        startForegroundService(serviceIntent)
                        svc.start("$host:$port")
                        // Starts in Mobile mode (see ForwardingService.start) so no pointer
                        // capture yet - the user switches to PC mode explicitly via the
                        // hotkey/notification.
                        blurInputFields()
                        updateStatusText()
                    } else {
                        statusText.text = "Connection failed"
                    }
                }
            }
        }
    }

    /** Broadcasts a LAN discovery probe and fills the IP dropdown with anything that answers. */
    private fun scanNetwork() {
        scanButton.isEnabled = false
        scanButton.text = "Scanning..."
        scanExecutor.execute {
            val hosts = runCatching { Discovery.scan() }.getOrDefault(emptyList())
            runOnUiThread {
                discoveredHosts = hosts
                scanButton.isEnabled = true
                scanButton.text = "Scan network"
                val labels = hosts.map { "${it.ip} (${it.name})" }
                hostInput.setAdapter(ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, labels))
                hostInput.setOnItemClickListener { _, _, position, _ ->
                    hostInput.setText(hosts[position].ip, false)
                }
                if (hosts.isNotEmpty()) hostInput.showDropDown()
            }
        }
    }

    private fun loadConnectionPrefs() {
        val prefs = getSharedPreferences("borderless_prefs", MODE_PRIVATE)
        prefs.getString("last_host", null)?.let { hostInput.setText(it) }
        portInput.setText(prefs.getInt("last_port", 53421).toString())
    }

    private fun saveConnectionPrefs(host: String, port: Int) {
        getSharedPreferences("borderless_prefs", MODE_PRIVATE).edit()
            .putString("last_host", host)
            .putInt("last_port", port)
            .apply()
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionButtons()
    }

    private fun refreshPermissionButtons() {
        accessibilityButton.text = if (isAccessibilityServiceEnabled()) {
            "Background hotkey: On"
        } else {
            "Enable background hotkey"
        }
    }

    /** Asked once on first launch instead of a permanent button - repeatedly nagging for this isn't necessary. */
    private fun requestBatteryExemptionOnce() {
        val prefs = getSharedPreferences("borderless_prefs", MODE_PRIVATE)
        if (prefs.getBoolean("asked_battery_optimization", false)) return
        prefs.edit().putBoolean("asked_battery_optimization", true).apply()

        val pm = getSystemService<PowerManager>()
        if (pm?.isIgnoringBatteryOptimizations(packageName) != true) {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val expected = ComponentName(this, KeyForwardingAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    private fun startRecordingHotkey() {
        recordingHotkey = true
        hotkeyButton.text = "Press a key or combo..."
        root.requestFocus()
    }

    private fun onModeChanged(forwardingEnabled: Boolean) {
        accumX = 0f
        accumY = 0f
        setInputFieldsFocusable(!forwardingEnabled)
        if (forwardingEnabled) {
            // Captured pointer events only reach whatever view currently holds focus, and
            // focus can drift off root after a release - reclaim it before recapturing.
            blurInputFields()
            root.requestPointerCapture()
        } else {
            root.releasePointerCapture()
        }
        updateStatusText()
    }

    /**
     * Explicitly blurs the IP/Port fields (not just "whatever currentFocus happens to be") and
     * hides the IME, then moves focus to root. If either EditText keeps logical focus, physical
     * keystrokes we're forwarding to the PC can *also* land in that field locally (observed with
     * Space) - a hardware keyboard's keys can reach a focused EditText's active IME/input
     * connection somewhat independently of the normal key-dispatch path, so simply consuming the
     * KeyEvent in dispatchKeyEvent isn't sufficient; the field must not be focused at all.
     */
    private fun blurInputFields() {
        hostInput.clearFocus()
        portInput.clearFocus()
        currentFocus?.clearFocus()
        getSystemService<InputMethodManager>()?.hideSoftInputFromWindow(hostInput.windowToken, 0)
        root.requestFocus()
    }

    /**
     * clearFocus()/requestFocus() alone weren't reliable (TextInputLayout/ScrollView focus
     * quirks kept re-focusing hostInput after a mode switch, verified via UI dump). Making the
     * fields outright non-focusable while forwarding to PC is a much stronger guarantee: nothing
     * can focus a view that isn't focusable, regardless of any container's own focus-taking
     * behavior. Restored when back in Mobile mode so the fields are editable again.
     */
    private fun setInputFieldsFocusable(focusable: Boolean) {
        hostInput.isFocusable = focusable
        hostInput.isFocusableInTouchMode = focusable
        portInput.isFocusable = focusable
        portInput.isFocusableInTouchMode = focusable
    }

    /**
     * requestPointerCapture() only succeeds while this window has focus. If PC mode is toggled
     * on via the background hotkey (accessibility path) while Borderless isn't the foreground
     * app, that first request silently fails and nothing retries it - the mouse looks "stuck"
     * even though the mode state is correct. Re-sync capture to the current mode every time this
     * window (re)gains focus, so returning to the app (or it simply already being foreground when
     * the switch happens) always re-establishes capture.
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && service?.forwardingEnabled == true) {
            blurInputFields()
            root.requestPointerCapture()
        }
    }

    private fun updateStatusText() {
        val svc = service ?: return
        if (!svc.session.isConnected) {
            statusText.text = "Not connected"
            statusIcon.setImageResource(R.drawable.ic_mode_mobile)
            statusIcon.alpha = 0.4f
            return
        }
        statusIcon.alpha = 1f
        val hotkeyLabel = HotkeyPrefs.label(this)
        if (svc.forwardingEnabled) {
            statusText.text = "Connected to ${svc.pcLabel} - Mode: PC ($hotkeyLabel to switch)"
            statusIcon.setImageResource(R.drawable.ic_mode_pc)
        } else {
            statusText.text = "Connected to ${svc.pcLabel} - Mode: Mobile ($hotkeyLabel to switch)"
            statusIcon.setImageResource(R.drawable.ic_mode_mobile)
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (recordingHotkey) {
            if (event.action == KeyEvent.ACTION_DOWN && event.keyCode !in HotkeyPrefs.modifierKeyCodes) {
                HotkeyPrefs.set(this, event.keyCode, com.oxramm.borderless_sender.net.Modifiers.fromKeyEvent(event).toInt())
                recordingHotkey = false
                hotkeyButton.text = "Switch key: ${HotkeyPrefs.label(this)}"
                updateStatusText()
            }
            return true
        }

        val svc = service ?: return super.dispatchKeyEvent(event)
        // When the accessibility service is active it's already handling every key event
        // system-wide (including while this Activity is foreground) - don't double-process.
        if (svc.accessibilityActive) return super.dispatchKeyEvent(event)
        if (svc.handleKeyEvent(event)) return true
        return super.dispatchKeyEvent(event)
    }

    private fun handleCapturedPointerEvent(event: MotionEvent): Boolean {
        val svc = service ?: return false
        if (!svc.session.isConnected || !svc.forwardingEnabled) return false

        if (event.actionMasked == MotionEvent.ACTION_SCROLL) {
            val vertical = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
            val horizontal = event.getAxisValue(MotionEvent.AXIS_HSCROLL)
            svc.session.sendMouseWheel((vertical * 120).toInt().toShort(), (horizontal * 120).toInt().toShort())
        } else {
            // A high-polling-rate mouse (e.g. 1000Hz) reports samples faster than the display
            // refresh rate the system batches MotionEvents at. Android coalesces the extra
            // samples into this event's history instead of dispatching one MotionEvent per
            // sample - summing history + current is required or most of the mouse's actual
            // movement is silently dropped between deliveries.
            var totalX = event.x
            var totalY = event.y
            for (i in 0 until event.historySize) {
                totalX += event.getHistoricalX(i)
                totalY += event.getHistoricalY(i)
            }
            accumX += totalX
            accumY += totalY
            val dx = accumX.toInt()
            val dy = accumY.toInt()
            if (dx != 0 || dy != 0) {
                svc.session.sendMouseMove(dx.toShort(), dy.toShort())
                accumX -= dx
                accumY -= dy
            }
        }

        val buttons = event.buttonState
        if (buttons != lastButtonState) {
            for (bit in MouseButton.allBits) {
                val wasDown = lastButtonState and bit != 0
                val isDown = buttons and bit != 0
                if (wasDown == isDown) continue
                val button = MouseButton.toNeutral(bit) ?: continue
                if (isDown) svc.session.sendMouseButtonDown(button) else svc.session.sendMouseButtonUp(button)
            }
            lastButtonState = buttons
        }
        return true
    }

    override fun onDestroy() {
        unbindService(serviceConnection)
        super.onDestroy()
    }
}
