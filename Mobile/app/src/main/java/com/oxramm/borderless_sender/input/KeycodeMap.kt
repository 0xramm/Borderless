package com.oxramm.borderless_sender.input

import android.view.KeyEvent

/**
 * Android KeyEvent.KEYCODE_* -> USB HID "Keyboard/Keypad" usage ID (page 0x07).
 * HID usage IDs are the shared neutral code space between phone and PC receiver,
 * chosen because both Android keycodes and Windows scancodes have well-known,
 * stable mappings to it (see PC/BorderlessReceiver/Input/HidUsageToScanCode.cs).
 */
object KeycodeMap {

    private val map: Map<Int, Byte> = buildMap {
        put(KeyEvent.KEYCODE_A, 0x04); put(KeyEvent.KEYCODE_B, 0x05); put(KeyEvent.KEYCODE_C, 0x06)
        put(KeyEvent.KEYCODE_D, 0x07); put(KeyEvent.KEYCODE_E, 0x08); put(KeyEvent.KEYCODE_F, 0x09)
        put(KeyEvent.KEYCODE_G, 0x0A); put(KeyEvent.KEYCODE_H, 0x0B); put(KeyEvent.KEYCODE_I, 0x0C)
        put(KeyEvent.KEYCODE_J, 0x0D); put(KeyEvent.KEYCODE_K, 0x0E); put(KeyEvent.KEYCODE_L, 0x0F)
        put(KeyEvent.KEYCODE_M, 0x10); put(KeyEvent.KEYCODE_N, 0x11); put(KeyEvent.KEYCODE_O, 0x12)
        put(KeyEvent.KEYCODE_P, 0x13); put(KeyEvent.KEYCODE_Q, 0x14); put(KeyEvent.KEYCODE_R, 0x15)
        put(KeyEvent.KEYCODE_S, 0x16); put(KeyEvent.KEYCODE_T, 0x17); put(KeyEvent.KEYCODE_U, 0x18)
        put(KeyEvent.KEYCODE_V, 0x19); put(KeyEvent.KEYCODE_W, 0x1A); put(KeyEvent.KEYCODE_X, 0x1B)
        put(KeyEvent.KEYCODE_Y, 0x1C); put(KeyEvent.KEYCODE_Z, 0x1D)

        put(KeyEvent.KEYCODE_1, 0x1E); put(KeyEvent.KEYCODE_2, 0x1F); put(KeyEvent.KEYCODE_3, 0x20)
        put(KeyEvent.KEYCODE_4, 0x21); put(KeyEvent.KEYCODE_5, 0x22); put(KeyEvent.KEYCODE_6, 0x23)
        put(KeyEvent.KEYCODE_7, 0x24); put(KeyEvent.KEYCODE_8, 0x25); put(KeyEvent.KEYCODE_9, 0x26)
        put(KeyEvent.KEYCODE_0, 0x27)

        put(KeyEvent.KEYCODE_ENTER, 0x28); put(KeyEvent.KEYCODE_ESCAPE, 0x29)
        put(KeyEvent.KEYCODE_DEL, 0x2A) // Backspace
        put(KeyEvent.KEYCODE_TAB, 0x2B); put(KeyEvent.KEYCODE_SPACE, 0x2C)
        put(KeyEvent.KEYCODE_MINUS, 0x2D); put(KeyEvent.KEYCODE_EQUALS, 0x2E)
        put(KeyEvent.KEYCODE_LEFT_BRACKET, 0x2F); put(KeyEvent.KEYCODE_RIGHT_BRACKET, 0x30)
        put(KeyEvent.KEYCODE_BACKSLASH, 0x31)
        put(KeyEvent.KEYCODE_SEMICOLON, 0x33); put(KeyEvent.KEYCODE_APOSTROPHE, 0x34)
        put(KeyEvent.KEYCODE_GRAVE, 0x35)
        put(KeyEvent.KEYCODE_COMMA, 0x36); put(KeyEvent.KEYCODE_PERIOD, 0x37); put(KeyEvent.KEYCODE_SLASH, 0x38)
        put(KeyEvent.KEYCODE_CAPS_LOCK, 0x39)

        put(KeyEvent.KEYCODE_F1, 0x3A); put(KeyEvent.KEYCODE_F2, 0x3B); put(KeyEvent.KEYCODE_F3, 0x3C)
        put(KeyEvent.KEYCODE_F4, 0x3D); put(KeyEvent.KEYCODE_F5, 0x3E); put(KeyEvent.KEYCODE_F6, 0x3F)
        put(KeyEvent.KEYCODE_F7, 0x40); put(KeyEvent.KEYCODE_F8, 0x41); put(KeyEvent.KEYCODE_F9, 0x42)
        put(KeyEvent.KEYCODE_F10, 0x43); put(KeyEvent.KEYCODE_F11, 0x44); put(KeyEvent.KEYCODE_F12, 0x45)

        put(KeyEvent.KEYCODE_SYSRQ, 0x46) // PrintScreen
        put(KeyEvent.KEYCODE_SCROLL_LOCK, 0x47)
        put(KeyEvent.KEYCODE_BREAK, 0x48) // Pause
        put(KeyEvent.KEYCODE_INSERT, 0x49)
        put(KeyEvent.KEYCODE_MOVE_HOME, 0x4A)
        put(KeyEvent.KEYCODE_PAGE_UP, 0x4B)
        put(KeyEvent.KEYCODE_FORWARD_DEL, 0x4C) // Delete
        put(KeyEvent.KEYCODE_MOVE_END, 0x4D)
        put(KeyEvent.KEYCODE_PAGE_DOWN, 0x4E)
        put(KeyEvent.KEYCODE_DPAD_RIGHT, 0x4F); put(KeyEvent.KEYCODE_DPAD_LEFT, 0x50)
        put(KeyEvent.KEYCODE_DPAD_DOWN, 0x51); put(KeyEvent.KEYCODE_DPAD_UP, 0x52)

        put(KeyEvent.KEYCODE_NUM_LOCK, 0x53)
        put(KeyEvent.KEYCODE_NUMPAD_DIVIDE, 0x54); put(KeyEvent.KEYCODE_NUMPAD_MULTIPLY, 0x55)
        put(KeyEvent.KEYCODE_NUMPAD_SUBTRACT, 0x56); put(KeyEvent.KEYCODE_NUMPAD_ADD, 0x57)
        put(KeyEvent.KEYCODE_NUMPAD_ENTER, 0x58)
        put(KeyEvent.KEYCODE_NUMPAD_1, 0x59); put(KeyEvent.KEYCODE_NUMPAD_2, 0x5A)
        put(KeyEvent.KEYCODE_NUMPAD_3, 0x5B); put(KeyEvent.KEYCODE_NUMPAD_4, 0x5C)
        put(KeyEvent.KEYCODE_NUMPAD_5, 0x5D); put(KeyEvent.KEYCODE_NUMPAD_6, 0x5E)
        put(KeyEvent.KEYCODE_NUMPAD_7, 0x5F); put(KeyEvent.KEYCODE_NUMPAD_8, 0x60)
        put(KeyEvent.KEYCODE_NUMPAD_9, 0x61); put(KeyEvent.KEYCODE_NUMPAD_0, 0x62)
        put(KeyEvent.KEYCODE_NUMPAD_DOT, 0x63)
        put(KeyEvent.KEYCODE_NUMPAD_EQUALS, 0x67)

        put(KeyEvent.KEYCODE_CTRL_LEFT, 0xE0.toByte()); put(KeyEvent.KEYCODE_SHIFT_LEFT, 0xE1.toByte())
        put(KeyEvent.KEYCODE_ALT_LEFT, 0xE2.toByte()); put(KeyEvent.KEYCODE_META_LEFT, 0xE3.toByte())
        put(KeyEvent.KEYCODE_CTRL_RIGHT, 0xE4.toByte()); put(KeyEvent.KEYCODE_SHIFT_RIGHT, 0xE5.toByte())
        put(KeyEvent.KEYCODE_ALT_RIGHT, 0xE6.toByte()); put(KeyEvent.KEYCODE_META_RIGHT, 0xE7.toByte())
    }

    /** Returns the HID usage byte for [androidKeyCode], or null if not mapped (drop unmapped keys). */
    fun toHidUsage(androidKeyCode: Int): Byte? = map[androidKeyCode]
}
