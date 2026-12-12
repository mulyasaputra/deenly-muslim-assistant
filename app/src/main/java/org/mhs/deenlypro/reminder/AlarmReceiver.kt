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
        if (prayer != null && fresh && Prefs(app).notificationsEnabled) {
            Notifications.showPrayer(app, prayer, at, pre)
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
