package org.mhs.deenlypro.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.DayTimes
import org.mhs.deenlypro.data.Hijri
import org.mhs.deenlypro.data.LocationHelper
import org.mhs.deenlypro.data.OfflinePrayerCalculator
import org.mhs.deenlypro.data.Prayer
import org.mhs.deenlypro.data.PrayerRepository
import org.mhs.deenlypro.data.Prefs
import org.mhs.deenlypro.ui.MainActivity
import org.mhs.deenlypro.util.TimeUtil

class PrayerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        fun updateAppWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
            val appCtx = context.applicationContext
            val prefs = Prefs(appCtx)
            val place = LocationHelper.resolveCached(appCtx)
            val dateStr = TimeUtil.dateString(0)

            val dayTimes = PrayerRepository.cachedDay(appCtx, place, dateStr)
                ?: DayTimes(
                    dateStr,
                    PrayerRepository.signature(appCtx, place),
                    OfflinePrayerCalculator.calculate(place, dateStr, prefs.method, prefs.hanafi)
                )

            val views = RemoteViews(context.packageName, R.layout.widget_prayer)
            views.setInt(R.id.widget_root, "setBackgroundColor", WidgetUtil.getBackgroundColor(context, appWidgetId))

            val locationName = (prefs.lastAutoPlace()?.takeIf { prefs.autoLocation } ?: prefs.savedPlace())?.name
                ?: context.getString(R.string.location_current)
            views.setTextViewText(R.id.widget_location, locationName)

            val hijri = Hijri.fromMillis(System.currentTimeMillis())
            views.setTextViewText(R.id.widget_date, Hijri.format(context, hijri))

            val fajr = dayTimes.hm[Prayer.FAJR] ?: "--:--"
            val dhuhr = dayTimes.hm[Prayer.DHUHR] ?: "--:--"
            val asr = dayTimes.hm[Prayer.ASR] ?: "--:--"
            val maghrib = dayTimes.hm[Prayer.MAGHRIB] ?: "--:--"
            val isha = dayTimes.hm[Prayer.ISHA] ?: "--:--"

            views.setTextViewText(R.id.widget_time_fajr, TimeUtil.display(context, fajr))
            views.setTextViewText(R.id.widget_time_dhuhr, TimeUtil.display(context, dhuhr))
            views.setTextViewText(R.id.widget_time_asr, TimeUtil.display(context, asr))
            views.setTextViewText(R.id.widget_time_maghrib, TimeUtil.display(context, maghrib))
            views.setTextViewText(R.id.widget_time_isha, TimeUtil.display(context, isha))

            val now = System.currentTimeMillis()
            var nextPrayer: Prayer = Prayer.FAJR
            var nextMillis = 0L

            for (p in Prayer.main) {
                val m = dayTimes.millis(p)
                if (m > now) {
                    nextPrayer = p
                    nextMillis = m
                    break
                }
            }

            if (nextMillis == 0L) {
                nextPrayer = Prayer.FAJR
                val tomStr = TimeUtil.dateString(1)
                val tomTimes = PrayerRepository.cachedDay(appCtx, place, tomStr)
                    ?: DayTimes(
                        tomStr,
                        PrayerRepository.signature(appCtx, place),
                        OfflinePrayerCalculator.calculate(place, tomStr, prefs.method, prefs.hanafi)
                    )
                nextMillis = tomTimes.millis(Prayer.FAJR)
            }

            val diffMin = ((nextMillis - now) / 60_000L).coerceAtLeast(0)
            val hours = diffMin / 60
            val mins = diffMin % 60
            val countdownText = if (hours > 0) "${hours}j ${mins}m" else "${mins}m"

            views.setTextViewText(R.id.widget_next_label, "${context.getString(nextPrayer.label)} ($countdownText)")
            views.setTextViewText(R.id.widget_next_time, TimeUtil.display(context, dayTimes.hm[nextPrayer] ?: "--:--"))

            val intent = Intent(context, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
