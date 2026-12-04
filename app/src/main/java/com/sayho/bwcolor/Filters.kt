package com.sayho.bwcolor

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** One look. Every field has a neutral default. */
class Filter(
    val name: String,
    val chroma: Float = 1f,          // multiplies the colorizer's a/b (color richness)
    val hue: Float = 0f,             // rotates a/b in degrees
    val matrix: FloatArray? = null,  // 3x3 RGB mix, row-major
    val contrast: Float = 1f,
    val brightness: Float = 0f,
    val gamma: Float = 1f,
    val fade: Float = 0f,            // lifts the blacks
    val shadow: Int = 0,             // split-tone color for shadows (0 = none)
    val highlight: Int = 0,          // split-tone color for highlights
    val tone: Float = 0.35f,         // split-tone strength
    val gradient: IntArray? = null,  // gradient map stops, dark to light
    val gradientMix: Float = 0f,
    val popHue: Float = -1f,         // keep only this hue (degrees), rest becomes gray
    val popWidth: Float = 40f,
    val posterize: Int = 0,
    val vignette: Float = 0f,
    val grain: Float = 0f,
    val warm: Float = 0f             // + warms, - cools
)

object Filters {
    private fun c(hex: Long): Int = (0xFF000000L or hex).toInt()

    val all: List<Filter> = listOf(
        Filter("Natural"),
        Filter("Vivid", chroma = 1.55f, contrast = 1.12f),
        Filter("Pastel", chroma = 0.75f, brightness = 0.07f, fade = 0.10f, contrast = 0.9f),
        Filter("Warm", warm = 0.14f, chroma = 1.1f),
        Filter("Cool", warm = -0.14f, chroma = 1.05f),
        Filter("Golden Hour", chroma = 1.2f, warm = 0.2f, highlight = c(0xFFC060), tone = 0.3f, brightness = 0.03f, vignette = 0.25f),
        Filter("Sunset", hue = 20f, chroma = 1.4f, shadow = c(0x7A2E7A), highlight = c(0xFF9A4A), tone = 0.35f, contrast = 1.1f),
        Filter("Autumn", hue = 35f, chroma = 1.35f, warm = 0.1f, contrast = 1.08f),
        Filter("Spring", hue = -35f, chroma = 1.3f, brightness = 0.04f),
        Filter("Tropical", hue = -60f, chroma = 1.6f, contrast = 1.1f),
        Filter("Kodachrome", chroma = 1.3f, contrast = 1.2f, warm = 0.1f, shadow = c(0x203040), tone = 0.2f, grain = 0.03f),
        Filter("Vintage Film", chroma = 0.85f, fade = 0.14f, warm = 0.1f, shadow = c(0x2A6B6B), highlight = c(0xF2D6A0), tone = 0.3f, vignette = 0.3f, grain = 0.05f),
        Filter("Polaroid", chroma = 0.9f, fade = 0.12f, warm = 0.08f, highlight = c(0xFFE9B8), shadow = c(0x3B5B6B), tone = 0.25f, vignette = 0.2f, brightness = 0.03f),
        Filter("Faded Matte", chroma = 0.8f, fade = 0.22f, contrast = 0.92f),
        Filter("Moody", chroma = 0.85f, brightness = -0.08f, contrast = 1.25f, shadow = c(0x102A44), tone = 0.3f, vignette = 0.45f),
        Filter("Teal & Orange", chroma = 1.2f, shadow = c(0x0E6C7A), highlight = c(0xFF9A3C), tone = 0.5f, contrast = 1.12f),
        Filter("Cyberpunk", chroma = 1.3f, shadow = c(0x00D4FF), highlight = c(0xFF2BD6), tone = 0.55f, contrast = 1.18f),
        Filter("Neon Pop", chroma = 2.0f, contrast = 1.25f, brightness = -0.02f),
        Filter("Dreamy", chroma = 0.95f, fade = 0.16f, contrast = 0.85f, brightness = 0.08f, highlight = c(0xFFC8E6), tone = 0.35f),
        Filter("Rose Gold", hue = 12f, chroma = 0.9f, highlight = c(0xF4B6A6), shadow = c(0x6B3A4A), tone = 0.4f, fade = 0.06f),
        Filter("Frost", chroma = 0.6f, warm = -0.2f, highlight = c(0xCFE8FF), tone = 0.35f, brightness = 0.05f),
        Filter("Bleach Bypass", chroma = 0.45f, contrast = 1.45f, brightness = -0.03f),
        Filter("Lomo", chroma = 1.5f, contrast = 1.3f, vignette = 0.6f, shadow = c(0x1A0F3A), tone = 0.3f, grain = 0.04f),
        Filter("Cross Process", chroma = 1.3f, contrast = 1.2f,
            matrix = floatArrayOf(1.1f, 0f, -0.1f, -0.05f, 1.05f, 0f, 0.1f, -0.1f, 1.0f), shadow = c(0x1B4D3E), highlight = c(0xFFE066), tone = 0.35f),
        Filter("Infrared", chroma = 1f,
            matrix = floatArrayOf(0f, 0.3f, 0.7f, 0.2f, 0.8f, 0f, 0.9f, 0.1f, 0f), contrast = 1.1f),
        Filter("Technicolor", chroma = 1.7f, contrast = 1.15f, hue = -8f, matrix = floatArrayOf(1.15f, -0.05f, -0.1f, -0.1f, 1.15f, -0.05f, -0.05f, -0.05f, 1.1f)),
        Filter("Sepia", chroma = 0f, gradient = intArrayOf(c(0x1E1208), c(0x7A5330), c(0xE8CFA0), c(0xFFF4DC)), gradientMix = 1f, grain = 0.03f, vignette = 0.25f),
        Filter("Cyanotype", chroma = 0f, gradient = intArrayOf(c(0x001A33), c(0x0B4F8A), c(0x8FC5E8), c(0xF4FBFF)), gradientMix = 1f),
        Filter("Duotone Purple", chroma = 0f, gradient = intArrayOf(c(0x1B0B3A), c(0x7B2FF7), c(0xFFB86B)), gradientMix = 1f),
        Filter("Duotone Pink Teal", chroma = 0f, gradient = intArrayOf(c(0x00334E), c(0x1FA2A6), c(0xFF7EB3), c(0xFFF0F5)), gradientMix = 1f),
        Filter("Fire", chroma = 0f, gradient = intArrayOf(c(0x000000), c(0x7A0A0A), c(0xE8501A), c(0xFFD04A), c(0xFFFFFF)), gradientMix = 1f),
        Filter("Ice", chroma = 0f, gradient = intArrayOf(c(0x000814), c(0x1D4E89), c(0x7FD6F5), c(0xFFFFFF)), gradientMix = 1f),
        Filter("Matrix", chroma = 0f, gradient = intArrayOf(c(0x000000), c(0x003B12), c(0x00FF55), c(0xD8FFE0)), gradientMix = 1f, contrast = 1.1f),
        Filter("Gold & Black", chroma = 0f, gradient = intArrayOf(c(0x000000), c(0x5A4000), c(0xE6B422), c(0xFFF3B0)), gradientMix = 1f),
        Filter("Red Pop", popHue = 0f, popWidth = 35f, chroma = 1.7f, contrast = 1.1f),
        Filter("Orange Pop", popHue = 30f, popWidth = 30f, chroma = 1.7f, contrast = 1.1f),
        Filter("Yellow Pop", popHue = 60f, popWidth = 30f, chroma = 1.7f, contrast = 1.1f),
        Filter("Green Pop", popHue = 120f, popWidth = 50f, chroma = 1.7f, contrast = 1.1f),
        Filter("Blue Pop", popHue = 220f, popWidth = 50f, chroma = 1.7f, contrast = 1.1f),
        Filter("Pink Pop", popHue = 320f, popWidth = 45f, chroma = 1.7f, contrast = 1.1f),
        Filter("Hue Pink", hue = 70f, chroma = 1.2f),
        Filter("Hue Teal", hue = -90f, chroma = 1.2f),
        Filter("Hue Violet", hue = 140f, chroma = 1.15f),
        Filter("Poster", chroma = 1.5f, posterize = 5, contrast = 1.15f),
        Filter("Noir Tint", chroma = 0.25f, contrast = 1.35f, brightness = -0.04f, shadow = c(0x0A1630), highlight = c(0xE8E8F0), tone = 0.3f, vignette = 0.5f, grain = 0.05f)
    )

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    private fun gradLut(f: Filter): FloatArray? {
        val g = f.gradient ?: return null
        val lut = FloatArray(256 * 3)
        for (i in 0 until 256) {
            val t = i / 255f * (g.size - 1)
            val k = min(g.size - 2, floor(t).toInt())
            val u = t - k
            for (ch in 0 until 3) {
                val sh = 16 - 8 * ch
                val c0 = ((g[k] shr sh) and 255) / 255f
                val c1 = ((g[k + 1] shr sh) and 255) / 255f
                lut[i * 3 + ch] = lerp(c0, c1, u)
            }
        }
        return lut
    }

