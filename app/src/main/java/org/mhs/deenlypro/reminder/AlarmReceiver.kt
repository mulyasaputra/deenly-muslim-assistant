package org.mhs.deenlypro.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.mhs.deenlypro.data.Prayer
import org.mhs.deenlypro.data.Prefs
import org.mhs.deenlypro.util.Bg

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val key = intent.getStringExtra(ReminderScheduler.EXTRA_PRAYER)
        val prayer = Prayer.values().firstOrNull { it.key == key }
        val at = intent.getLongExtra(ReminderScheduler.EXTRA_AT, 0L)
        val pre = intent.getIntExtra(ReminderScheduler.EXTRA_PRE, 0)
        val now = System.currentTimeMillis()
        // Ignore alarms delivered very late (e.g. after the device was off).
        val fresh = pre > 0 || Math.abs(now - at) < 10 * 60_000L
        val prefs = Prefs(app)
        if (prayer != null && fresh && prefs.notificationsEnabled) {
            // The start of an obligatory prayer runs the alarm (overlay, vibration and/or audio, each switchable in
            // Settings); "N minutes before" and sunrise stay plain notifications.
            val wantsAlarm = pre == 0 && prayer != Prayer.SUNRISE &&
                (prefs.fullScreenAlarm || prefs.alarmVibrate || prefs.alarmAudio)
            val started = wantsAlarm && PrayerAlarmService.start(app, prayer, at)
            // Permissions missing: the app explains on next open.
            if (wantsAlarm && !started && prefs.fullScreenAlarm) prefs.alarmDegraded = true
            if (!started) Notifications.showPrayer(app, prayer, at, pre)
        }
        val pending = goAsync()
        Bg.io {
            try {
                ReminderScheduler.scheduleAll(app)
            } finally {
                pending.finish()
            }
        }
    }
}
