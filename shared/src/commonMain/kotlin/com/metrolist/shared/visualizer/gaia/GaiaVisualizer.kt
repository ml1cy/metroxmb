package com.metrolist.shared.visualizer.gaia

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.ui.utils.pixelsToImageBitmap
import com.metrolist.shared.visualizer.VisualizerAudio
import com.metrolist.shared.visualizer.VisualizerQuality
import com.metrolist.shared.visualizer.shader.XmbShader
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log2
import kotlin.math.sin

/**
 * Gaia, from the owner's console recording (`reference/other/`): the Earth in space. A slow
 * camera moves through the recording's views: close over the clouds, the whole globe, a sunrise
 * over the dark limb, the planet far away. The surface, clouds, water and city lights are NASA's
 * Blue Marble and Black Marble maps (public domain, `files/xmb/gaia/`); until they've loaded, a
 * noise-made Earth stands in. The music's energy brightens the atmosphere and clouds; beats make
 * the city lights pulse.
 */
@Composable
fun GaiaVisualizer(
    audio: VisualizerAudio,
    seconds: () -> Float,
    quality: VisualizerQuality,
    modifier: Modifier = Modifier,
) {
    val procedural = remember { XmbShader(GAIA_SHADER) }
    val earth = remember { XmbShader(GAIA_EARTH_SHADER) }
    val maps by produceState<GaiaMaps?>(null, earth) {
        if (!earth.available) return@produceState
        holdGaiaMaps()
        try {
            value = runCatching { loadGaiaMaps() }.getOrNull()?.also { it.bind(earth) }
            awaitCancellation()
        } finally {
            releaseGaiaMaps()
        }
    }
    Canvas(modifier) {
        val textured = maps
        val shader = if (textured != null) earth else procedural
        seconds()
        val view = gaiaView(audio.calmFlow)
        val center = Offset(view.x * size.width, view.y * size.height)
        val radius = view.radius * size.height
        if (!shader.available) return@Canvas drawGaiaFallback(center, radius, audio)
        val sun = view.sun
        shader.set("iResolution", size.width, size.height)
        shader.set("iTime", audio.calmFlow)
        shader.set("center", center.x, center.y)
        shader.set("radius", radius)
        shader.set("sun", sun.x, sun.y, sun.z)
        // The camera's axes in the Earth's frame: the shaders turn the visible side to match.
        shader.set("camRight", view.right.x, view.right.y, view.right.z)
        shader.set("camUp", view.up.x, view.up.y, view.up.z)
        shader.set("camBack", view.back.x, view.back.y, view.back.z)
        shader.set("energy", audio.calmEnergy)
        shader.set("beat", audio.beat)
        if (textured != null) {
            textured.sizes(shader)
            // Far away, the planet takes the quarter-size maps: the full ones would shimmer.
            val texelsPerPixel = textured.width / (2f * PI.toFloat() * radius)
            shader.set("lod", (log2(texelsPerPixel.coerceAtLeast(1f)) / 2f).coerceIn(0f, 1f))
        } else {
            shader.set("octaves", quality.gaiaOctaves.toFloat())
        }
        shader.draw(this)
    }
}

/**
 * One shot of the camera: where it sits on its orbit around the Earth ([azimuth] around the
 * Earth's axis and [elevation] above the equator, in degrees), and how the planet is framed: its
 * center ([x], [y] as shares of the width and height) and its [radius] as a share of the height.
 */
internal data class GaiaShot(
    val azimuth: Float,
    val elevation: Float,
    val x: Float,
    val y: Float,
    val radius: Float,
)

/**
 * The sun, fixed in the Earth's frame: 25° above the equator, along +z (y is the Earth's axis).
 * The light on screen comes from where the camera is relative to it.
 */
internal val GAIA_SUN = Vec3(0f, sin(25f.toRadians()), cos(25f.toRadians()))

