package org.mhs.deenlypro.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import org.mhs.deenlypro.R

/** Circular progress: [done] out of [total]. */
class RingProgressView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var done = 0
    private var total = 1

    fun setProgress(done: Int, total: Int) {
        this.done = done.coerceAtLeast(0)
        this.total = total.coerceAtLeast(1)
        invalidate()
    }

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = 0x40FFFFFF
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = ContextCompat.getColor(context, R.color.gold)
    }
    private val oval = RectF()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(canvas: Canvas) {
        val stroke = context.dpf(8f)
        track.strokeWidth = stroke
        fill.strokeWidth = stroke
        val inset = stroke / 2f + context.dpf(2f)
        oval.set(inset, inset, width - inset, height - inset)
        canvas.drawArc(oval, -90f, 360f, false, track)
        if (done > 0) canvas.drawArc(oval, -90f, 360f * done.coerceAtMost(total) / total, false, fill)
    }
}
