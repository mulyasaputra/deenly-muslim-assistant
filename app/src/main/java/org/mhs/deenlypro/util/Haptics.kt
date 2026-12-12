package org.mhs.deenlypro.util

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object Haptics {
    @Suppress("DEPRECATION")
    private fun vibrator(ctx: Context): Vibrator? {
        val v: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
            (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        return if (v != null && v.hasVibrator()) v else null
    }

    /** Short crisp tick for button presses. Uses the vibration motor directly, so it does not depend on the system touch-feedback setting. */
    @Suppress("DEPRECATION")
    fun tap(ctx: Context) {
        val v = vibrator(ctx) ?: return
        when {
            Build.VERSION.SDK_INT >= 29 -> v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
            Build.VERSION.SDK_INT >= 26 -> v.vibrate(VibrationEffect.createOneShot(18, 140))
            else -> v.vibrate(18)
        }
    }

    /** Rising buzz for the portal opening. */
    @Suppress("DEPRECATION")
    fun portal(ctx: Context) {
        val v = vibrator(ctx) ?: return
        val timings = longArrayOf(0, 30, 30, 40, 30, 60, 30, 140)
        if (Build.VERSION.SDK_INT >= 26) {
            val amps = intArrayOf(0, 60, 0, 110, 0, 170, 0, 255)
            v.vibrate(VibrationEffect.createWaveform(timings, amps, -1))
        } else {
            v.vibrate(timings, -1)
        }
    }

    /** Two quick pulses: "you are facing the qibla". */
    @Suppress("DEPRECATION")
    fun success(ctx: Context) {
        val v = vibrator(ctx) ?: return
        val pattern = longArrayOf(0, 40, 60, 70)
        if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(pattern, -1))
        else v.vibrate(pattern, -1)
    }

    /** A clearly distinguishable "done" vibration (two short pulses and a long one). */
    @Suppress("DEPRECATION")
    fun milestone(ctx: Context) {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
            (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator == null || !vibrator.hasVibrator()) return
        val pattern = longArrayOf(0, 120, 90, 120, 90, 320)
        if (Build.VERSION.SDK_INT >= 26) {
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
        } else {
            vibrator.vibrate(pattern, -1)
        }
    }
}
