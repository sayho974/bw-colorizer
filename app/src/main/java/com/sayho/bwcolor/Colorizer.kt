package com.sayho.bwcolor

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.cbrt
import kotlin.math.max
import kotlin.math.min

/** Lab planes of a colorized image. L is 0..100, a and b roughly -110..110. */
class LabImage(val w: Int, val h: Int, val l: FloatArray, val a: FloatArray, val b: FloatArray) {
    /** Cheap box downscale used for thumbnails. */
    fun scaled(maxSide: Int): LabImage {
        val s = max(w, h).toFloat() / maxSide
        if (s <= 1f) return this
        val nw = max(1, (w / s).toInt()); val nh = max(1, (h / s).toInt())
        val nl = FloatArray(nw * nh); val na = FloatArray(nw * nh); val nb = FloatArray(nw * nh)
        for (y in 0 until nh) {
            val sy = min(h - 1, (y * s).toInt())
            for (x in 0 until nw) {
                val sx = min(w - 1, (x * s).toInt())
                val i = sy * w + sx
                nl[y * nw + x] = l[i]; na[y * nw + x] = a[i]; nb[y * nw + x] = b[i]
            }
        }
        return LabImage(nw, nh, nl, na, nb)
    }
}

object LabMath {
    private val SRGB_TO_LIN = FloatArray(256) { i ->
        val c = i / 255f
        if (c <= 0.04045f) c / 12.92f else Math.pow(((c + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
    }
    private const val LUT_N = 8192
    private val LIN_TO_SRGB = FloatArray(LUT_N + 1) { i ->
        val c = i / LUT_N.toFloat()
        if (c <= 0.0031308f) c * 12.92f else (1.055 * Math.pow(c.toDouble(), 1 / 2.4) - 0.055).toFloat()
    }

    fun linToSrgb(c: Float): Float {
        val v = if (c < 0f) 0f else if (c > 1f) 1f else c
        return LIN_TO_SRGB[(v * LUT_N + 0.5f).toInt()]
    }

    private fun f(t: Float): Float = if (t > 216f / 24389f) cbrt(t) else (24389f / 27f * t + 16f) / 116f
    private fun finv(t: Float): Float {
        val t3 = t * t * t
        return if (t3 > 216f / 24389f) t3 else (116f * t - 16f) / (24389f / 27f)
    }

    /** L (0..100) from an sRGB ARGB int. */
    fun lightness(argb: Int): Float {
        val r = SRGB_TO_LIN[(argb shr 16) and 255]
        val g = SRGB_TO_LIN[(argb shr 8) and 255]
        val b = SRGB_TO_LIN[argb and 255]
        val y = 0.2126729f * r + 0.7151522f * g + 0.0721750f * b
        return 116f * f(y) - 16f
    }

    /** sRGB 0..1 floats from Lab, written into out[0..2]. */
    fun labToRgb(l: Float, a: Float, b: Float, out: FloatArray) {
        val fy = (l + 16f) / 116f
        val fx = fy + a / 500f
        val fz = fy - b / 200f
        val x = finv(fx) * 0.95047f
        val y = finv(fy)
        val z = finv(fz) * 1.08883f
        val r = 3.2404542f * x - 1.5371385f * y - 0.4985314f * z
        val g = -0.9692660f * x + 1.8760108f * y + 0.0415560f * z
        val bl = 0.0556434f * x - 0.2040259f * y + 1.0572252f * z
        out[0] = linToSrgb(r); out[1] = linToSrgb(g); out[2] = linToSrgb(bl)
    }
}

/** Runs the bundled DDColor (tiny) TFLite model fully on the device. */
class Colorizer(private val ctx: Context) {
    companion object {
        const val MODEL_FILE = "ddcolor_tiny_fp16.tflite"
        const val SIZE = 512
        const val MAX_SIDE = 2048
    }

    private var interpreter: Interpreter? = null

    private fun get(): Interpreter {
        interpreter?.let { return it }
        val fd = ctx.assets.openFd(MODEL_FILE)
        val buf = FileInputStream(fd.fileDescriptor).channel.map(
            FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength
        )
        val opts = Interpreter.Options().setNumThreads(max(2, min(4, Runtime.getRuntime().availableProcessors())))
        val it = Interpreter(buf, opts)
        interpreter = it
        return it
    }

    /** bmp must be at most MAX_SIDE on its long edge. */
    fun colorize(bmp: Bitmap): LabImage {
        val w = bmp.width; val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val lch = FloatArray(w * h)
        val gray = IntArray(w * h)
        val rgb = FloatArray(3)
        for (i in px.indices) {
            val l = LabMath.lightness(px[i])
            lch[i] = l
            LabMath.labToRgb(l, 0f, 0f, rgb)
            val g = (rgb[0] * 255f + 0.5f).toInt().coerceIn(0, 255)
            gray[i] = (0xFF shl 24) or (g shl 16) or (g shl 8) or g
        }
        val gb = Bitmap.createBitmap(gray, w, h, Bitmap.Config.ARGB_8888)
        val sm = Bitmap.createScaledBitmap(gb, SIZE, SIZE, true)
        gb.recycle()
        val sp = IntArray(SIZE * SIZE)
        sm.getPixels(sp, 0, SIZE, 0, 0, SIZE, SIZE)
        sm.recycle()

        val input = ByteBuffer.allocateDirect(4 * 3 * SIZE * SIZE).order(ByteOrder.nativeOrder())
        val plane = SIZE * SIZE
        val fb = input.asFloatBuffer()
        for (c in 0 until 3) {
            val shift = 16 - 8 * c
            for (i in 0 until plane) fb.put(c * plane + i, ((sp[i] shr shift) and 255) / 255f)
        }
        val output = ByteBuffer.allocateDirect(4 * 2 * SIZE * SIZE).order(ByteOrder.nativeOrder())
        input.rewind(); output.rewind()
        get().run(input, output)
        output.rewind()
        val of = output.asFloatBuffer()
        val a512 = FloatArray(plane); val b512 = FloatArray(plane)
        of.get(a512, 0, plane); of.get(b512, 0, plane)

        val a = FloatArray(w * h); val b = FloatArray(w * h)
        bilinear(a512, a, w, h); bilinear(b512, b, w, h)
        return LabImage(w, h, lch, a, b)
    }

    private fun bilinear(src: FloatArray, dst: FloatArray, w: Int, h: Int) {
        val fx = SIZE.toFloat() / w; val fy = SIZE.toFloat() / h
        for (y in 0 until h) {
            val sy = ((y + 0.5f) * fy - 0.5f).coerceIn(0f, SIZE - 1f)
            val y0 = sy.toInt(); val y1 = min(SIZE - 1, y0 + 1); val ty = sy - y0
            for (x in 0 until w) {
                val sx = ((x + 0.5f) * fx - 0.5f).coerceIn(0f, SIZE - 1f)
                val x0 = sx.toInt(); val x1 = min(SIZE - 1, x0 + 1); val tx = sx - x0
                val top = src[y0 * SIZE + x0] * (1 - tx) + src[y0 * SIZE + x1] * tx
                val bot = src[y1 * SIZE + x0] * (1 - tx) + src[y1 * SIZE + x1] * tx
                dst[y * w + x] = top * (1 - ty) + bot * ty
            }
        }
    }

    fun close() { interpreter?.close(); interpreter = null }
}
