package com.oxramm.borderless_sender.net

import android.view.KeyEvent

/** Wire packet type byte. Must stay in sync with PC/BorderlessReceiver/Net/PacketType.cs. */
object PacketType {
    const val HELLO: Byte = 0x01
    const val PAIR_ACCEPT: Byte = 0x02
    const val PAIR_REJECT: Byte = 0x03
    const val KEY_DOWN: Byte = 0x04
    const val KEY_UP: Byte = 0x05
    const val MOUSE_BUTTON_DOWN: Byte = 0x06
    const val MOUSE_BUTTON_UP: Byte = 0x07
    const val MOUSE_WHEEL: Byte = 0x08
    const val MOUSE_MOVE: Byte = 0x09
    const val HEARTBEAT: Byte = 0x0A
    const val DISCONNECT: Byte = 0x0B
}

/** Modifier bitmask carried alongside key events (informational; PC also gets the modifier keys as their own KeyDown/Up). */
object Modifiers {
    const val CTRL: Int = 0x01
    const val SHIFT: Int = 0x02
    const val ALT: Int = 0x04
    const val META: Int = 0x08

    fun fromKeyEvent(event: KeyEvent): Byte {
        var m = 0
        if (event.isCtrlPressed) m = m or CTRL
        if (event.isShiftPressed) m = m or SHIFT
        if (event.isAltPressed) m = m or ALT
        if (event.isMetaPressed) m = m or META
        return m.toByte()
    }
}

/** Neutral mouse button byte, shared with PC/BorderlessReceiver/Net/MouseButton.cs. */
object MouseButton {
    const val LEFT: Byte = 0
    const val RIGHT: Byte = 1
    const val MIDDLE: Byte = 2
    const val X1: Byte = 3
    const val X2: Byte = 4

    private val bits = intArrayOf(
        android.view.MotionEvent.BUTTON_PRIMARY,
        android.view.MotionEvent.BUTTON_SECONDARY,
        android.view.MotionEvent.BUTTON_TERTIARY,
        android.view.MotionEvent.BUTTON_BACK,
        android.view.MotionEvent.BUTTON_FORWARD,
    )
    private val neutral = byteArrayOf(LEFT, RIGHT, MIDDLE, X1, X2)

    /** All Android button bitmask flags this table knows how to translate. */
    val allBits: IntArray get() = bits

    fun toNeutral(bit: Int): Byte? {
        val index = bits.indexOf(bit)
        return if (index >= 0) neutral[index] else null
    }
}

/** Encodes fixed-size binary packets. Every TCP packet is [type byte][fixed payload] - no length prefix needed. */
object PacketCodec {
    fun keyEvent(type: Byte, hidUsage: Byte, modifiers: Byte): ByteArray =
        byteArrayOf(type, hidUsage, modifiers)

    fun mouseButton(type: Byte, button: Byte): ByteArray = byteArrayOf(type, button)

    fun mouseWheel(deltaVertical: Short, deltaHorizontal: Short): ByteArray {
        val buf = java.nio.ByteBuffer.allocate(5).order(java.nio.ByteOrder.BIG_ENDIAN)
        buf.put(PacketType.MOUSE_WHEEL)
        buf.putShort(deltaVertical)
        buf.putShort(deltaHorizontal)
        return buf.array()
    }

    fun heartbeat(): ByteArray = byteArrayOf(PacketType.HEARTBEAT)

    fun disconnect(): ByteArray = byteArrayOf(PacketType.DISCONNECT)
}
