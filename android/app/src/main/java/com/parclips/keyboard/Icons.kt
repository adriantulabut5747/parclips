package com.parclips.keyboard

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable

/** Line icons drawn in a 24-unit box, so the keyboard needs no image files. */
class Icon(private val kind: Kind, color: Int, private val filled: Boolean = false) : Drawable() {
    enum class Kind { CLIPBOARD, GEAR, SHIFT, SHIFT_LOCK, BACKSPACE, ENTER, PIN, TRASH, GLOBE, CHECK, SEARCH }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = 2.2f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }

    fun setColor(c: Int) { paint.color = c; fill.color = c; invalidateSelf() }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val s = minOf(b.width(), b.height()) / 24f
        canvas.save()
        canvas.translate(b.left + (b.width() - 24 * s) / 2, b.top + (b.height() - 24 * s) / 2)
        canvas.scale(s, s)
        val p = Path()
        when (kind) {
            Kind.CLIPBOARD -> {
                canvas.drawRoundRect(RectF(6f, 4f, 18f, 21f), 2.5f, 2.5f, paint)
                p.moveTo(9.5f, 4f); p.lineTo(9.5f, 3f); p.lineTo(14.5f, 3f); p.lineTo(14.5f, 4f)
                p.moveTo(9f, 10f); p.lineTo(15f, 10f); p.moveTo(9f, 14f); p.lineTo(15f, 14f)
                canvas.drawPath(p, paint)
            }
            Kind.GEAR -> {
                canvas.drawCircle(12f, 12f, 3f, paint)
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    val c = Math.cos(a).toFloat(); val sn = Math.sin(a).toFloat()
                    p.moveTo(12 + c * 6.5f, 12 + sn * 6.5f); p.lineTo(12 + c * 9f, 12 + sn * 9f)
                }
                canvas.drawCircle(12f, 12f, 6.5f, paint)
                canvas.drawPath(p, paint)
            }
            Kind.SHIFT, Kind.SHIFT_LOCK -> {
                p.moveTo(12f, 4f); p.lineTo(4f, 12f); p.lineTo(8.5f, 12f); p.lineTo(8.5f, 18f)
                p.lineTo(15.5f, 18f); p.lineTo(15.5f, 12f); p.lineTo(20f, 12f); p.close()
                canvas.drawPath(p, if (filled) fill else paint)
                if (kind == Kind.SHIFT_LOCK) canvas.drawLine(8.5f, 21f, 15.5f, 21f, paint)
            }
            Kind.BACKSPACE -> {
                p.moveTo(9f, 6f); p.lineTo(19f, 6f); p.quadTo(20.5f, 6f, 20.5f, 7.5f); p.lineTo(20.5f, 16.5f)
                p.quadTo(20.5f, 18f, 19f, 18f); p.lineTo(9f, 18f); p.lineTo(3.5f, 12f); p.close()
                p.moveTo(11.5f, 9.5f); p.lineTo(16.5f, 14.5f); p.moveTo(16.5f, 9.5f); p.lineTo(11.5f, 14.5f)
                canvas.drawPath(p, paint)
            }
            Kind.ENTER -> {
                p.moveTo(19f, 6f); p.lineTo(19f, 11f); p.quadTo(19f, 14f, 16f, 14f); p.lineTo(5f, 14f)
                p.moveTo(9f, 10f); p.lineTo(5f, 14f); p.lineTo(9f, 18f)
                canvas.drawPath(p, paint)
            }
            Kind.PIN -> {
                val pts = floatArrayOf(12f, 3.5f, 14.5f, 8.7f, 20.2f, 9.5f, 16.1f, 13.5f, 17.1f, 19.2f, 12f, 16.5f, 6.9f, 19.2f, 7.9f, 13.5f, 3.8f, 9.5f, 9.5f, 8.7f)
                p.moveTo(pts[0], pts[1]); var i = 2
                while (i < pts.size) { p.lineTo(pts[i], pts[i + 1]); i += 2 }
                p.close()
                if (filled) canvas.drawPath(p, fill)
                canvas.drawPath(p, paint)
            }
            Kind.TRASH -> {
                p.moveTo(5f, 7f); p.lineTo(19f, 7f); p.moveTo(10f, 7f); p.lineTo(10f, 5f); p.lineTo(14f, 5f); p.lineTo(14f, 7f)
                p.moveTo(7f, 7f); p.lineTo(8f, 19f); p.quadTo(8.2f, 21f, 10f, 21f); p.lineTo(14f, 21f); p.quadTo(15.8f, 21f, 16f, 19f); p.lineTo(17f, 7f)
                canvas.drawPath(p, paint)
            }
            Kind.GLOBE -> {
                canvas.drawCircle(12f, 12f, 8.5f, paint)
                canvas.drawOval(RectF(8.5f, 3.5f, 15.5f, 20.5f), paint)
                canvas.drawLine(3.5f, 12f, 20.5f, 12f, paint)
            }
            Kind.CHECK -> { p.moveTo(5f, 12.5f); p.lineTo(9.5f, 17f); p.lineTo(19f, 7.5f); canvas.drawPath(p, paint) }
            Kind.SEARCH -> { canvas.drawCircle(11f, 11f, 6.5f, paint); canvas.drawLine(16f, 16f, 20f, 20f, paint) }
        }
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha; fill.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter; fill.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
