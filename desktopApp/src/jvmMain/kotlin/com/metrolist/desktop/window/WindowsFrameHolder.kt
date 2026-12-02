package com.metrolist.desktop.window

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.awt.ComposeWindow
import com.metrolist.desktop.window.jna.ComposeWindowProcedure
import com.metrolist.desktop.window.jna.structure.WinUserConst.HTCLIENT

/**
 * XMB Music: the window's title-bar-less Windows frame, made once when the window gets its native
 * handle and kept for the window's life. The startup sky and the XMB both draw inside it, so the
 * window doesn't change style (title bar, then none; a new drawing surface) when the XMB takes
 * over. [WindowsWindowFrame] fills in the hit test and insets once it's composed.
 */
internal class WindowsFrameHolder(
    window: ComposeWindow,
) {
    var hitTest: (x: Float, y: Float) -> Int = { _, _ -> HTCLIENT }
    var onWindowInsetUpdate: (WindowInsets) -> Unit = {}

    val procedure: ComposeWindowProcedure

    init {
        window.findSkiaLayer()?.transparency = true
        procedure = ComposeWindowProcedure(window, { x, y -> hitTest(x, y) }, { onWindowInsetUpdate(it) })
    }
}

/** The window's shared Windows frame, where there is one. */
internal val LocalWindowsFrame = staticCompositionLocalOf<WindowsFrameHolder?> { null }
