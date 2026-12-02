package com.metrolist.desktop.window

import androidx.compose.ui.window.WindowPlacement
import java.awt.Point
import java.awt.Rectangle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WindowStartBoundsTest {
    private val left = DisplayArea(Rectangle(0, 0, 1920, 1200), Rectangle(0, 0, 1920, 1152))
    private val right = DisplayArea(Rectangle(1920, 0, 2560, 1440), Rectangle(1920, 0, 2560, 1392))

    @Test
    fun normalWindowsOpenAtTheirSavedSize() {
        assertNull(windowStartBounds(WindowPlacement.Floating, Point(100, 100), listOf(left, right)))
    }

    @Test
    fun fullScreenCoversTheWholeDisplayItWasOn() {
        assertEquals(right.bounds, windowStartBounds(WindowPlacement.Fullscreen, Point(2000, 300), listOf(left, right)))
        assertEquals(left.bounds, windowStartBounds(WindowPlacement.Fullscreen, null, listOf(left, right)))
    }

    @Test
    fun maximizedLeavesTheTaskbar() {
        assertEquals(left.workArea, windowStartBounds(WindowPlacement.Maximized, Point(50, 50), listOf(left, right)))
        assertNull(windowStartBounds(WindowPlacement.Maximized, null, emptyList()))
    }
}
