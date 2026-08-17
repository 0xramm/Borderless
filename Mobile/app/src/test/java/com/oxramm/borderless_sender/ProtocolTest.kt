package com.oxramm.borderless_sender

import android.view.KeyEvent
import com.oxramm.borderless_sender.input.KeycodeMap
import com.oxramm.borderless_sender.net.PacketCodec
import com.oxramm.borderless_sender.net.PacketType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Spot-checks the Android keycode -> HID usage table and packet byte layout against the values PC/BorderlessReceiver's HidUsageToScanCode.cs expects for the same keys. */
class ProtocolTest {

    @Test
    fun keycodeMap_matchesExpectedHidUsageIds() {
        assertEquals(0x04.toByte(), KeycodeMap.toHidUsage(KeyEvent.KEYCODE_A))
        assertEquals(0x1D.toByte(), KeycodeMap.toHidUsage(KeyEvent.KEYCODE_Z))
        assertEquals(0x1E.toByte(), KeycodeMap.toHidUsage(KeyEvent.KEYCODE_1))
        assertEquals(0x27.toByte(), KeycodeMap.toHidUsage(KeyEvent.KEYCODE_0))
        assertEquals(0x28.toByte(), KeycodeMap.toHidUsage(KeyEvent.KEYCODE_ENTER))
        assertEquals(0x2C.toByte(), KeycodeMap.toHidUsage(KeyEvent.KEYCODE_SPACE))
        assertEquals(0x3A.toByte(), KeycodeMap.toHidUsage(KeyEvent.KEYCODE_F1))
        assertEquals(0x45.toByte(), KeycodeMap.toHidUsage(KeyEvent.KEYCODE_F12))
        assertEquals(0x52.toByte(), KeycodeMap.toHidUsage(KeyEvent.KEYCODE_DPAD_UP))
        assertEquals(0xE0.toByte(), KeycodeMap.toHidUsage(KeyEvent.KEYCODE_CTRL_LEFT))
        assertEquals(0xE1.toByte(), KeycodeMap.toHidUsage(KeyEvent.KEYCODE_SHIFT_LEFT))
        assertEquals(0xE3.toByte(), KeycodeMap.toHidUsage(KeyEvent.KEYCODE_META_LEFT))
        assertNull(KeycodeMap.toHidUsage(-999)) // unmapped keycode is dropped, not crashed on
    }

    @Test
    fun keyEventPacket_hasExpectedByteLayout() {
        val packet = PacketCodec.keyEvent(PacketType.KEY_DOWN, 0x04, 0x01)
        assertArrayEquals(byteArrayOf(PacketType.KEY_DOWN, 0x04, 0x01), packet)
    }

    @Test
    fun heartbeatAndDisconnect_areSingleByte() {
        assertArrayEquals(byteArrayOf(PacketType.HEARTBEAT), PacketCodec.heartbeat())
        assertArrayEquals(byteArrayOf(PacketType.DISCONNECT), PacketCodec.disconnect())
    }
}
