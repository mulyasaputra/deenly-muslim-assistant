package org.mhs.deenlypro.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import org.mhs.deenlypro.R

/** Decorative tiled eight-pointed-star outline (two rotated squares). */
class StarPatternView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dpf(1f)
        color = ContextCompat.getColor(context, R.color.pattern_line)
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** Decorative only: never ask for space, just fill whatever the parent gives. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(resolveSize(0, widthMeasureSpec), resolveSize(0, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        val tile = context.dpf(60f)
        val half = context.dpf(16f)
        var y = 0f
        while (y < height + tile) {
            var x = 0f
            while (x < width + tile) {
                val cx = x + tile / 2f
                val cy = y + tile / 2f
                canvas.drawRect(cx - half, cy - half, cx + half, cy + half, paint)
                canvas.save()
                canvas.rotate(45f, cx, cy)
                canvas.drawRect(cx - half, cy - half, cx + half, cy + half, paint)
                canvas.restore()
                x += tile
            }
            y += tile
        }
    }
}
