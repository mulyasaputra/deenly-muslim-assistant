package org.mhs.deenlypro.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.mhs.deenlypro.data.DayTimes
import org.mhs.deenlypro.data.LocationHelper
import org.mhs.deenlypro.data.Prayer
import org.mhs.deenlypro.data.PrayerRepository
import org.mhs.deenlypro.data.Prefs
import org.mhs.deenlypro.util.TimeUtil

object ReminderScheduler {
    const val ACTION = "org.mhs.deenlypro.PRAYER_ALARM"
    const val EXTRA_PRAYER = "prayer"
    const val EXTRA_AT = "at"
    const val EXTRA_PRE = "pre"

    fun canScheduleExact(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return am.canScheduleExactAlarms()
    }

    private fun requestCode(p: Prayer, pre: Boolean) = (if (pre) 200 else 100) + p.ordinal

    private fun pendingIntent(ctx: Context, p: Prayer, pre: Boolean, at: Long, preMin: Int, create: Boolean): PendingIntent? {
        val intent = Intent(ctx, AlarmReceiver::class.java).setAction(ACTION)
            .putExtra(EXTRA_PRAYER, p.key)
            .putExtra(EXTRA_AT, at)
            .putExtra(EXTRA_PRE, if (pre) preMin else 0)
        var flags = PendingIntent.FLAG_IMMUTABLE
        flags = flags or if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE
        return PendingIntent.getBroadcast(ctx, requestCode(p, pre), intent, flags)
    }

    /**
     * Blocking (may fetch prayer times). Cancels old alarms and sets the next occurrence of every
     * enabled prayer (plus the optional "N minutes before" alarm).
     */
    fun scheduleAll(ctx: Context) {
        val app = ctx.applicationContext
        val prefs = Prefs(app)
        val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        cancelAll(app, am)
        if (!prefs.notificationsEnabled) return

        val place = LocationHelper.resolve(app)
        val now = System.currentTimeMillis()
        val days = ArrayList<DayTimes>()
        for (offset in 0..2) {
            try {
                days.add(PrayerRepository.getDay(app, place, TimeUtil.dateString(offset)))
            } catch (_: Exception) {
                // offline: schedule what we have
            }
        }
        val exact = canScheduleExact(app)
        val preMin = prefs.preMinutes
        for (p in Prayer.values()) {
            if (!prefs.reminderEnabled(p)) continue
            val at = days.map { it.millis(p) }.firstOrNull { it > now + 1_000 } ?: continue
            set(am, at, pendingIntent(app, p, false, at, 0, true)!!, exact)
            if (preMin > 0 && p != Prayer.SUNRISE) {
                val preAt = at - preMin * 60_000L
                if (preAt > now + 1_000) set(am, preAt, pendingIntent(app, p, true, at, preMin, true)!!, exact)
            }
        }
    }

    /** One-off "remind me again" alarm. Kept apart from [scheduleAll] so re-scheduling does not cancel it. */
    fun snooze(ctx: Context, p: Prayer, minutes: Int) {
        val app = ctx.applicationContext
        val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val at = System.currentTimeMillis() + minutes * 60_000L
        val intent = Intent(app, AlarmReceiver::class.java).setAction(ACTION)
            .putExtra(EXTRA_PRAYER, p.key)
            .putExtra(EXTRA_AT, at)
            .putExtra(EXTRA_PRE, 0)
        val pi = PendingIntent.getBroadcast(
            app, 300 + p.ordinal, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        set(am, at, pi, canScheduleExact(app))
    }

    private fun set(am: AlarmManager, at: Long, pi: PendingIntent, exact: Boolean) {
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun cancelAll(ctx: Context, am: AlarmManager) {
        for (p in Prayer.values()) {
            for (pre in listOf(false, true)) {
                pendingIntent(ctx, p, pre, 0L, 0, false)?.let {
                    am.cancel(it)
                    it.cancel()
                }
            }
        }
    }
}
