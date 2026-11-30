package com.faithbridge.v2.audio

import com.faithbridge.v2.audio.dsp.SignalOps
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalOpsTest {

    @Test
    fun softLimitNeverReachesFullScaleAndKeepsQuietSamples() {
        val buf = floatArrayOf(0.5f, -0.5f, 0.95f, 3f, -10f)
        SignalOps.softLimit(buf, buf.size)
        assertEquals(0.5f, buf[0], 0f)
        assertEquals(-0.5f, buf[1], 0f)
        assertTrue(buf[2] in 0.9f..0.95f)
        assertTrue(buf[3] <= 1f && buf[3] > 0.99f)
        assertTrue(buf[4] >= -1f && buf[4] < -0.99f)
    }

    @Test
    fun floatToShortClampsAndRoundTrips() {
        val out = ShortArray(3)
        SignalOps.floatsToShorts(floatArrayOf(0.25f, 2f, -2f), 0, 3, out, 0)
        assertArrayEquals(shortArrayOf(8192, 32767, -32768), out)
    }

    @Test
    fun frameBytesAreLittleEndian() {
        val frame = AudioFrame(shortArrayOf(0x1234, -2), 16_000, 0, 0, 1f)
        assertArrayEquals(byteArrayOf(0x34, 0x12, 0xFE.toByte(), 0xFF.toByte()), frame.toLittleEndianBytes())
        assertEquals(0, frame.durationMs)
    }

    @Test
    fun decibelsHaveAFloor() {
        assertEquals(-90f, SignalOps.toDb(0f), 0f)
        assertEquals(0f, SignalOps.toDb(1f), 1e-4f)
        assertEquals(-6.02f, SignalOps.toDb(0.5f), 0.01f)
    }
}