/**
 * The recording's shots, in order: close over the clouds, the globe, sunrise (the camera behind
 * the night side, the sun past the limb), far away. The camera orbits between them.
 */
internal val GAIA_SHOTS =
    listOf(
        GaiaShot(42f, -3f, 0.92f, 1.3f, 1.25f),
        GaiaShot(37f, 10f, 0.6f, 0.5f, 0.42f),
        GaiaShot(142f, -68f, 0.66f, 0.02f, 0.62f),
        GaiaShot(57f, 18f, 0.82f, 0.3f, 0.12f),
    )

internal data class Vec3(
    val x: Float,
    val y: Float,
    val z: Float,
) {
    infix fun dot(other: Vec3) = x * other.x + y * other.y + z * other.z
}

private fun Float.toRadians() = this * PI.toFloat() / 180f

/**
 * Where the camera is: the planet's center on screen ([x], [y] as shares of the width and height),
 * its [radius] as a share of the height, the camera's axes in the Earth's frame ([right], [up], and
 * [back], from the Earth toward the camera), and the sun seen from the camera ([sun]: x right, y up,
 * z toward the camera).
 */
internal data class GaiaView(
    val x: Float,
    val y: Float,
    val radius: Float,
    val right: Vec3,
    val up: Vec3,
    val back: Vec3,
) {
    val sun: Vec3 get() = Vec3(GAIA_SUN dot right, GAIA_SUN dot up, GAIA_SUN dot back)
}

/** The camera on its orbit at [azimuth] and [elevation] (degrees), looking at the Earth's center. */
internal fun gaiaCamera(
    azimuth: Float,
    elevation: Float,
): Triple<Vec3, Vec3, Vec3> {
    val a = azimuth.toRadians()
    val e = elevation.toRadians()
    val back = Vec3(cos(e) * sin(a), sin(e), cos(e) * cos(a))
    val right = Vec3(cos(a), 0f, -sin(a))
    val up =
        Vec3(
            back.y * right.z - back.z * right.y,
            back.z * right.x - back.x * right.z,
            back.x * right.y - back.y * right.x,
        )
    return Triple(right, up, back)
}

/**
 * The camera at flow clock [time]: each shot holds, then the camera flies to the next along the
 * shorter way around the orbit while the framing eases; the light follows from the fixed sun.
 */
internal fun gaiaView(time: Float): GaiaView {
    val position = time / VIEW_SECONDS
    val index = floor(position).toInt().mod(GAIA_SHOTS.size)
    val from = GAIA_SHOTS[index]
    val to = GAIA_SHOTS[(index + 1) % GAIA_SHOTS.size]
    val t = ((position - floor(position) - VIEW_HOLD) / (1f - VIEW_HOLD)).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    fun mix(
        a: Float,
        b: Float,
    ) = a + (b - a) * t
    val turn = ((to.azimuth - from.azimuth) % 360f + 540f) % 360f - 180f
    val (right, up, back) = gaiaCamera(from.azimuth + turn * t, mix(from.elevation, to.elevation))
    return GaiaView(mix(from.x, to.x), mix(from.y, to.y), mix(from.radius, to.radius), right, up, back)
}

/** Without shaders (Android before 13): a lit globe with an atmosphere ring on black. */
private fun DrawScope.drawGaiaFallback(
    center: Offset,
    radius: Float,
    audio: VisualizerAudio,
) {
    drawRect(Color.Black)
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0.35f, 0.6f, 1f).copy(alpha = 0.35f + 0.25f * audio.energy), Color.Transparent),
            center,
            radius * 1.12f,
        ),
        radius * 1.12f,
        center,
    )
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0.3f, 0.5f, 0.7f), Color(0.05f, 0.15f, 0.3f), Color(0.01f, 0.02f, 0.05f)),
            Offset(center.x - radius * 0.35f, center.y - radius * 0.3f),
            radius * 1.6f,
        ),
        radius,
        center,
    )
}

