package org.mhs.deenlypro.reminder

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

/** What the full-screen prayer reminder needs from the system to work while the app is closed. */
object AlarmPermissions {
    fun hasNotification(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Without it the alarm is inexact and Android will not let the app start the reminder from the background. */
    fun hasExactAlarm(ctx: Context): Boolean = ReminderScheduler.canScheduleExact(ctx)

    /** Draw the reminder over other apps and the home screen. */
    fun hasOverlay(ctx: Context): Boolean = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx)

    /** Open the reminder on a locked or sleeping screen (Android 14 and later ask for this separately). */
    fun hasFullScreenIntent(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 34 ||
            (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).canUseFullScreenIntent()

    /** Recommended, not required: keeps the system from freezing the app in the background. */
    fun ignoresBatteryOptimizations(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 23 ||
            (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)

    /** How many of the required permissions are still missing. */
    fun missingRequired(ctx: Context): Int =
        listOf(hasNotification(ctx), hasExactAlarm(ctx), hasOverlay(ctx), hasFullScreenIntent(ctx)).count { !it }
}
