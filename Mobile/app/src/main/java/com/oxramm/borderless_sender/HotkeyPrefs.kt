package com.oxramm.borderless_sender

import android.content.Context
import android.view.KeyEvent
import com.oxramm.borderless_sender.net.Modifiers

/** Persists which physical key (+ modifiers) toggles PC/Mobile forwarding mode. Defaults to Scroll Lock alone. */
object HotkeyPrefs {
    private const val PREFS = "borderless_prefs"
    private const val KEY_CODE = "hotkey_keycode"
    private const val KEY_MODIFIERS = "hotkey_modifiers"
    private val DEFAULT_KEY_CODE = KeyEvent.KEYCODE_SCROLL_LOCK
    private const val DEFAULT_MODIFIERS = 0

    val modifierKeyCodes = setOf(
        KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT,
        KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT,
        KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT,
        KeyEvent.KEYCODE_META_LEFT, KeyEvent.KEYCODE_META_RIGHT,
    )

    fun getKeyCode(context: Context): Int =
        prefs(context).getInt(KEY_CODE, DEFAULT_KEY_CODE)

    fun getModifiers(context: Context): Int =
        prefs(context).getInt(KEY_MODIFIERS, DEFAULT_MODIFIERS)

    fun set(context: Context, keyCode: Int, modifiers: Int) {
        prefs(context).edit().putInt(KEY_CODE, keyCode).putInt(KEY_MODIFIERS, modifiers).apply()
    }

    fun matches(context: Context, event: KeyEvent): Boolean =
        event.keyCode == getKeyCode(context) && Modifiers.fromKeyEvent(event).toInt() == getModifiers(context)

    fun label(context: Context): String = describe(getKeyCode(context), getModifiers(context))

    fun describe(keyCode: Int, modifiers: Int): String {
        val parts = mutableListOf<String>()
        if (modifiers and Modifiers.CTRL != 0) parts.add("Ctrl")
        if (modifiers and Modifiers.SHIFT != 0) parts.add("Shift")
        if (modifiers and Modifiers.ALT != 0) parts.add("Alt")
        if (modifiers and Modifiers.META != 0) parts.add("Meta")
        parts.add(KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_"))
        return parts.joinToString("+")
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
