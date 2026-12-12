package org.mhs.deenlypro.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import org.mhs.deenlypro.R
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Animated figure-8 showing how to move the phone during calibration. */
class CalibrationView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val gold = ContextCompat.getColor(context, R.color.gold)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = context.dpf(3f)
        color = 0x40FFFFFF
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val path = Path()
    private var t = 0f

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 3200
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { t = it.animatedValue as Float; invalidate() }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    private fun px(a: Float, u: Float, cx: Float): Float = cx + a * cos(u) / (1f + sin(u) * sin(u))
    private fun py(a: Float, u: Float, cy: Float): Float = cy + a * 0.55f * sin(u) * cos(u) / (1f + sin(u) * sin(u)) * 2f

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val a = min(width / 2f - context.dpf(12f), height * 1.2f)

        path.reset()
        for (i in 0..120) {
            val u = (i / 120f) * (2f * Math.PI.toFloat())
            val x = px(a, u, cx)
            val y = py(a, u, cy)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        canvas.drawPath(path, line)

        // Dot with a fading trail.
        val twoPi = 2f * Math.PI.toFloat()
        for (k in 24 downTo 0) {
            val u = (t - k * 0.006f) * twoPi
            val alpha = ((1f - k / 24f) * 200).toInt()
            dot.color = (alpha shl 24) or (gold and 0x00FFFFFF)
            canvas.drawCircle(px(a, u, cx), py(a, u, cy), context.dpf(if (k == 0) 7f else 5f * (1f - k / 30f)), dot)
        }
    }
}
