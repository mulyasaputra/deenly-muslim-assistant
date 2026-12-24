package org.mhs.deenlypro

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import org.mhs.deenlypro.data.Prefs
import org.mhs.deenlypro.reminder.Notifications

class DeenlyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        applyTheme(Prefs(this).theme)
        Notifications.ensureChannel(this)
        Notifications.ensureAlarmChannel(this)
    }

    companion object {
        /** @param theme 0 = follow system, 1 = light, 2 = dark */
        fun applyTheme(theme: Int) {
            AppCompatDelegate.setDefaultNightMode(
                when (theme) {
                    1 -> AppCompatDelegate.MODE_NIGHT_NO
                    2 -> AppCompatDelegate.MODE_NIGHT_YES
                    else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                }
            )
        }
    }
}
