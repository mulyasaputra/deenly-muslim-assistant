package org.mhs.deenlypro.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.mhs.deenlypro.util.Bg

/** Re-creates the alarms after reboot, app update, time or time-zone change. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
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