/**
 * The Earth maps: the surface and clouds at full size (4096 × 2048) and a quarter of it, the water
 * mask and city lights at 2048 × 1024. Decoded once and kept for the app's life.
 */
internal class GaiaMaps(
    private val day: ImageBitmap,
    private val dayLow: ImageBitmap,
    private val clouds: ImageBitmap,
    private val cloudsLow: ImageBitmap,
    /** The water mask in red and the city lights in green, at 2048 × 1024. */
    private val masks: ImageBitmap,
) {
    val width: Float get() = day.width.toFloat()

    fun bind(shader: XmbShader) {
        shader.setImage("dayHi", day)
        shader.setImage("dayLo", dayLow)
        shader.setImage("cloudsHi", clouds)
        shader.setImage("cloudsLo", cloudsLow)
        shader.setImage("surfaceMasks", masks)
    }

    fun sizes(shader: XmbShader) {
        shader.set("hiSize", day.width.toFloat(), day.height.toFloat())
        shader.set("loSize", dayLow.width.toFloat(), dayLow.height.toFloat())
        shader.set("smallSize", masks.width.toFloat(), masks.height.toFloat())
    }
}

private var gaiaMaps: GaiaMaps? = null
private val gaiaMapsLock = Mutex()

// The maps are about 85 MB of bitmaps: they're kept while a Gaia view is shown and for a minute
// after the last one closes (auto-cycle comes back to Gaia), then dropped.
private var gaiaMapUsers = 0
private var gaiaMapRelease: Job? = null
private val gaiaMapScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

private fun holdGaiaMaps() {
    synchronizedGaia {
        gaiaMapUsers++
        gaiaMapRelease?.cancel()
        gaiaMapRelease = null
    }
}

private fun releaseGaiaMaps() {
    synchronizedGaia {
        if (--gaiaMapUsers > 0) return@synchronizedGaia
        gaiaMapRelease =
            gaiaMapScope.launch {
                delay(GAIA_MAPS_KEEP_MS)
                gaiaMapsLock.withLock { if (gaiaMapUsers == 0) gaiaMaps = null }
            }
    }
}

private val gaiaUseLock = SynchronizedObject()

private inline fun synchronizedGaia(block: () -> Unit) = synchronized(gaiaUseLock, block)

private const val GAIA_MAPS_KEEP_MS = 60_000L

@OptIn(ExperimentalResourceApi::class)
internal suspend fun loadGaiaMaps(): GaiaMaps =
    gaiaMapsLock.withLock {
        gaiaMaps ?: withContext(Dispatchers.Default) {
            fun read(name: String) = suspend { Res.readBytes("files/xmb/gaia/$name").decodeToImageBitmap() }
            val day = read("day.jpg")()
            val clouds = read("clouds.jpg")()
            GaiaMaps(day, quarter(day), clouds, quarter(clouds), surfaceMasks(read("water.jpg")(), read("lights.jpg")()))
        }.also { gaiaMaps = it }
    }

/** The water mask and city lights (same size, grayscale) as one image: water in red, lights in green. */
internal fun surfaceMasks(
    water: ImageBitmap,
    lights: ImageBitmap,
): ImageBitmap {
    require(water.width == lights.width && water.height == lights.height) { "Gaia's water and lights maps differ in size" }
    val count = water.width * water.height
    val sea = IntArray(count).also { water.readPixels(it) }
    val city = IntArray(count).also { lights.readPixels(it) }
    val packed = IntArray(count) { index -> (0xFF shl 24) or ((sea[index] shr 16 and 0xFF) shl 16) or ((city[index] shr 8 and 0xFF) shl 8) }
    return pixelsToImageBitmap(packed, water.width, water.height)
}

/** [image] at a quarter of its size, filtered smoothly: the far views' maps. */
private fun quarter(image: ImageBitmap): ImageBitmap =
    ImageBitmap(image.width / 4, image.height / 4).also { small ->
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(small), Size(small.width.toFloat(), small.height.toFloat())) {
            drawImage(image, dstSize = IntSize(small.width, small.height), filterQuality = FilterQuality.High)
        }
    }

