package org.mhs.deenlypro.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.Prayer
import org.mhs.deenlypro.ui.MainActivity
import org.mhs.deenlypro.util.TimeUtil

object Notifications {
    const val CHANNEL = "prayer_times"
    const val ALARM_CHANNEL = "prayer_alarm"

    /** Channel of the full-screen reminder: loud banner, no sound of its own (the service plays the alarm). */
    fun ensureAlarmChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(ALARM_CHANNEL) != null) return
        val ch = NotificationChannel(
            ALARM_CHANNEL,
            ctx.getString(R.string.channel_alarm_name),
            NotificationManager.IMPORTANCE_HIGH
        )
        ch.description = ctx.getString(R.string.channel_alarm_desc)
        ch.setSound(null, null)
        ch.enableVibration(false)
        ch.lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        nm.createNotificationChannel(ch)
    }

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL) != null) return
        val ch = NotificationChannel(
            CHANNEL,
            ctx.getString(R.string.channel_prayer_name),
            NotificationManager.IMPORTANCE_HIGH
        )
        ch.description = ctx.getString(R.string.channel_prayer_desc)
        nm.createNotificationChannel(ch)
    }

    /** @param preMinutes 0 = the prayer time itself, otherwise "N minutes before". */
    fun showPrayer(ctx: Context, prayer: Prayer, atMillis: Long, preMinutes: Int) {
        ensureChannel(ctx)
        val name = ctx.getString(prayer.label)
        val clock = TimeUtil.display(ctx, TimeUtil.clock(atMillis))
        val title: String
        val text: String
        if (preMinutes > 0) {
            title = ctx.getString(R.string.notif_title_pre, name, preMinutes)
            text = ctx.getString(R.string.notif_text_pre, name, clock)
        } else {
            title = ctx.getString(R.string.notif_title_now, name)
            text = ctx.getString(R.string.notif_text_now, name, clock)
        }
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_moon)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        try {
            val id = 1000 + prayer.ordinal * 2 + if (preMinutes > 0) 1 else 0
            NotificationManagerCompat.from(ctx).notify(id, n)
        } catch (_: SecurityException) {
            // notification permission not granted
        }
    }
}
