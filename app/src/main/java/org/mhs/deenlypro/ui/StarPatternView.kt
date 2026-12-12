package org.mhs.deenlypro.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.provider.Settings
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

    /**
     * When true the rows drift sideways, even rows to the left and odd rows to the right.
     * Skipped when the system has animations turned off.
     */
    var animated: Boolean = false
        set(v) {
            field = v
            invalidate()
        }

    private val speed = context.dpf(7f) // dp per second

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun animationsEnabled(): Boolean = try {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    } catch (_: Exception) {
        true
    }

    /** Decorative only: never ask for space, just fill whatever the parent gives. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(resolveSize(0, widthMeasureSpec), resolveSize(0, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        val tile = context.dpf(60f)
        val half = context.dpf(16f)
        val moving = animated && animationsEnabled()
        val travel = if (moving) (SystemClock.uptimeMillis() / 1000f * speed) % tile else 0f
        var row = 0
        var y = 0f
        while (y < height + tile) {
            // Even rows slide left, odd rows slide right; one tile of travel loops seamlessly.
            val offset = if (row % 2 == 0) -travel else travel
            var x = offset - tile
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
            row++
        }
        if (moving) postInvalidateOnAnimation()
    }
}
