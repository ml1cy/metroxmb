package com.metrolist.desktop.window

import androidx.compose.ui.window.WindowPlacement
import java.awt.Point
import java.awt.Rectangle

/** A display: its whole [bounds] and the [workArea] the taskbar leaves. */
internal class DisplayArea(
    val bounds: Rectangle,
    val workArea: Rectangle,
)

/**
 * XMB Music: where a window that opens [placement] (full screen or maximized) should be created,
 * so it appears there instead of at its normal size and then jumping: the whole display for full
 * screen, the work area for maximized, on the display holding [savedPosition] (else the first).
 * Null for a normal window, which opens at its saved size.
 */
internal fun windowStartBounds(
    placement: WindowPlacement,
    savedPosition: Point?,
    displays: List<DisplayArea>,
): Rectangle? {
    if (placement == WindowPlacement.Floating) return null
    val display =
        displays.firstOrNull { savedPosition != null && it.bounds.contains(savedPosition) } ?: displays.firstOrNull() ?: return null
    return Rectangle(if (placement == WindowPlacement.Fullscreen) display.bounds else display.workArea)
}
