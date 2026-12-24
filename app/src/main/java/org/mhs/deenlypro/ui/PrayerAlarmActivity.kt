package org.mhs.deenlypro.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import org.mhs.deenlypro.R
import org.mhs.deenlypro.reminder.PrayerAlarmService
import org.mhs.deenlypro.reminder.PrayerAlarmView
import org.mhs.deenlypro.reminder.ReminderScheduler

/** Full-screen prayer reminder over the lock screen (opened by the alarm notification's full-screen intent). */
class PrayerAlarmActivity : AppCompatActivity() {

    private val closed = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // Nothing is ringing (already dismissed, or the process was restarted): leave straight away.
        if (PrayerAlarmService.active == null) {
            finish()
            return
        }
        setContentView(R.layout.view_prayer_alarm)
        bindScreen()

        ContextCompat.registerReceiver(
            this, closed, IntentFilter(PrayerAlarmService.ACTION_CLOSED), ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                PrayerAlarmService.dismiss(this@PrayerAlarmActivity)
                finish()
            }
        })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (PrayerAlarmService.active == null) finish() else bindScreen()
    }

    private fun bindScreen() {
        val info = PrayerAlarmService.active ?: return
        PrayerAlarmView.bind(
            findViewById(android.R.id.content), this, info,
            onDismiss = {
                PrayerAlarmService.dismiss(this)
                finish()
            },
            onSnooze = {
                PrayerAlarmService.snooze(this)
                finish()
            }
        )
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(closed)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }
}
