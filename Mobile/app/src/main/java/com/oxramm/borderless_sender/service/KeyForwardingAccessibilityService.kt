package com.oxramm.borderless_sender.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Lets the hotkey and PC-mode keyboard forwarding keep working even while another app has focus,
 * by intercepting raw key events system-wide. Requires the user to manually enable this service
 * under Settings > Accessibility - Android does not allow enabling it programmatically.
 * Mouse forwarding can't use this path: pointer capture is inherently tied to a focused window,
 * so it still requires Borderless itself to be foregrounded.
 */
class KeyForwardingAccessibilityService : AccessibilityService() {

    private var forwardingService: ForwardingService? = null

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            val svc = (binder as ForwardingService.LocalBinder).getService()
            forwardingService = svc
            svc.accessibilityActive = true
        }

        override fun onServiceDisconnected(name: ComponentName) {
            forwardingService?.accessibilityActive = false
            forwardingService = null
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        bindService(Intent(this, ForwardingService::class.java), connection, BIND_AUTO_CREATE)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        return forwardingService?.handleKeyEvent(event) ?: false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        forwardingService?.accessibilityActive = false
        unbindService(connection)
        return super.onUnbind(intent)
    }
}
