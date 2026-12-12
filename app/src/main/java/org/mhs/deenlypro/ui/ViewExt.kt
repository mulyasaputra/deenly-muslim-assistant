package org.mhs.deenlypro.ui

import android.content.Context
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

fun Context.dpf(value: Float): Float = value * resources.displayMetrics.density

/** Adds the navigation-bar / gesture-area height to this view's bottom padding. */
fun View.applyBottomInset() {
    val base = paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val bottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
        v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, base + bottom)
        insets
    }
    ViewCompat.requestApplyInsets(this)
}

/** Adds the status-bar height to this view's top padding (edge-to-edge screens). */
fun View.applyTopInset() {
    val base = paddingTop
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val top = insets.getInsets(WindowInsetsCompat.Type.systemBars()).top
        v.setPadding(v.paddingLeft, base + top, v.paddingRight, v.paddingBottom)
        insets
    }
    ViewCompat.requestApplyInsets(this)
    addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) {
            ViewCompat.requestApplyInsets(v)
        }

        override fun onViewDetachedFromWindow(v: View) {}
    })
}
