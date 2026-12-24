package org.mhs.deenlypro.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.Prefs

class WidgetConfigActivity : AppCompatActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private lateinit var prefs: Prefs
    private var selectedTheme = 0
    private var selectedOpacity = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)

        val intent = intent
        val extras = intent.extras
        if (extras != null) {
            appWidgetId = extras.getInt(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID
            )
        }

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        prefs = Prefs(this)
        selectedTheme = prefs.getWidgetBgTheme(appWidgetId)
        selectedOpacity = prefs.getWidgetBgOpacity(appWidgetId)

        showThemeDialog()
    }

    private fun showThemeDialog() {
        val themeLabels = arrayOf(
            getString(R.string.set_widget_theme_auto),
            getString(R.string.set_widget_theme_green),
            getString(R.string.set_widget_theme_dark),
            getString(R.string.set_widget_theme_light),
            getString(R.string.set_widget_theme_gold)
        )

        AlertDialog.Builder(this)
            .setTitle(R.string.set_widget_bg_theme)
            .setSingleChoiceItems(themeLabels, selectedTheme) { d, which ->
                selectedTheme = which
                d.dismiss()
                showOpacityDialog()
            }
            .setOnCancelListener { finish() }
            .setNegativeButton(R.string.set_cancel) { _, _ -> finish() }
            .show()
    }

    private fun showOpacityDialog() {
        val opacityLabels = arrayOf(
            getString(R.string.set_widget_opacity_100),
            getString(R.string.set_widget_opacity_90),
            getString(R.string.set_widget_opacity_75),
            getString(R.string.set_widget_opacity_50),
            getString(R.string.set_widget_opacity_25)
        )

        AlertDialog.Builder(this)
            .setTitle(R.string.set_widget_bg_opacity)
            .setSingleChoiceItems(opacityLabels, selectedOpacity) { d, which ->
                selectedOpacity = which
                d.dismiss()
                saveAndFinish()
            }
            .setOnCancelListener { finish() }
            .setNegativeButton(R.string.set_cancel) { _, _ -> finish() }
            .show()
    }

    private fun saveAndFinish() {
        prefs.setWidgetBgTheme(appWidgetId, selectedTheme)
        prefs.setWidgetBgOpacity(appWidgetId, selectedOpacity)

        val appWidgetManager = AppWidgetManager.getInstance(this)
        PrayerWidgetProvider.updateAppWidget(this, appWidgetManager, appWidgetId)
        DailyQuoteWidgetProvider.updateAppWidget(this, appWidgetManager, appWidgetId)

        val resultValue = Intent().apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        }
        setResult(Activity.RESULT_OK, resultValue)
        finish()
    }
}
