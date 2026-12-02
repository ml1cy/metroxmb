package com.metrolist.shared.xmb

import com.metrolist.shared.xmb.logs.XmbBoot
import com.metrolist.shared.xmb.logs.XmbLogBook
import com.metrolist.shared.xmb.logs.xmbLogReport
import com.metrolist.shared.xmb.settings.seconds
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class XmbLogBookTest {
    @AfterTest
    fun clear() = XmbLogBook.clear()

    @Test
    fun keepsTheNewestEntriesUpToItsCapacity() {
        XmbLogBook.clear()
        repeat(XmbLogBook.CAPACITY + 5) { XmbLogBook.i("Test", "entry $it") }
        val lines = XmbLogBook.lines()
        assertEquals(XmbLogBook.CAPACITY, lines.size)
        assertEquals("entry 5", lines.first().message)
        assertEquals("entry ${XmbLogBook.CAPACITY + 4}", lines.last().message)
    }

    @Test
    fun errorsCarryTheirCause() {
        XmbLogBook.clear()
        XmbLogBook.e("Test", "failed", IllegalStateException("boom"))
        val line = XmbLogBook.lines().single()
        assertEquals("ERROR", line.level)
        assertTrue(line.message.startsWith("failed: IllegalStateException: boom"), line.message)
    }

    @Test
    fun startupLinesParseIntoSteps() {
        val boot = XmbBoot.parse("2026-12-02T10:00:00 main=182ms settings=494ms shell-frame=1816ms app-frame=3405ms")!!
        assertEquals("2026-12-02T10:00:00", boot.started)
        assertEquals(listOf("main" to 182L, "settings" to 494L, "shell-frame" to 1816L, "app-frame" to 3405L), boot.stages)
        assertEquals(3405L, boot.totalMs)
        assertNull(XmbBoot.parse("garbage"))
        assertNull(XmbBoot.parse("2026-12-02T10:00:00 nothing-here"))
    }

    @Test
    fun reportHoldsStartupsAndEntries() {
        XmbLogBook.clear()
        XmbLogBook.w("Player", "stalled")
        val report = xmbLogReport("Test OS", listOf(XmbBoot("2026-12-02T10:00:00", listOf("main" to 100L, "app-frame" to 2500L))))
        assertTrue("Test OS" in report)
        assertTrue("main 100ms, app-frame 2500ms" in report, report)
        assertTrue("WARN  [Player] stalled" in report, report)
        assertEquals("2.5 s", seconds(2500))
        assertEquals("0.1 s", seconds(120))
    }
}
