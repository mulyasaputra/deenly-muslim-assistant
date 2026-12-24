package org.mhs.deenlypro.reminder

import android.content.Context
import android.view.View
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.LocationHelper
import org.mhs.deenlypro.util.TimeUtil

/** Fills the full-screen reminder layout; shared by the lock-screen activity and the over-other-apps window. */
object PrayerAlarmView {
    const val SNOOZE_MINUTES = 5

    fun bind(root: View, ctx: Context, info: PrayerAlarmService.Info, onDismiss: () -> Unit, onSnooze: () -> Unit) {
        val content = root.findViewById<View>(R.id.alarm_content)
        if (content != null) {
            val baseTop = content.paddingTop
            val baseBottom = content.paddingBottom
            ViewCompat.setOnApplyWindowInsetsListener(content) { v, insets ->
                val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                v.setPadding(v.paddingLeft, baseTop + sysBars.top, v.paddingRight, baseBottom + sysBars.bottom)
                insets
            }
            ViewCompat.requestApplyInsets(content)
        }

        val clock = TimeUtil.display(ctx, TimeUtil.clock(info.atMillis))
        root.findViewById<TextView>(R.id.alarm_clock).text = TimeUtil.display(ctx, TimeUtil.clock(System.currentTimeMillis()))
        root.findViewById<TextView>(R.id.alarm_caption).text =
            ctx.getString(if (info.test) R.string.alarm_test_caption else R.string.alarm_caption)
        root.findViewById<TextView>(R.id.alarm_prayer).text = ctx.getString(info.prayer.label)
        root.findViewById<TextView>(R.id.alarm_time).text = clock
        root.findViewById<TextView>(R.id.alarm_place).text = ctx.getString(
            R.string.alarm_place, LocationHelper.resolveCached(ctx).name, TimeUtil.longDate(info.atMillis)
        )
        root.findViewById<TextView>(R.id.alarm_snooze).text = ctx.getString(R.string.alarm_snooze, SNOOZE_MINUTES)
        root.findViewById<View>(R.id.alarm_dismiss).setOnClickListener { onDismiss() }
        root.findViewById<View>(R.id.alarm_snooze).setOnClickListener { onSnooze() }
    }
}
