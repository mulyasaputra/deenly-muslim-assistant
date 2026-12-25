package org.mhs.deenlypro.reminder

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.Prayer
import org.mhs.deenlypro.data.Prefs
import org.mhs.deenlypro.ui.MainActivity
import org.mhs.deenlypro.ui.PrayerAlarmActivity

/**
 * Alarm-clock style reminder for the start of an obligatory prayer.
 *
 *  - Screen off or locked: a full-screen-intent notification opens [PrayerAlarmActivity] over the lock screen.
 *  - Phone in use: with the "display over other apps" permission the same screen is drawn as an overlay window,
 *    on top of any app and the home screen; without it the notification appears as a heads-up banner.
 *
 * Overlay, vibration (once) and audio are switched independently in Settings. With the overlay on, the screen stays
 * until the user closes it (or the next prayer replaces it). With it off, the service ends after vibrating / playing
 * and leaves an ordinary notification behind.
 */
class PrayerAlarmService : Service() {

    data class Info(val prayer: Prayer, val atMillis: Long, val test: Boolean)

    companion object {
        const val ACTION_START = "org.mhs.deenlypro.ALARM_START"
        const val ACTION_DISMISS = "org.mhs.deenlypro.ALARM_DISMISS"
        const val ACTION_SNOOZE = "org.mhs.deenlypro.ALARM_SNOOZE"
        /** Sent to the app (package-restricted) when the reminder ends so the activity can close itself. */
        const val ACTION_CLOSED = "org.mhs.deenlypro.ALARM_CLOSED"
        private const val EXTRA_PRAYER = "prayer"
        private const val EXTRA_AT = "at"
        private const val EXTRA_TEST = "test"
        private const val NOTIF_ID = 2001
        /** The phone's alarm tone loops, so it is cut off after this long. */
        private const val TONE_MS = 60_000L

        /** The reminder currently showing, read by the activity. */
        @Volatile
        var active: Info? = null
            private set

        /** @return false when the system refused to start the service (the caller then falls back to a plain notification). */
        fun start(ctx: Context, prayer: Prayer, atMillis: Long, test: Boolean = false): Boolean {
            val i = Intent(ctx, PrayerAlarmService::class.java).setAction(ACTION_START)
                .putExtra(EXTRA_PRAYER, prayer.key)
                .putExtra(EXTRA_AT, atMillis)
                .putExtra(EXTRA_TEST, test)
            return try {
                ContextCompat.startForegroundService(ctx, i)
                true
            } catch (_: Exception) {
                false
            }
        }

        fun dismiss(ctx: Context) = send(ctx, ACTION_DISMISS)

        fun snooze(ctx: Context) = send(ctx, ACTION_SNOOZE)

        private fun send(ctx: Context, action: String) {
            try {
                ctx.startService(Intent(ctx, PrayerAlarmService::class.java).setAction(action))
            } catch (_: Exception) {
                // service not running any more: nothing to stop
            }
        }
    }

