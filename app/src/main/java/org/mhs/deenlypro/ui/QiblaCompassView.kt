package org.mhs.deenlypro.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import org.mhs.deenlypro.R
import org.mhs.deenlypro.util.QiblaUtil
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Qibla compass. The dial rotates against the phone heading (north stays north), the Kaaba marker
 * sits on the dial at the qibla bearing. When the marker is under the fixed pointer at the top
 * the phone faces the qibla: the dial glows and [onAlignedChanged] fires. If the phone then stays
 * aligned for [PORTAL_DELAY_MS], a golden octagram portal opens over the dial.
 */
class QiblaCompassView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onAlignedChanged: ((Boolean) -> Unit)? = null
    /** Signed degrees the phone must turn (positive = clockwise / right) to face the qibla. */
    var onDelta: ((Float) -> Unit)? = null
    /** Fired when the portal opens (true) or collapses (false). */
    var onPortalChanged: ((Boolean) -> Unit)? = null

    /** When false (poor sensor accuracy) the view never reports "aligned" or glows gold. */
    var alignEnabled: Boolean = true
        set(v) {
            field = v
            evaluate()
            invalidate()
        }

    private var qibla = 0f
    private var shownHeading = 0f
    private var hasHeading = false
    private var aligned = false
    private var pulse = 0f
    private var intro = 1f

    // Portal state.
    private var portalP = 0f
    private var portalOpen = false
    private var portalAnim: ValueAnimator? = null
    private val openRunnable = Runnable { openPortal() }

    private val gold = ContextCompat.getColor(context, R.color.gold)
    private val orange = 0xFFFF9A3C.toInt()
    private val onDark = ContextCompat.getColor(context, R.color.on_dark)

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val rect = RectF()
    private val pointer = Path()

    // Cached portal geometry (unit radius) and shaders.
    private val octagram = Path()
    private val octMeasure: PathMeasure
    private val octLen: Float
    private val octSeg = Path()
    private val square1 = Path()
    private val square2 = Path()
    private var ringShader: Shader? = null
    private var glowShader: Shader? = null

    private val sparkCount = 72
    private val sparkAngle = FloatArray(sparkCount)
    private val sparkSpeed = FloatArray(sparkCount)
    private val sparkOff = FloatArray(sparkCount)
    private val sparkPhase = FloatArray(sparkCount)
    private val sparkSize = FloatArray(sparkCount)

    private val pulser = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1400
        repeatMode = ValueAnimator.REVERSE
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { pulse = it.animatedValue as Float; invalidate() }
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO

        fun vx(k: Int) = cos(Math.toRadians((k * 45 - 90).toDouble())).toFloat()
        fun vy(k: Int) = sin(Math.toRadians((k * 45 - 90).toDouble())).toFloat()
        // {8/3} octagram: one closed line visiting every vertex, skipping two each time.
        val order = intArrayOf(0, 3, 6, 1, 4, 7, 2, 5)
        order.forEachIndexed { i, k -> if (i == 0) octagram.moveTo(vx(k), vy(k)) else octagram.lineTo(vx(k), vy(k)) }
        octagram.close()
        octMeasure = PathMeasure(octagram, false)
        octLen = octMeasure.length
        // Two squares = {8/2}.
        for ((path, start) in listOf(square1 to 0, square2 to 1)) {
            for (j in 0..3) {
                val k = start + j * 2
                if (j == 0) path.moveTo(vx(k), vy(k)) else path.lineTo(vx(k), vy(k))
            }
            path.close()
        }

        val rnd = Random(7)
        for (i in 0 until sparkCount) {
            sparkAngle[i] = rnd.nextFloat() * 360f
            sparkSpeed[i] = (25f + rnd.nextFloat() * 80f) * (if (rnd.nextFloat() > 0.3f) 1f else -1f)
            sparkOff[i] = rnd.nextFloat()
            sparkPhase[i] = rnd.nextFloat()
            sparkSize[i] = 0.8f + rnd.nextFloat() * 1.8f
        }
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
        val now = alignEnabled && abs(d) < 3f
        if (now != aligned) {
            aligned = now
            onAlignedChanged?.invoke(now)
            if (now) {
                removeCallbacks(openRunnable)
                postDelayed(openRunnable, PORTAL_DELAY_MS)
            } else {
                removeCallbacks(openRunnable)
                closePortal()
            }
        }
    }

    private fun openPortal() {
        if (portalOpen || !aligned) return
        portalOpen = true
        onPortalChanged?.invoke(true)
        animatePortal(1f, 1400, DecelerateInterpolator(1.6f))
    }

    private fun closePortal() {
        if (!portalOpen && portalP == 0f) return
        val wasOpen = portalOpen
        portalOpen = false
        if (wasOpen) onPortalChanged?.invoke(false)
        animatePortal(0f, 380, DecelerateInterpolator())
    }

    private fun animatePortal(target: Float, ms: Long, interp: android.animation.TimeInterpolator) {
        portalAnim?.cancel()
        portalAnim = ValueAnimator.ofFloat(portalP, target).apply {
            duration = ms
            interpolator = interp
            addUpdateListener { portalP = it.animatedValue as Float; invalidate() }
            start()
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
        portalAnim?.cancel()
        removeCallbacks(openRunnable)
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, w)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val r = min(w, h) / 2f - context.dpf(44f)
        if (r <= 0f) return
        ringShader = SweepGradient(
            0f, 0f,
            intArrayOf(orange, gold, 0x00FF9A3C, 0x00FF9A3C, orange),
            floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        )
        glowShader = RadialGradient(
            0f, 0f, r,
            intArrayOf(0x00FF9A3C, 0x66FF9A3C),
            floatArrayOf(0.4f, 1f), Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val pad = context.dpf(44f)
        val r = min(cx, cy) - pad
        val scale = 0.82f + 0.18f * intro

        canvas.save()
        canvas.scale(scale, scale, cx, cy)

        // The glow must end inside the view bounds, otherwise its edges get cut off.
        val glowStrength = (if (aligned) 0.35f + 0.35f * pulse else 0.10f + 0.05f * pulse) + 0.2f * portalP
        val glowR = min(cx, cy)
        fill.shader = RadialGradient(
            cx, cy, glowR,
            intArrayOf(withAlpha(gold, glowStrength.coerceAtMost(1f)), withAlpha(gold, 0f)),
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
        pointer.reset()
        pointer.moveTo(cx, py + ph)
        pointer.lineTo(cx - pw, py)
        pointer.lineTo(cx + pw, py)
        pointer.close()
        canvas.drawPath(pointer, fill)

        // Center hub.
        fill.color = withAlpha(gold, 0.95f)
        canvas.drawCircle(cx, cy, context.dpf(7f) + (if (aligned) 2f * pulse else 0f), fill)
        fill.color = ContextCompat.getColor(context, R.color.green_900)
        canvas.drawCircle(cx, cy, context.dpf(3f), fill)

        if (portalP > 0.001f) drawPortal(canvas, cx, cy, r, portalP)

        canvas.restore()
    }

    /** Golden fire-ring portal with a traced octagram, runes, drifting sparks and the Kaaba at its heart. */
    private fun drawPortal(canvas: Canvas, cx: Float, cy: Float, r: Float, p: Float) {
        val t = (SystemClock.uptimeMillis() % 1_000_000L) / 1000f
        canvas.save()
        canvas.translate(cx, cy)

        // Dim the dial and add an amber glow near the edge.
        fill.color = withAlpha(0x06201D, 0.66f * p)
        canvas.drawCircle(0f, 0f, r * 0.97f, fill)
        fill.shader = glowShader
        fill.alpha = (255 * p).toInt()
        canvas.drawCircle(0f, 0f, r * 0.97f, fill)
        fill.shader = null
        fill.alpha = 255

        val ringR = r * (0.30f + 0.62f * p)
        stroke.strokeCap = Paint.Cap.ROUND

        // Shockwave while opening.
        if (p < 1f) {
            stroke.color = withAlpha(gold, (1f - p) * 0.9f)
            stroke.strokeWidth = context.dpf(2f) + context.dpf(3f) * (1f - p)
            canvas.drawCircle(0f, 0f, r * (0.15f + 0.9f * p), stroke)
        }

        // Rune ticks, rotating one way.
        canvas.save()
        canvas.rotate(-t * 18f)
        stroke.color = withAlpha(gold, 0.85f * p)
        stroke.strokeWidth = context.dpf(1.6f)
        for (i in 0 until 32) {
            val len = when {
                i % 4 == 0 -> context.dpf(10f)
                i % 2 == 0 -> context.dpf(6f)
                else -> context.dpf(3f)
            }
            canvas.save()
            canvas.rotate(i * 11.25f)
            canvas.drawLine(0f, -ringR * 0.86f, 0f, -ringR * 0.86f + len, stroke)
            canvas.restore()
        }
        canvas.restore()

        // Thin dashed ring.
        stroke.pathEffect = DashPathEffect(
            floatArrayOf(context.dpf(9f), context.dpf(6f), context.dpf(2f), context.dpf(6f)), t * context.dpf(40f)
        )
        stroke.color = withAlpha(orange, 0.8f * p)
        stroke.strokeWidth = context.dpf(1.5f)
        canvas.drawCircle(0f, 0f, ringR * 0.93f, stroke)
        stroke.pathEffect = null

        // Main fire ring.
        canvas.save()
        canvas.rotate(t * 45f)
        stroke.shader = ringShader
        stroke.strokeWidth = context.dpf(5.5f) * (0.5f + 0.5f * p)
        stroke.alpha = (255 * p).toInt()
        canvas.drawCircle(0f, 0f, ringR, stroke)
        stroke.shader = null
        canvas.restore()

        // Gold circles that frame the octagram.
        val ro = ringR * 0.80f
        stroke.color = withAlpha(gold, 0.7f * p)
        stroke.strokeWidth = context.dpf(1.2f)
        canvas.drawCircle(0f, 0f, ro, stroke)
        canvas.drawCircle(0f, 0f, ro * 0.56f, stroke)

        // Octagram, drawn stroke by stroke as the portal opens.
        val trace = ((p - 0.08f) / 0.7f).coerceIn(0f, 1f)
        canvas.save()
        canvas.rotate(t * 12f)
        canvas.scale(ro, ro)
        stroke.strokeWidth = context.dpf(2f) / ro
        stroke.color = withAlpha(gold, p)
        octSeg.rewind()
        octMeasure.getSegment(0f, octLen * trace, octSeg, true)
        canvas.drawPath(octSeg, stroke)
        canvas.restore()

        // Inner squares turning the opposite way.
        canvas.save()
        canvas.rotate(-t * 22f)
        canvas.scale(ro * 0.56f, ro * 0.56f)
        stroke.strokeWidth = context.dpf(1.4f) / (ro * 0.56f)
        stroke.color = withAlpha(orange, 0.9f * p)
        canvas.drawPath(square1, stroke)
        canvas.drawPath(square2, stroke)
        canvas.restore()

        // Sparks: orbit the ring while drifting outward and fading.
        for (i in 0 until sparkCount) {
            val life = (t * 0.45f + sparkPhase[i]) % 1f
            val deg = sparkAngle[i] + t * sparkSpeed[i]
            val a1 = Math.toRadians(deg.toDouble()).toFloat()
            val a0 = Math.toRadians((deg - sparkSpeed[i] * 0.06f).toDouble()).toFloat()
            val rad = ringR + context.dpf(2f) + life * r * 0.22f * (0.35f + sparkOff[i])
            stroke.color = withAlpha(if (i % 3 == 0) gold else orange, (1f - life) * p)
            stroke.strokeWidth = context.dpf(sparkSize[i])
            canvas.drawLine(rad * cos(a0), rad * sin(a0), rad * cos(a1), rad * sin(a1), stroke)
        }
        stroke.strokeCap = Paint.Cap.BUTT

        // The Kaaba appears in the heart of the portal.
        val k = ((p - 0.45f) / 0.55f).coerceIn(0f, 1f)
        if (k > 0f) {
            val s = k * (1f + 0.18f * sin(k * Math.PI.toFloat()))
            drawKaaba(canvas, 0f, 0f, context.dpf(54f) * s)
        }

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

    companion object {
        /** How long the phone must stay aligned before the portal opens. */
        const val PORTAL_DELAY_MS = 2500L
    }
}
