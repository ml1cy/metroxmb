package com.metrolist.shared.xmb

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import com.metrolist.shared.visualizer.background.XmbWaveMotion

/**
 * The sky's wave and clock, shared by every screen that draws it: the startup sky hands over to
 * the XMB (or a notice to the menu) without the wave jumping back to its start. Only the screen
 * shown last moves it, so two skies composed at once don't run it twice as fast.
 */
internal object XmbSky {
    val motion = XmbWaveMotion()

    /** Seconds of sky time drawn so far; a new screen's clock carries on from here. */
    var seconds = 0f

    private val owners = ArrayList<Any>()

    fun claim(owner: Any) {
        owners.remove(owner)
        owners.add(owner)
    }

    fun release(owner: Any) {
        owners.remove(owner)
    }

    /** Whether [owner] is the screen that moves the sky now. */
    fun drives(owner: Any): Boolean = owners.lastOrNull() === owner
}

/** A token for this screen's claim on [XmbSky], held while it's composed. */
@Composable
internal fun rememberXmbSkyClaim(): Any {
    val owner = remember { Any() }
    DisposableEffect(owner) {
        XmbSky.claim(owner)
        onDispose { XmbSky.release(owner) }
    }
    return owner
}
