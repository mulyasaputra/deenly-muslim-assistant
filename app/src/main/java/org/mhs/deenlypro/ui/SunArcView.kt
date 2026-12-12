package org.mhs.deenlypro.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import org.mhs.deenlypro.R

/** Half-circle "path of the sun" between sunrise and maghrib with a marker at the current time. */
class SunArcView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    /** 0 = sunrise, 1 = maghrib. */
    var progress: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    /** Hide the marker outside daylight hours. */
    var showSun: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    private val gold = ContextCompat.getColor(context, R.color.gold)
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = 0x80FFFFFF.toInt()
    }
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = gold
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = gold
        alpha = 80
    }
    private val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = gold
    }
    private val oval = RectF()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(canvas: Canvas) {
        val s = width / 260f
        val cx = 130f * s
        val cy = 130f * s
        val r = 110f * s
        oval.set(cx - r, cy - r, cx + r, cy + r)

        basePaint.strokeWidth = 5f * s
        basePaint.pathEffect = DashPathEffect(floatArrayOf(0.1f, 11f * s), 0f)
        canvas.drawArc(oval, 180f, 180f, false, basePaint)

        if (progress > 0f) {
            progressPaint.strokeWidth = 5f * s
            canvas.drawArc(oval, 180f, 180f * progress, false, progressPaint)
        }
        if (showSun) {
            val angle = Math.toRadians((180f + 180f * progress).toDouble())
            val x = cx + r * Math.cos(angle).toFloat()
            val y = cy + r * Math.sin(angle).toFloat()
            canvas.drawCircle(x, y, 14f * s, glowPaint)
            canvas.drawCircle(x, y, 7f * s, sunPaint)
        }
    }
}
