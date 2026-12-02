package com.metrolist.shared.xmb

import com.metrolist.shared.visualizer.VisualizerQuality
import com.metrolist.shared.visualizer.background.ribbonPassColors
import com.metrolist.shared.visualizer.background.ribbonSampleOffsets
import com.metrolist.shared.visualizer.background.setRibbonPasses
import com.metrolist.shared.visualizer.gaia.GAIA_SHOTS
import com.metrolist.shared.visualizer.gaia.GAIA_SUN
import com.metrolist.shared.visualizer.gaia.Vec3
import com.metrolist.shared.visualizer.gaia.gaiaView
import com.metrolist.shared.visualizer.valley.valleyPalette
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class VisualizerScenesTest {
    @AfterTest
    fun restore() = setRibbonPasses(VisualizerQuality.HIGH.ribbonPasses)

    @Test
    fun valleyHoldsEachPaletteThenBlends() {
        // Held for most of each 28-second stretch, then blended into the next.
        assertEquals(valleyPalette(0f).ground, valleyPalette(15f).ground)
        assertNotEquals(valleyPalette(15f).ground, valleyPalette(26f).ground)
        assertEquals(valleyPalette(28f).ground, valleyPalette(29f).ground)
    }

    @Test
    fun gaiaCameraHoldsEachShotThenEasesToTheNext() {
        fun framing(time: Float) = gaiaView(time).let { Triple(it.x, it.y, it.radius) }

        fun shot(index: Int) = GAIA_SHOTS[index].let { Triple(it.x, it.y, it.radius) }
        assertEquals(shot(0), framing(0f))
        assertEquals(shot(0), framing(25f))
        assertEquals(shot(1), framing(40f))
        assertEquals(gaiaView(0f), gaiaView(25f))
        val between = framing(36f)
        assertNotEquals(shot(0), between)
        assertNotEquals(shot(1), between)
        // Round and round: after the far view, back to the close one.
        assertEquals(gaiaView(0f), gaiaView(160f))
    }

    @Test
    fun gaiaSunStaysFixedWhileTheCameraOrbits() {
        // The light the shaders get, turned back into the Earth's frame, is the same sun at every
        // moment, including mid-flight between shots.
        for (time in listOf(0f, 33f, 36f, 38f, 75f, 110f, 150f)) {
            val view = gaiaView(time)
            val sun = view.sun
            val world =
                Vec3(
                    view.right.x * sun.x + view.up.x * sun.y + view.back.x * sun.z,
                    view.right.y * sun.x + view.up.y * sun.y + view.back.y * sun.z,
                    view.right.z * sun.x + view.up.z * sun.y + view.back.z * sun.z,
                )
            assertTrue(close(world, GAIA_SUN), "t=$time: $world")
        }
    }

    @Test
    fun gaiaShotsKeepTheRecordingsLight() {
        // The shots' orbit positions put the sun where the recording has it: lit from the left in
        // the near views, behind the planet for the sunrise.
        val expected =
            listOf(
                Vec3(-0.6f, 0.45f, 0.65f),
                Vec3(-0.55f, 0.3f, 0.8f),
                Vec3(-0.55f, -0.5f, -0.65f),
                Vec3(-0.75f, 0.25f, 0.6f),
            ).map { it.normalized() }
        expected.forEachIndexed { index, light ->
            val sun = gaiaView(index * 40f).sun
            assertTrue(close(sun, light, 0.02f), "shot $index: $sun")
        }
    }

    private fun Vec3.normalized(): Vec3 {
        val length = kotlin.math.sqrt(this dot this)
        return Vec3(x / length, y / length, z / length)
    }

    private fun close(
        a: Vec3,
        b: Vec3,
        tolerance: Float = 1e-4f,
    ) = kotlin.math.abs(a.x - b.x) < tolerance && kotlin.math.abs(a.y - b.y) < tolerance && kotlin.math.abs(a.z - b.z) < tolerance

    @Test
    fun qualityLevelsAndRibbonPassesStayExact() {
        assertEquals(VisualizerQuality.BALANCED, VisualizerQuality.of("balanced"))
        assertEquals(VisualizerQuality.HIGH, VisualizerQuality.of("nonsense"))
        for (quality in VisualizerQuality.entries) {
            setRibbonPasses(quality.ribbonPasses)
            assertEquals(quality.ribbonPasses, ribbonSampleOffsets.size)
            // Every level still adds back up exactly across the passes.
            val levels = IntArray(256) { it }
            val sum = IntArray(256)
            val colors = IntArray(256)
            for (pass in ribbonSampleOffsets.indices) {
                ribbonPassColors(levels, 0, pass, colors)
                colors.forEachIndexed { index, color -> sum[index] += color ushr 24 }
            }
            assertEquals(levels.toList(), sum.toList(), "${quality.name}")
        }
    }
}