/** Seconds of flow clock per view, and the share of it the camera holds still. */
private const val VIEW_SECONDS = 40f
private const val VIEW_HOLD = 0.75f

/**
 * The planet: a sphere under the pixel (y up, z toward the camera), turned slowly; land, ocean,
 * ice and clouds from 3D noise of the surface point, lit by the sun, with city lights on the
 * night side, an ocean glint, the atmosphere at the rim and a halo outside it (orange where the
 * sun is just behind the limb), on stars.
 */
internal const val GAIA_SHADER = """
uniform float2 iResolution;
uniform float iTime;
uniform float2 center;
uniform float radius;
uniform float3 sun;
uniform float3 camRight;
uniform float3 camUp;
uniform float3 camBack;
uniform float energy;
uniform float beat;
uniform float octaves;

float hash(float3 p) {
    return fract(sin(dot(p, float3(127.1, 311.7, 74.7))) * 43758.5453);
}

float noise(float3 p) {
    float3 i = floor(p);
    float3 f = fract(p);
    float3 u = f * f * (3.0 - 2.0 * f);
    float a = mix(hash(i), hash(i + float3(1.0, 0.0, 0.0)), u.x);
    float b = mix(hash(i + float3(0.0, 1.0, 0.0)), hash(i + float3(1.0, 1.0, 0.0)), u.x);
    float c = mix(hash(i + float3(0.0, 0.0, 1.0)), hash(i + float3(1.0, 0.0, 1.0)), u.x);
    float d = mix(hash(i + float3(0.0, 1.0, 1.0)), hash(i + float3(1.0, 1.0, 1.0)), u.x);
    return mix(mix(a, b, u.y), mix(c, d, u.y), u.z);
}

float fbm(float3 p) {
    float value = 0.0;
    float amplitude = 0.5;
    for (int i = 0; i < 6; i++) {
        if (float(i) >= octaves) break;
        value += amplitude * noise(p);
        p = p * 2.07 + float3(3.1, 1.7, 5.3);
        amplitude *= 0.5;
    }
    return value;
}

half4 main(float2 fragCoord) {
    float3 color = float3(0.0);
    float2 cell = floor(fragCoord / 2.0);
    float star = hash(float3(cell, 7.0));
    if (star > 0.9975) {
        color += float3(0.75 + 0.25 * sin(iTime * 2.0 + star * 90.0)) * (star - 0.9975) * 300.0;
    }

    float2 p = (fragCoord - center) / radius;
    p.y = -p.y;
    float r = length(p);
    float3 light = normalize(sun);
    float2 rimDirection = r > 0.0 ? p / r : float2(0.0, 1.0);
    float facing = dot(rimDirection, normalize(light.xy + float2(0.0001, 0.0)));

    if (r < 1.0) {
        float3 n = float3(p, sqrt(1.0 - r * r));
        float turn = iTime * 0.02;
        // The surface point in the Earth's frame (y is the axis; the camera's place on its orbit
        // decides which side shows), then the Earth's spin.
        float3 w = camRight * n.x + camUp * n.y + camBack * n.z;
        float3 q = float3(w.x * cos(turn) + w.z * sin(turn), w.y, -w.x * sin(turn) + w.z * cos(turn));

        float land = fbm(q * 2.2);
        float isLand = smoothstep(0.5, 0.53, land);
        float3 ocean = mix(float3(0.01, 0.04, 0.11), float3(0.03, 0.13, 0.27), fbm(q * 5.0));
        float3 soil = mix(float3(0.1, 0.17, 0.06), float3(0.45, 0.38, 0.25), smoothstep(0.53, 0.72, land));
        float3 surface = mix(ocean, soil, isLand);
        surface = mix(surface, float3(0.92), smoothstep(0.78, 0.9, abs(q.y)));

        float clouds = smoothstep(0.48, 0.78, fbm(q * 3.3 + float3(iTime * 0.012, 0.0, 0.0)));
        float lit = max(dot(n, light), 0.0);
        float3 shade = surface * (0.02 + 1.15 * lit);
        float3 halfway = normalize(light + float3(0.0, 0.0, 1.0));
        shade += (1.0 - isLand) * pow(max(dot(n, halfway), 0.0), 70.0) * 0.55 * lit;
        shade = mix(shade, float3(1.0) * (0.03 + 1.05 * lit) * (0.85 + 0.25 * energy), clouds * 0.85);

        float night = smoothstep(0.08, -0.2, dot(n, light));
        float cities = isLand * pow(noise(q * 38.0), 9.0) * 5.0 * (1.0 - clouds);
        shade += float3(1.0, 0.62, 0.28) * cities * night * (0.75 + 0.7 * beat);

        float rim = pow(1.0 - n.z, 3.0);
        shade += float3(0.3, 0.55, 1.0) * rim * clamp(dot(n, light) + 0.35, 0.0, 1.0) * (0.75 + 0.5 * energy);
        color = shade;
    } else {
        float outside = r - 1.0;
        float halo = exp(-outside * 28.0);
        color += float3(0.35, 0.6, 1.0) * halo * clamp(facing + 0.3, 0.0, 1.0) * (0.6 + 0.6 * energy);
    }

    float behind = smoothstep(0.0, -0.5, light.z);
    float limb = exp(-abs(r - 1.0) * 70.0);
    color += float3(1.0, 0.48, 0.18) * limb * behind * clamp(facing, 0.0, 1.0) * 1.4;
    float2 sunAt = normalize(light.xy + float2(0.0001, 0.0)) * 1.01;
    float sunGlow = exp(-length(p - sunAt) * 18.0) * behind;
    color += float3(1.0, 0.95, 0.85) * sunGlow * 1.6;
    return half4(color, 1.0);
}
"""

