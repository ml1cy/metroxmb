package com.metrolist.shared.xmb

/**
 * Paces the XMB's animation clock to a chosen frame rate on any display: frames are due on a
 * fixed schedule (one every 1000 / rate ms), and a display frame takes the slot it's nearest to,
 * so the average rate is the chosen one (60 on a 144 Hz screen, alternating two and three display
 * frames) and a display at or below the rate draws every frame.
 */
internal class XmbFramePacer {
    private var lastFrameMs = -1L
    private var displayFrameMs = 1000f / 60f
    private var nextDueMs = Long.MIN_VALUE

    /** Whether the display frame at [nowMs] should advance the clock at [rate] frames a second. */
    fun due(
        nowMs: Long,
        rate: Int,
    ): Boolean {
        if (lastFrameMs >= 0) {
            val delta = nowMs - lastFrameMs
            // The display's frame time, smoothed; pauses (a hidden window) don't count.
            if (delta in 1..MAX_DISPLAY_FRAME_MS) displayFrameMs += (delta - displayFrameMs) * SMOOTHING
        }
        lastFrameMs = nowMs
        val interval = 1000f / rate.coerceAtLeast(1)
        if (nextDueMs == Long.MIN_VALUE || nowMs - nextDueMs > interval) nextDueMs = nowMs
        if (nowMs + displayFrameMs / 2f < nextDueMs) return false
        nextDueMs += interval.toLong().coerceAtLeast(1)
        // Keep the fraction of a millisecond the long steps drop.
        fraction += interval - interval.toLong()
        if (fraction >= 1f) {
            nextDueMs += 1
            fraction -= 1f
        }
        return true
    }

    private var fraction = 0f

    private companion object {
        const val MAX_DISPLAY_FRAME_MS = 100L
        const val SMOOTHING = 0.1f
    }
}
