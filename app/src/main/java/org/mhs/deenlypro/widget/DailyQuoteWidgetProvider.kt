package org.mhs.deenlypro.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import org.mhs.deenlypro.R
import org.mhs.deenlypro.ui.MainActivity
import java.util.Calendar

class DailyQuoteWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId, false)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_QUOTE) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val ids = appWidgetManager.getAppWidgetIds(ComponentName(context, DailyQuoteWidgetProvider::class.java))
            for (id in ids) {
                updateAppWidget(context, appWidgetManager, id, true)
            }
        }
    }

    companion object {
        const val ACTION_REFRESH_QUOTE = "org.mhs.deenlypro.ACTION_REFRESH_QUOTE"
        private var manualIndexOffset = 0

        data class Quote(
            val arabic: String,
            val translit: String,
            val translation: String,
            val source: String
        )

        private val QUOTES = listOf(
            Quote(
                "أَلَا بِذِكْرِ اللَّهِ تَطْمَئِنُّ الْقُلُوبُ",
                "Alaa bi dzikrillahi tathma-innul quluub",
                "Ingatlah, hanya dengan mengingati Allah-lah hati menjadi tenteram.",
                "QS. Ar-Ra'd : 28"
            ),
            Quote(
                "فَاذْكُرُونِي أَذْكُرْكُمْ وَاشْكُرُوا لِي وَلَا تَكْفُرُونِ",
                "Fadzkuruunii adzkurkum wasykuruu lii wa laa takfuruun",
                "Maka ingatlah kepada-Ku, niscaya Aku ingat kepadamu.",
                "QS. Al-Baqarah : 152"
            ),
            Quote(
                "وَقَالَ رَبُّكُمُ ادْعُونِي أَسْتَجِبْ لَكُمْ",
                "Wa qaala rabbukumud'uunii astajib lakum",
                "Dan Tuhanmu berfirman: 'Berdoalah kepada-Ku, niscaya akan Kuperkenankan bagimu'.",
                "QS. Ghafir : 60"
            ),
            Quote(
                "إِنَّ مَعَ الْعُسْرِ يُسْرًا",
                "Inna ma'al 'usri yusraa",
                "Sesungguhnya sesudah kesulitan itu ada kemudahan.",
                "QS. Al-Insyirah : 6"
            ),
            Quote(
                "يَا أَيُّهَا الَّذِينَ آمَنُوا اسْتَعِينُوا بِالصَّبْرِ وَالصَّلَاةِ",
                "Yaa ayyuhalladziina aamanusta'iinuu bish-shabri wash-shalaah",
                "Wahai orang-orang yang beriman! Mohonlah pertolongan (kepada Allah) dengan sabar dan shalat.",
                "QS. Al-Baqarah : 153"
            ),
            Quote(
                "حَسْبُنَا اللَّهُ وَنِعْمَ الْوَكِيلُ",
                "Hasbunallahu wa ni'mal wakiil",
                "Cukuplah Allah menjadi Penolong kami dan Allah adalah Sebaik-baik Pelindung.",
                "QS. Ali 'Imran : 173"
            ),
            Quote(
                "لَا يُكَلِّفُ اللَّهُ نَفْسًا إِلَّا وُسْعَهَا",
                "Laa yukallifullahu nafsan illaa wus'ahaa",
                "Allah tidak membebani seseorang melainkan sesuai dengan kesanggupannya.",
                "QS. Al-Baqarah : 286"
            )
        )

        fun updateAppWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, nextManual: Boolean = false) {
            if (nextManual) {
                manualIndexOffset++
            }
            val dayOfYear = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
            val index = Math.abs((dayOfYear + manualIndexOffset) % QUOTES.size)
            val quote = QUOTES[index]

            val views = RemoteViews(context.packageName, R.layout.widget_daily_quote)
            views.setInt(R.id.widget_quote_root, "setBackgroundColor", WidgetUtil.getBackgroundColor(context, appWidgetId))
            views.setTextViewText(R.id.widget_quote_arabic, quote.arabic)
            views.setTextViewText(R.id.widget_quote_translit, quote.translit)
            views.setTextViewText(R.id.widget_quote_translation, quote.translation)
            views.setTextViewText(R.id.widget_quote_source, quote.source)

            val intentMain = Intent(context, MainActivity::class.java)
            val pendingMain = PendingIntent.getActivity(
                context, 0, intentMain,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_quote_root, pendingMain)

            val intentRefresh = Intent(context, DailyQuoteWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_QUOTE
            }
            val pendingRefresh = PendingIntent.getBroadcast(
                context, 1, intentRefresh,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_refresh_quote, pendingRefresh)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
