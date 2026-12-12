package org.mhs.deenlypro.ui

import android.animation.Animator
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.content.Context
import android.content.res.ColorStateList
import android.util.AttributeSet
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import org.mhs.deenlypro.R
import kotlin.math.abs

/**
 * Bottom navigation. One shared indicator bar slides (with an overshoot bounce and a stretch) to the
 * selected tab; pressing a tab shows a pill-shaped ripple and the icon shakes.
 */
class BottomNavBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private class Item(val icon: Int, val label: Int)

    private val items = listOf(
        Item(R.drawable.ic_home, R.string.nav_home),
        Item(R.drawable.ic_quran, R.string.nav_quran),
        Item(R.drawable.ic_moon, R.string.nav_doa),
        Item(R.drawable.ic_calendar, R.string.nav_calendar),
        Item(R.drawable.ic_check_circle, R.string.nav_tracker)
    )
    private val views = ArrayList<View>()
    private val row = LinearLayout(context)
    private val indicator = View(context)
    private var slide: Animator? = null

    var selectedIndex: Int = -1
        private set
    var onSelected: ((Int) -> Unit)? = null

    init {
        setBackgroundResource(R.drawable.bg_bottom_bar)
        row.orientation = LinearLayout.HORIZONTAL
        addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        indicator.setBackgroundResource(R.drawable.bg_nav_indicator)
        addView(indicator, LayoutParams(context.dp(24), context.dp(3), Gravity.TOP or Gravity.START))

        val inflater = LayoutInflater.from(context)
        items.forEachIndexed { i, item ->
            val v = inflater.inflate(R.layout.item_nav, row, false)
            v.findViewById<ImageView>(R.id.nav_icon).setImageResource(item.icon)
            v.findViewById<TextView>(R.id.nav_label).setText(item.label)
            v.contentDescription = context.getString(item.label)
            v.setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                if (i == selectedIndex) shake(i) else select(i, true)
            }
            row.addView(v)
            views.add(v)
        }
        select(0, false)
    }

    fun select(index: Int, notify: Boolean) {
        if (index == selectedIndex || index !in views.indices) return
        val first = selectedIndex == -1
        val active = ContextCompat.getColor(context, R.color.accent)
        val idle = ContextCompat.getColor(context, R.color.muted)
        views.forEachIndexed { i, v ->
            val color = if (i == index) active else idle
            v.findViewById<ImageView>(R.id.nav_icon).imageTintList = ColorStateList.valueOf(color)
            v.findViewById<TextView>(R.id.nav_label).setTextColor(color)
            v.isSelected = i == index
        }
        val from = selectedIndex
        selectedIndex = index
        if (first) snapIndicator() else {
            slideIndicator(from, index)
            shake(index)
        }
        if (notify) onSelected?.invoke(index)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (slide == null) snapIndicator()
    }

    private fun targetX(index: Int): Float {
        val v = views[index]
        return row.left + v.left + v.width / 2f - indicator.layoutParams.width / 2f
    }

    private fun targetY(index: Int): Float {
        val v = views[index]
        val spacer = v.findViewById<View>(R.id.nav_indicator)
        return (row.top + v.top + spacer.top).toFloat()
    }

    private fun snapIndicator() {
        if (selectedIndex !in views.indices || views[selectedIndex].width == 0) return
        indicator.translationX = targetX(selectedIndex)
        indicator.translationY = targetY(selectedIndex)
    }

    private fun slideIndicator(from: Int, to: Int) {
        slide?.cancel()
        if (views[to].width == 0) { snapIndicator(); return }
        val distance = abs(to - from)
        val time = (380 + 50 * distance).toLong()
        val move = ObjectAnimator.ofFloat(indicator, View.TRANSLATION_X, indicator.translationX, targetX(to)).apply {
            duration = time
            interpolator = OvershootInterpolator(2.6f)
        }
        // Stretch while travelling, then settle back: gives the bar a rubber feel.
        val stretch = ObjectAnimator.ofFloat(indicator, View.SCALE_X, 1f, 1f + 0.55f * distance.coerceAtMost(3), 1f).apply {
            duration = time
            interpolator = AccelerateDecelerateInterpolator()
        }
        val hop = ObjectAnimator.ofFloat(indicator, View.TRANSLATION_Y, targetY(to), targetY(to) - context.dpf(3f), targetY(to)).apply {
            duration = time
        }
        slide = AnimatorSet().apply {
            playTogether(move, stretch, hop)
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (slide === animation) slide = null
                    snapIndicator()
                    indicator.scaleX = 1f
                }
            })
            start()
        }
    }

    /** Quick left-right shake with a small pop. */
    private fun shake(index: Int) {
        val icon = views[index].findViewById<ImageView>(R.id.nav_icon)
        (icon.getTag(R.id.nav_icon) as? Animator)?.cancel()
        icon.rotation = 0f
        val rotate = ObjectAnimator.ofFloat(icon, View.ROTATION, 0f, -18f, 15f, -11f, 7f, -3f, 0f).apply { duration = 520 }
        val pop = ObjectAnimator.ofPropertyValuesHolder(
            icon,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.22f, 1f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.22f, 1f)
        ).apply { duration = 320 }
        val set = AnimatorSet().apply { playTogether(rotate, pop) }
        icon.setTag(R.id.nav_icon, set)
        set.start()
    }
}
