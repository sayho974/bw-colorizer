package com.sayho.bwcolor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

/** Before/after view: the original on the left of the divider, the colorized result on the right. */
class CompareView(ctx: Context) : View(ctx) {
    var before: Bitmap? = null
        set(v) { field = v; invalidate() }
    var after: Bitmap? = null
        set(v) { field = v; invalidate() }
    private var split = 0.5f
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = 4f }
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val arrow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#101014"); strokeWidth = 5f; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 34f; setShadowLayer(6f, 0f, 0f, Color.BLACK) }

    private fun fit(bmp: Bitmap): RectF {
        val s = min(width.toFloat() / bmp.width, height.toFloat() / bmp.height)
        val w = bmp.width * s; val h = bmp.height * s
        val l = (width - w) / 2f; val t = (height - h) / 2f
        return RectF(l, t, l + w, t + h)
    }

    override fun onDraw(c: Canvas) {
        val b = before ?: return
        val a = after
        val r = fit(b)
        c.drawBitmap(b, null, r, paint)
        if (a == null) return
        val x = r.left + r.width() * split
        c.save()
        c.clipRect(x, r.top, r.right, r.bottom)
        c.drawBitmap(a, Rect(0, 0, a.width, a.height), r, paint)
        c.restore()
        c.drawLine(x, r.top, x, r.bottom, line)
        val cy = (r.top + r.bottom) / 2f
        c.drawCircle(x, cy, 30f, knob)
        c.drawLine(x - 12f, cy, x - 4f, cy - 8f, arrow); c.drawLine(x - 12f, cy, x - 4f, cy + 8f, arrow)
        c.drawLine(x + 12f, cy, x + 4f, cy - 8f, arrow); c.drawLine(x + 12f, cy, x + 4f, cy + 8f, arrow)
        c.drawText("B&W", r.left + 14f, r.top + 44f, label)
        val w = label.measureText("Color")
        c.drawText("Color", r.right - w - 14f, r.top + 44f, label)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val b = before ?: return false
        if (after == null) return false
        parent?.requestDisallowInterceptTouchEvent(true)
        val r = fit(b)
        when (e.action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                split = ((e.x - r.left) / r.width()).coerceIn(0f, 1f)
                invalidate()
            }
        }
        return true
    }
}
