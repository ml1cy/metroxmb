package com.metrolist.shared.xmb

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class XmbFramePacerTest {
    private fun framesIn(
        displayHz: Double,
        rate: Int,
        seconds: Int = 5,
    ): Int {
        val pacer = XmbFramePacer()
        val frames = (displayHz * seconds).toInt()
        return (0 until frames).count { pacer.due((it * 1000.0 / displayHz).toLong(), rate) }
    }

    @Test
    fun highRefreshScreensDrawAtTheChosenRate() {
        // Within a frame or two a second of the target, never above it by more than one.
        val at144 = framesIn(144.0, 60) / 5.0
        val at120 = framesIn(120.0, 60) / 5.0
        assertTrue(at144 in 58.0..61.0, "144 Hz at 60: $at144")
        assertTrue(at120 in 58.0..61.0, "120 Hz at 60: $at120")
        assertTrue(framesIn(144.0, 30) / 5.0 in 29.0..31.0)
    }

    @Test
    fun displaysAtOrBelowTheRateDrawEveryFrame() {
        assertEquals((60 * 5), framesIn(60.0, 60))
        assertEquals((50 * 5), framesIn(50.0, 60))
        assertTrue(framesIn(60.0, 30) / 5.0 in 29.0..31.0)
    }
}