    private fun hash(i: Int): Float {
        var x = i * 374761393 + 668265263
        x = (x xor (x ushr 13)) * 1274126177
        x = x xor (x ushr 16)
        return (x and 0xFFFF) / 65535f - 0.5f
    }

    /**
     * Renders a Lab image through a filter into ARGB pixels.
     * @param color 0..2 overall color intensity from the slider.
     * @param amount 0..1 how much of the filter to apply (1 = full).
     */
    fun render(img: LabImage, f: Filter, color: Float, amount: Float): IntArray {
        val w = img.w; val h = img.h
        val out = IntArray(w * h)
        val lut = gradLut(f)
        val rot = f.hue * PI.toFloat() / 180f
        val cr = cos(rot); val sr = sin(rot)
        val rgb = FloatArray(3)
        val plain = FloatArray(3)
        val needMix = amount < 0.999f
        val cx = w / 2f; val cy = h / 2f
        val maxD = cx * cx + cy * cy
        val m = f.matrix
        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                val l = img.l[i]
                val a0 = img.a[i] * color; val b0 = img.b[i] * color
                if (needMix) LabMath.labToRgb(l, a0, b0, plain)
                val a1 = (a0 * cr - b0 * sr) * f.chroma
                val b1 = (a0 * sr + b0 * cr) * f.chroma
                LabMath.labToRgb(l, a1, b1, rgb)
                var r = rgb[0]; var g = rgb[1]; var b = rgb[2]
                if (m != null) {
                    val nr = m[0] * r + m[1] * g + m[2] * b
                    val ng = m[3] * r + m[4] * g + m[5] * b
                    val nb = m[6] * r + m[7] * g + m[8] * b
                    r = nr; g = ng; b = nb
                }
                if (f.warm != 0f) { r += f.warm; b -= f.warm; g += f.warm * 0.25f }
                if (f.popHue >= 0f) {
                    val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
                    val d = mx - mn
                    var keep = 0f
                    if (d > 0.04f) {
                        var hh = when (mx) {
                            r -> 60f * (((g - b) / d + 6f) % 6f)
                            g -> 60f * ((b - r) / d + 2f)
                            else -> 60f * ((r - g) / d + 4f)
                        }
                        var dh = abs(hh - f.popHue); if (dh > 180f) dh = 360f - dh
                        keep = (1f - (dh - f.popWidth * 0.5f) / (f.popWidth * 0.5f)).coerceIn(0f, 1f)
                    }
                    val lum = 0.299f * r + 0.587f * g + 0.114f * b
                    r = lerp(lum, r, keep); g = lerp(lum, g, keep); b = lerp(lum, b, keep)
                }
                if (f.contrast != 1f) { r = (r - 0.5f) * f.contrast + 0.5f; g = (g - 0.5f) * f.contrast + 0.5f; b = (b - 0.5f) * f.contrast + 0.5f }
                r += f.brightness; g += f.brightness; b += f.brightness
                if (f.gamma != 1f) {
                    val ig = 1f / f.gamma
                    r = Math.pow(max(0f, r).toDouble(), ig.toDouble()).toFloat()
                    g = Math.pow(max(0f, g).toDouble(), ig.toDouble()).toFloat()
                    b = Math.pow(max(0f, b).toDouble(), ig.toDouble()).toFloat()
                }
                val lum = (0.299f * r + 0.587f * g + 0.114f * b).coerceIn(0f, 1f)
                if (f.shadow != 0) {
                    val k = (1f - lum) * (1f - lum) * f.tone
                    r = lerp(r, ((f.shadow shr 16) and 255) / 255f, k)
                    g = lerp(g, ((f.shadow shr 8) and 255) / 255f, k)
                    b = lerp(b, (f.shadow and 255) / 255f, k)
                }
                if (f.highlight != 0) {
                    val k = lum * lum * f.tone
                    r = lerp(r, ((f.highlight shr 16) and 255) / 255f, k)
                    g = lerp(g, ((f.highlight shr 8) and 255) / 255f, k)
                    b = lerp(b, (f.highlight and 255) / 255f, k)
                }
                if (lut != null) {
                    val li = (lum * 255f + 0.5f).toInt().coerceIn(0, 255) * 3
                    r = lerp(r, lut[li], f.gradientMix); g = lerp(g, lut[li + 1], f.gradientMix); b = lerp(b, lut[li + 2], f.gradientMix)
                }
                if (f.posterize > 1) {
                    val n = (f.posterize - 1).toFloat()
                    r = floor(r.coerceIn(0f, 1f) * n + 0.5f) / n; g = floor(g.coerceIn(0f, 1f) * n + 0.5f) / n; b = floor(b.coerceIn(0f, 1f) * n + 0.5f) / n
                }
                if (f.fade > 0f) { r = f.fade + r * (1f - f.fade); g = f.fade + g * (1f - f.fade); b = f.fade + b * (1f - f.fade) }
                if (f.vignette > 0f) {
                    val dx = x - cx; val dy = y - cy
                    val v = 1f - f.vignette * (dx * dx + dy * dy) / maxD
                    r *= v; g *= v; b *= v
                }
                if (f.grain > 0f) { val n = hash(i) * f.grain * 2f; r += n; g += n; b += n }
                if (needMix) { r = lerp(plain[0], r, amount); g = lerp(plain[1], g, amount); b = lerp(plain[2], b, amount) }
                val ri = (r.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                val gi = (g.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                val bi = (b.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                out[i] = (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
            }
        }
        return out
    }

    @Suppress("unused")
    private fun len(x: Float, y: Float) = sqrt(x * x + y * y)
}
