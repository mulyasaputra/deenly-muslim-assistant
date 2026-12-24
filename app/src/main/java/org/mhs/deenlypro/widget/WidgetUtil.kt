package org.mhs.deenlypro.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import androidx.core.content.ContextCompat
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.Prefs

object WidgetUtil {

    /** Returns ARGB color int based on theme setting and opacity setting in Prefs (per appWidgetId if set). */
    fun getBackgroundColor(context: Context, appWidgetId: Int = 0): Int {
        val prefs = Prefs(context)
        val theme = if (appWidgetId != 0) prefs.getWidgetBgTheme(appWidgetId) else prefs.widgetBgTheme
        val opacity = if (appWidgetId != 0) prefs.getWidgetBgOpacity(appWidgetId) else prefs.widgetBgOpacity

        val baseColor = when (theme) {
            1 -> Color.parseColor("#0F4C45") // Hijau Tua
            2 -> Color.parseColor("#121212") // Gelap / Hitam
            3 -> Color.parseColor("#FFFFFF") // Terang / Putih
            4 -> Color.parseColor("#2B2317") // Emas / Dark Gold
            else -> ContextCompat.getColor(context, R.color.surface)
        }

        val opacityPercent = when (opacity) {
            1 -> 90
            2 -> 75
            3 -> 50
            4 -> 25
            else -> 100
        }

        val alpha255 = (255 * opacityPercent / 100).coerceIn(0, 255)
        return Color.argb(
            alpha255,
            Color.red(baseColor),
            Color.green(baseColor),
            Color.blue(baseColor)
        )
    }

    /** Broadcasts intent to trigger update for both widgets. */
    fun notifyWidgetsUpdate(context: Context) {
        val appCtx = context.applicationContext

        val prayerIntent = Intent(appCtx, PrayerWidgetProvider::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
            val mgr = AppWidgetManager.getInstance(appCtx)
            val ids = mgr.getAppWidgetIds(ComponentName(appCtx, PrayerWidgetProvider::class.java))
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        }
        appCtx.sendBroadcast(prayerIntent)

        val quoteIntent = Intent(appCtx, DailyQuoteWidgetProvider::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
            val mgr = AppWidgetManager.getInstance(appCtx)
            val ids = mgr.getAppWidgetIds(ComponentName(appCtx, DailyQuoteWidgetProvider::class.java))
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        }
        appCtx.sendBroadcast(quoteIntent)
    }
}