/**
 * The Earth from its maps: the surface point under the pixel (in the Earth's frame from the
 * camera's axes, then turned slowly) gives
 * latitude and longitude, which sample the surface, clouds (drifting a little), water mask and
 * city lights, blended toward the quarter-size maps by [lod]. Lit by the sun with a soft
 * terminator, sun glint on water only, lit clouds, lights on the night side, atmospheric haze
 * toward the rim, and an anti-aliased limb with its halo, on soft stars.
 */
internal const val GAIA_EARTH_SHADER = """
uniform shader dayHi;
uniform shader dayLo;
uniform shader cloudsHi;
uniform shader cloudsLo;
uniform shader surfaceMasks;
uniform float2 hiSize;
uniform float2 loSize;
uniform float2 smallSize;
uniform float lod;
uniform float2 iResolution;
uniform float iTime;
uniform float2 center;
uniform float radius;
uniform float3 sun;
uniform float3 camRight;
uniform float3 camUp;
uniform float3 camBack;
uniform float energy;
uniform float beat;

float hash(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float3 stars(float2 fragCoord) {
    float2 cell = floor(fragCoord / 3.0);
    float seed = hash(cell);
    if (seed < 0.996) return float3(0.0);
    float2 at = (cell + float2(hash(cell + 7.1), hash(cell + 3.7))) * 3.0;
    float d = length(fragCoord - at);
    float twinkle = 0.75 + 0.25 * sin(iTime * 2.0 + seed * 90.0);
    return float3(exp(-d * d * 1.2) * (seed - 0.996) * 250.0 * twinkle);
}

half4 main(float2 fragCoord) {
    float2 p = (fragCoord - center) / radius;
    p.y = -p.y;
    float r = length(p);
    float3 light = normalize(sun);
    float2 rimDirection = r > 0.0 ? p / r : float2(0.0, 1.0);
    float facing = dot(rimDirection, normalize(light.xy + float2(0.0001, 0.0)));
    float3 space = stars(fragCoord);
    float halo = exp(-max(r - 1.0, 0.0) / 0.018);
    space += float3(0.35, 0.6, 1.0) * halo * clamp(facing + 0.35, 0.0, 1.0) * (0.55 + 0.5 * energy) * step(1.0, r);

    float3 planet = float3(0.0);
    if (r < 1.0 + 2.0 / radius) {
        float3 n = float3(p, sqrt(max(1.0 - r * r, 0.0)));
        n = normalize(n);
        float turn = iTime * 0.01;
        // The surface point in the Earth's frame (y is the axis; the camera's place on its orbit
        // decides which side shows), then the Earth's spin.
        float3 w = camRight * n.x + camUp * n.y + camBack * n.z;
        float3 q = float3(w.x * cos(turn) + w.z * sin(turn), w.y, -w.x * sin(turn) + w.z * cos(turn));
        float2 uv = float2(atan(q.x, q.z) / 6.2831853 + 0.5, 0.5 - asin(clamp(q.y, -1.0, 1.0)) / 3.1415927);
        float2 cloudUv = float2(fract(uv.x + iTime * 0.0004), uv.y);
        // Only the map sizes the view blends between are read (lod is 0 or 1 most of the time).
        float3 day = float3(0.0);
        float cloud = 0.0;
        if (lod < 0.999) {
            day += dayHi.eval(uv * hiSize).rgb * (1.0 - lod);
            cloud += cloudsHi.eval(cloudUv * hiSize).r * (1.0 - lod);
        }
        if (lod > 0.001) {
            day += dayLo.eval(uv * loSize).rgb * lod;
            cloud += cloudsLo.eval(cloudUv * loSize).r * lod;
        }
        // Water in red, city lights in green: one read for both.
        float2 masks = surfaceMasks.eval(uv * smallSize).rg;
        float sea = masks.r;
        float city = masks.g;

        float sunAngle = dot(n, light);
        float lit = smoothstep(-0.08, 0.35, sunAngle) * clamp(sunAngle * 0.9 + 0.25, 0.0, 1.0);
        float3 surface = pow(day, float3(1.15)) * 1.15 * lit;
        float3 reflected = reflect(-light, n);
        surface += float3(1.0, 0.92, 0.8) * sea * pow(max(reflected.z, 0.0), 120.0) * 0.35 * lit;
        float3 cloudColor = float3(1.0) * (0.04 + 1.05 * lit) * (0.9 + 0.2 * energy);
        surface = mix(surface, cloudColor, cloud * 0.92);
        float night = smoothstep(0.05, -0.18, sunAngle);
        surface += float3(1.0, 0.72, 0.42) * pow(city, 1.4) * 1.6 * night * (1.0 - cloud * 0.85) * (0.8 + 0.5 * beat);
        float fresnel = pow(1.0 - n.z, 2.2);
        float3 air = float3(0.32, 0.55, 1.0) * clamp(sunAngle + 0.35, 0.0, 1.0);
        planet = mix(surface, air, fresnel * 0.55) + air * fresnel * 0.35 * (0.8 + 0.4 * energy);
    }
    // One pixel of smooth edge, so the limb doesn't step.
    float cover = clamp((1.0 - r) * radius + 0.5, 0.0, 1.0);
    float3 color = mix(space, planet, cover);

    float behind = smoothstep(0.0, -0.5, light.z);
    float limb = exp(-abs(r - 1.0) * 70.0);
    color += float3(1.0, 0.48, 0.18) * limb * behind * clamp(facing, 0.0, 1.0) * 1.4;
    float2 sunAt = normalize(light.xy + float2(0.0001, 0.0)) * 1.01;
    color += float3(1.0, 0.95, 0.85) * exp(-length(p - sunAt) * 18.0) * behind * 1.6;
    return half4(color, 1.0);
}
"""
