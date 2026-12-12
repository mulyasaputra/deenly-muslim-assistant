package org.mhs.deenlypro.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import org.mhs.deenlypro.R
import org.mhs.deenlypro.util.QiblaUtil
import kotlin.math.abs
import kotlin.math.min

/**
 * Qibla compass. The dial rotates against the phone heading (north stays north), the Kaaba marker
 * sits on the dial at the qibla bearing. When the marker is under the fixed pointer at the top
 * the phone faces the qibla: the dial glows and [onAlignedChanged] fires.
 */
class QiblaCompassView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onAlignedChanged: ((Boolean) -> Unit)? = null
    /** Signed degrees the phone must turn (positive = clockwise / right) to face the qibla. */
    var onDelta: ((Float) -> Unit)? = null

    private var qibla = 0f
    private var shownHeading = 0f
    private var hasHeading = false
    private var aligned = false
    private var pulse = 0f
    private var intro = 1f

    private val gold = ContextCompat.getColor(context, R.color.gold)
    private val onDark = ContextCompat.getColor(context, R.color.on_dark)

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val rect = RectF()

    private val pulser = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1400
        repeatMode = ValueAnimator.REVERSE
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { pulse = it.animatedValue as Float; invalidate() }
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun setQibla(bearing: Float) {
        qibla = bearing
        evaluate()
        invalidate()
    }

    /** Feed the raw heading (true north, degrees); smoothing happens here. */
    fun setHeading(target: Float) {
        if (!hasHeading) {
            shownHeading = target
            hasHeading = true
        } else {
            shownHeading = (shownHeading + QiblaUtil.delta(shownHeading, target) * 0.16f + 360f) % 360f
        }
        evaluate()
        invalidate()
    }

    private fun evaluate() {
        if (!hasHeading) return
        val d = QiblaUtil.delta(shownHeading, qibla)
        onDelta?.invoke(d)
        val now = abs(d) < 3f
        if (now != aligned) {
            aligned = now
            onAlignedChanged?.invoke(now)
        }
    }

    /** Spin-and-settle entrance. */
    fun playIntro() {
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1100
            interpolator = DecelerateInterpolator(2f)
            addUpdateListener { intro = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        pulser.start()
    }

    override fun onDetachedFromWindow() {
        pulser.cancel()
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, w)
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val pad = context.dpf(44f)
        val r = min(cx, cy) - pad
        val scale = 0.82f + 0.18f * intro

        canvas.save()
        canvas.scale(scale, scale, cx, cy)

        // Glow behind the dial: soft always, strong gold when aligned.
        val glowStrength = if (aligned) 0.35f + 0.35f * pulse else 0.10f + 0.05f * pulse
        // The glow must end inside the view bounds, otherwise its edges get cut off.
        val glowR = min(cx, cy)
        fill.shader = RadialGradient(
            cx, cy, glowR,
            intArrayOf(withAlpha(gold, glowStrength), withAlpha(gold, 0f)),
            floatArrayOf((r / glowR) * 0.85f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, glowR, fill)
        fill.shader = null

        // Dial body.
        fill.color = withAlpha(0xFFFFFF, 0.07f)
        canvas.drawCircle(cx, cy, r, fill)
        stroke.strokeWidth = context.dpf(if (aligned) 3f else 2f)
        stroke.color = withAlpha(gold, if (aligned) 1f else 0.65f)
        canvas.drawCircle(cx, cy, r, stroke)
        stroke.strokeWidth = context.dpf(1f)
        stroke.color = withAlpha(gold, 0.25f)
        canvas.drawCircle(cx, cy, r * 0.62f, stroke)

        // Rotating part.
        val spin = (1f - intro) * 140f
        canvas.save()
        canvas.rotate(-shownHeading - spin, cx, cy)

        // Ticks.
        for (deg in 0 until 360 step 5) {
            val major = deg % 30 == 0
            val len = context.dpf(if (major) 12f else 6f)
            stroke.strokeWidth = context.dpf(if (major) 2f else 1f)
            stroke.color = withAlpha(onDark, if (major) 0.9f else 0.4f)
            canvas.save()
            canvas.rotate(deg.toFloat(), cx, cy)
            canvas.drawLine(cx, cy - r + context.dpf(4f), cx, cy - r + context.dpf(4f) + len, stroke)
            canvas.restore()
        }

        // Cardinal letters.
        text.textSize = context.dpf(17f)
        val letters = arrayOf("U", "T", "S", "B") // Utara, Timur, Selatan, Barat
        for (i in 0..3) {
            text.color = if (i == 0) gold else withAlpha(onDark, 0.85f)
            canvas.save()
            canvas.rotate(i * 90f, cx, cy)
            canvas.drawText(letters[i], cx, cy - r + context.dpf(40f), text)
            canvas.restore()
        }

        // Inner star ornament.
        stroke.strokeWidth = context.dpf(1f)
        stroke.color = withAlpha(gold, 0.30f)
        val half = r * 0.30f
        for (k in 0..1) {
            canvas.save()
            canvas.rotate(k * 45f, cx, cy)
            canvas.drawRect(cx - half, cy - half, cx + half, cy + half, stroke)
            canvas.restore()
        }

        // Line + Kaaba marker at the qibla bearing.
        canvas.save()
        canvas.rotate(qibla, cx, cy)
        stroke.strokeWidth = context.dpf(2f)
        stroke.color = withAlpha(gold, 0.55f)
        canvas.drawLine(cx, cy - context.dpf(14f), cx, cy - r * 0.62f, stroke)
        drawKaaba(canvas, cx, cy - r * 0.80f, context.dpf(26f))
        canvas.restore()

        canvas.restore() // rotating part

        // Fixed pointer at the top (phone's facing direction), outside the dial.
        fill.color = gold
        val ph = context.dpf(14f)
        val pw = context.dpf(10f)
        val py = cy - r - context.dpf(6f)
        val path = android.graphics.Path().apply {
            moveTo(cx, py + ph)
            lineTo(cx - pw, py)
            lineTo(cx + pw, py)
            close()
        }
        canvas.drawPath(path, fill)

        // Center hub.
        fill.color = withAlpha(gold, 0.95f)
        canvas.drawCircle(cx, cy, context.dpf(7f) + (if (aligned) 2f * pulse else 0f), fill)
        fill.color = ContextCompat.getColor(context, R.color.green_900)
        canvas.drawCircle(cx, cy, context.dpf(3f), fill)

        canvas.restore()
    }

    private fun drawKaaba(canvas: Canvas, cx: Float, cy: Float, size: Float) {
        val half = size / 2f
        // Soft halo.
        fill.color = withAlpha(gold, 0.25f)
        canvas.drawCircle(cx, cy, half * 1.25f, fill)
        // Body.
        rect.set(cx - half * 0.85f, cy - half * 0.85f, cx + half * 0.85f, cy + half * 0.85f)
        fill.color = 0xFF14110E.toInt()
        canvas.drawRoundRect(rect, size * 0.14f, size * 0.14f, fill)
        // Gold band (kiswa belt).
        fill.color = gold
        canvas.drawRect(rect.left, rect.top + rect.height() * 0.28f, rect.right, rect.top + rect.height() * 0.40f, fill)
        // Door.
        rect.set(cx - half * 0.18f, cy + half * 0.05f, cx + half * 0.30f, cy + half * 0.85f)
        canvas.drawRect(rect, fill)
    }

    private fun withAlpha(color: Int, a: Float): Int {
        val alpha = (a.coerceIn(0f, 1f) * 255).toInt()
        return (alpha shl 24) or (color and 0x00FFFFFF)
    }
}