    private var overlay: View? = null
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var running = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> begin(intent)
            ACTION_SNOOZE -> {
                active?.let { ReminderScheduler.snooze(applicationContext, it.prayer, PrayerAlarmView.SNOOZE_MINUTES) }
                finish()
            }
            ACTION_DISMISS -> finish()
            else -> if (!running) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun begin(intent: Intent) {
        val key = intent.getStringExtra(EXTRA_PRAYER)
        val prayer = Prayer.values().firstOrNull { it.key == key }
        if (prayer == null) {
            stopSelf()
            return
        }
        val info = Info(prayer, intent.getLongExtra(EXTRA_AT, System.currentTimeMillis()), intent.getBooleanExtra(EXTRA_TEST, false))
        // A new alarm replaces whatever was still showing.
        if (running) cleanup()
        active = info

        val prefs = Prefs(applicationContext)
        val overlayOn = prefs.fullScreenAlarm
        val notification = buildNotification(info, overlayOn, ongoing = true)
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIF_ID, notification)
            }
        } catch (_: Exception) {
            // Not allowed to run as a foreground service right now: use the ordinary notification instead.
            active = null
            Prefs(applicationContext).alarmDegraded = true
            if (!info.test) Notifications.showPrayer(applicationContext, info.prayer, info.atMillis, 0)
            stopSelf()
            return
        }
        running = true

        if (prefs.alarmVibrate) vibrateOnce()
        if (prefs.alarmAudio) startAudio(prefs)

        if (!overlayOn) {
            // Nothing to keep on screen: leave as soon as there is no sound playing.
            if (player == null) leaveNotification(info)
            return
        }

        // Phone in use and permitted to draw over other apps: show the screen right on top of whatever is open.
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val inUse = pm.isInteractive && !km.isKeyguardLocked
        if (inUse && canDrawOverlays(this)) {
            showOverlay(info)
        } else if (inUse && !info.test) {
            // Can only show a banner without the permission: the app explains how to enable it on next open.
            prefs.alarmDegraded = true
        }
        if (overlay == null && info.test) {
            // "Try it" from Settings: the app is on screen, so it may open the reminder screen itself.
            try {
                startActivity(
                    Intent(this, PrayerAlarmActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                )
            } catch (_: Exception) {
            }
        }
    }

    private fun canDrawOverlays(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx)

    private fun buildNotification(info: Info, overlayOn: Boolean, ongoing: Boolean): Notification {
        Notifications.ensureAlarmChannel(this)
        val name = getString(info.prayer.label)
        val clock = org.mhs.deenlypro.util.TimeUtil.display(this, org.mhs.deenlypro.util.TimeUtil.clock(info.atMillis))
        val target = if (overlayOn) {
            Intent(this, PrayerAlarmActivity::class.java)
        } else {
            Intent(this, MainActivity::class.java)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val screen = PendingIntent.getActivity(
            this, if (overlayOn) 10 else 13, target,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        fun action(code: Int, a: String) = PendingIntent.getService(
            this, code, Intent(this, PrayerAlarmService::class.java).setAction(a),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = NotificationCompat.Builder(this, Notifications.ALARM_CHANNEL)
            .setSmallIcon(R.drawable.ic_moon)
            .setContentTitle(getString(R.string.notif_title_now, name))
            .setContentText(getString(R.string.notif_text_now, name, clock))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
            .setOnlyAlertOnce(true)
            .setContentIntent(screen)
        if (overlayOn) builder.setFullScreenIntent(screen, true)
        if (ongoing) {
            builder.addAction(0, getString(R.string.alarm_action_close), action(11, ACTION_DISMISS))
                .addAction(0, getString(R.string.alarm_action_snooze, PrayerAlarmView.SNOOZE_MINUTES), action(12, ACTION_SNOOZE))
        }
        return builder.build()
    }

    /** Ends the service but keeps the prayer notification (used when the overlay is switched off). */
    private fun leaveNotification(info: Info) {
        stopAudio()
        stopForeground(STOP_FOREGROUND_DETACH)
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .notify(NOTIF_ID, buildNotification(info, overlayOn = false, ongoing = false))
        active = null
        running = false
        stopSelf()
    }

    private fun startAudio(prefs: Prefs) {
        val fajr = active?.prayer == Prayer.FAJR
        val mode = prefs.alarmSoundMode(fajr)
        val custom = prefs.alarmSoundUri(fajr)
        val adzan = if (fajr) R.raw.azan_subuh else R.raw.azan
        if (mode == 1 && play(loop = false) {
                resources.openRawResourceFd(adzan).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            }
        ) return
        if (mode == 2 && custom != null &&
            play(loop = false) { setDataSource(applicationContext, Uri.parse(custom)) }
        ) return
        // Default, and the fallback when the chosen file can no longer be read.
        val tone = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        if (play(loop = true) { setDataSource(applicationContext, tone) }) {
            handler.postDelayed({ onAudioFinished() }, TONE_MS)
        }
    }

    private fun play(loop: Boolean, source: MediaPlayer.() -> Unit): Boolean {
        val mp = MediaPlayer()
        return try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            mp.source()
            mp.isLooping = loop
            mp.setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
            mp.setOnCompletionListener { onAudioFinished() }
            mp.prepare()
            mp.start()
            player = mp
            true
        } catch (_: Exception) {
            mp.release()
            false
        }
    }

    private fun onAudioFinished() {
        stopAudio()
        val info = active ?: return
        if (!Prefs(applicationContext).fullScreenAlarm) leaveNotification(info)
    }

    private fun stopAudio() {
        handler.removeCallbacksAndMessages(null)
        try {
            player?.stop()
        } catch (_: Exception) {
        }
        player?.release()
        player = null
    }

    private fun showOverlay(info: Info) {
        try {
            val themed = ContextThemeWrapper(applicationContext, R.style.Theme_Deenly)
            val view = LayoutInflater.from(themed).inflate(R.layout.view_prayer_alarm, null)
            PrayerAlarmView.bind(view, themed, info, onDismiss = { finish() }, onSnooze = {
                ReminderScheduler.snooze(applicationContext, info.prayer, PrayerAlarmView.SNOOZE_MINUTES)
                finish()
            })
            val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                type,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            )
            if (Build.VERSION.SDK_INT >= 30) {
                lp.fitInsetsTypes = 0
            }
            if (Build.VERSION.SDK_INT >= 28) {
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            (getSystemService(Context.WINDOW_SERVICE) as WindowManager).addView(view, lp)
            overlay = view
        } catch (_: Exception) {
            // Could not draw over other apps: the notification's heads-up banner still shows.
            overlay = null
        }
    }

    private fun vibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    /** A single short buzz; the alarm usage keeps it from being dropped while the app is in the background. */
    private fun vibrateOnce() {
        val v = vibrator() ?: return
        if (!v.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= 26) {
            val effect = VibrationEffect.createOneShot(500, VibrationEffect.DEFAULT_AMPLITUDE)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            @Suppress("DEPRECATION")
            v.vibrate(effect, attrs)
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(500)
        }
    }

    private fun cleanup() {
        stopAudio()
        vibrator()?.cancel()
        overlay?.let {
            try {
                (getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(it)
            } catch (_: Exception) {
            }
        }
        overlay = null
        active = null
        running = false
        sendBroadcast(Intent(ACTION_CLOSED).setPackage(packageName))
    }

    private fun finish() {
        cleanup()
        stopForeground(STOP_FOREGROUND_REMOVE)
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTIF_ID)
        stopSelf()
    }

    override fun onDestroy() {
        if (running) cleanup()
        super.onDestroy()
    }
}
