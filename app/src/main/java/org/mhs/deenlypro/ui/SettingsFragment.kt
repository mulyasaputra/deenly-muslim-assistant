package org.mhs.deenlypro.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import org.mhs.deenlypro.DeenlyApp
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.BackupManager
import org.mhs.deenlypro.data.Cities
import org.mhs.deenlypro.data.LocationHelper
import org.mhs.deenlypro.data.Prayer
import org.mhs.deenlypro.data.Prefs
import org.mhs.deenlypro.reminder.AlarmPermissions
import org.mhs.deenlypro.reminder.PrayerAlarmService
import org.mhs.deenlypro.reminder.ReminderScheduler
import org.mhs.deenlypro.util.Bg
import org.mhs.deenlypro.widget.WidgetUtil

class SettingsFragment : Fragment(R.layout.fragment_settings) {

    private lateinit var prefs: Prefs

    private val locationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { bind(); changed() }
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { bind(); changed() }

    private val createBackup =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) writeBackup(uri)
        }
    private val pickBackup =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) confirmRestore(uri)
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        prefs = Prefs(requireContext())
        view.findViewById<View>(R.id.scroll).applyBottomInset()

        click(view, R.id.row_auto) {
            val on = !prefs.autoLocation
            prefs.autoLocation = on
            if (on && !LocationHelper.hasPermission(requireContext())) {
                locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            bind(); changed()
        }
        click(view, R.id.row_backup) { createBackup.launch(BackupManager.suggestedFileName()) }
        click(view, R.id.row_restore) { pickBackup.launch(arrayOf("*/*")) }
        click(view, R.id.row_update) {
            startActivity(android.content.Intent(requireContext(), UpdateActivity::class.java))
        }
        click(view, R.id.row_city) { chooseCity() }
        click(view, R.id.row_method) { chooseMethod() }
        click(view, R.id.row_madhab) { chooseMadhab() }
        click(view, R.id.row_notif) {
            val on = !prefs.notificationsEnabled
            prefs.notificationsEnabled = on
            if (on && Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            bind(); changed()
        }
        click(view, R.id.row_exact) {
            if (Build.VERSION.SDK_INT >= 31 && !ReminderScheduler.canScheduleExact(requireContext())) {
                startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                        .setData(Uri.parse("package:" + requireContext().packageName))
                )
            }
        }
        click(view, R.id.row_pre) { choosePre() }
        click(view, R.id.row_sunrise) {
            prefs.setReminderEnabled(Prayer.SUNRISE, !prefs.reminderEnabled(Prayer.SUNRISE))
            bind(); changed()
        }
        click(view, R.id.row_fullscreen) {
            val on = !prefs.fullScreenAlarm
            prefs.fullScreenAlarm = on
            if (on && AlarmPermissions.missingRequired(requireContext()) > 0) AlarmSetupSheet.show(parentFragmentManager)
            bind()
        }
        click(view, R.id.row_alarm_sound) {
            prefs.alarmVibrate = !prefs.alarmVibrate
            bind()
        }
        click(view, R.id.row_alarm_setup) { AlarmSetupSheet.show(parentFragmentManager) }
        click(view, R.id.row_alarm_test) {
            PrayerAlarmService.start(requireContext().applicationContext, Prayer.DHUHR, System.currentTimeMillis(), test = true)
        }
        click(view, R.id.row_theme) { chooseTheme() }
        click(view, R.id.row_size) { chooseSize() }
        click(view, R.id.row_tajweed) {
            prefs.tajweedColoring = !prefs.tajweedColoring
            bind()
        }
        click(view, R.id.row_timefmt) { chooseTimeFormat() }
        click(view, R.id.row_translit) {
            prefs.showTranslit = !prefs.showTranslit
            bind()
        }
        click(view, R.id.row_translit_style) { chooseTranslitStyle() }
        click(view, R.id.row_widget_bg_theme) { chooseWidgetBgTheme() }
        click(view, R.id.row_widget_bg_opacity) { chooseWidgetBgOpacity() }
        click(view, R.id.row_sunnah) {
            prefs.showSunnah = !prefs.showSunnah
            bind()
        }
        click(view, R.id.row_jumat) {
            prefs.showJumat = !prefs.showJumat
            bind()
        }
        click(view, R.id.row_sources) {
            AlertDialog.Builder(requireContext())
                .setTitle(R.string.set_sources)
                .setMessage(R.string.set_sources_text)
                .setPositiveButton(R.string.set_close, null)
                .show()
        }
        bind()
    }

    override fun onResume() {
        super.onResume()
        if (view != null) {
            bind()
            refreshUpdateBadge()
        }
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden && view != null) bind()
    }

    private fun click(root: View, id: Int, action: () -> Unit) {
        root.findViewById<View>(id).setOnClickListener { action() }
    }

    /** Rebuilds prayer times / alarms after a setting that affects them. */
    private fun changed() {
        val app = requireContext().applicationContext
        Bg.io { ReminderScheduler.scheduleAll(app) }
    }

    private fun bind() {
        val v = view ?: return
        val ctx = requireContext()
        v.findViewById<SwitchCompat>(R.id.sw_auto).isChecked = prefs.autoLocation
        val cityName = if (prefs.autoLocation) {
            prefs.lastAutoPlace()?.name ?: getString(R.string.location_current)
        } else {
            (prefs.savedPlace() ?: Cities.DEFAULT).name
        }
        v.findViewById<TextView>(R.id.val_city).text = cityName

        val keys = resources.getStringArray(R.array.method_keys)
        val labels = resources.getStringArray(R.array.method_labels)
        v.findViewById<TextView>(R.id.val_method).text = labels[keys.indexOf(prefs.method).coerceAtLeast(0)]
        v.findViewById<TextView>(R.id.val_madhab).text =
            getString(if (prefs.hanafi) R.string.set_madhab_hanafi else R.string.set_madhab_shafi)

        v.findViewById<SwitchCompat>(R.id.sw_notif).isChecked = prefs.notificationsEnabled
        v.findViewById<TextView>(R.id.val_exact).text = getString(
            if (ReminderScheduler.canScheduleExact(ctx)) R.string.set_exact_on else R.string.set_exact_needs
        )
        v.findViewById<TextView>(R.id.val_pre).text = preLabel(prefs.preMinutes)
        v.findViewById<SwitchCompat>(R.id.sw_sunrise).isChecked = prefs.reminderEnabled(Prayer.SUNRISE)
        v.findViewById<SwitchCompat>(R.id.sw_fullscreen).isChecked = prefs.fullScreenAlarm
        v.findViewById<SwitchCompat>(R.id.sw_alarm_sound).isChecked = prefs.alarmVibrate
        val missing = AlarmPermissions.missingRequired(ctx)
        v.findViewById<TextView>(R.id.val_alarm_setup).text =
            if (missing == 0) getString(R.string.set_perm_on) else getString(R.string.set_perm_needs)

        v.findViewById<TextView>(R.id.val_theme).text = themeLabels()[prefs.theme.coerceIn(0, 2)]
        v.findViewById<TextView>(R.id.val_size).text = sizeLabels()[prefs.arabicSize.coerceIn(0, 2)]
        v.findViewById<SwitchCompat>(R.id.sw_tajweed).isChecked = prefs.tajweedColoring
        v.findViewById<TextView>(R.id.val_timefmt).text = timeFormatLabels()[prefs.timeFormat.coerceIn(0, 2)]
        v.findViewById<SwitchCompat>(R.id.sw_translit).isChecked = prefs.showTranslit
        v.findViewById<SwitchCompat>(R.id.sw_sunnah).isChecked = prefs.showSunnah
        v.findViewById<SwitchCompat>(R.id.sw_jumat).isChecked = prefs.showJumat
        v.findViewById<TextView>(R.id.val_translit_style).text = translitStyleLabels()[prefs.translitStyle.coerceIn(0, 2)]
        v.findViewById<TextView>(R.id.val_widget_bg_theme).text = widgetBgThemeLabels()[prefs.widgetBgTheme.coerceIn(0, 4)]
        v.findViewById<TextView>(R.id.val_widget_bg_opacity).text = widgetBgOpacityLabels()[prefs.widgetBgOpacity.coerceIn(0, 4)]
    }

    private fun widgetBgThemeLabels() = arrayOf(
        getString(R.string.set_widget_theme_auto),
        getString(R.string.set_widget_theme_green),
        getString(R.string.set_widget_theme_dark),
        getString(R.string.set_widget_theme_light),
        getString(R.string.set_widget_theme_gold)
    )

    private fun widgetBgOpacityLabels() = arrayOf(
        getString(R.string.set_widget_opacity_100),
        getString(R.string.set_widget_opacity_90),
        getString(R.string.set_widget_opacity_75),
        getString(R.string.set_widget_opacity_50),
        getString(R.string.set_widget_opacity_25)
    )

    private fun chooseWidgetBgTheme() {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.set_widget_bg_theme)
            .setSingleChoiceItems(widgetBgThemeLabels(), prefs.widgetBgTheme) { d, which ->
                prefs.widgetBgTheme = which
                d.dismiss()
                bind()
                WidgetUtil.notifyWidgetsUpdate(requireContext())
            }
            .setNegativeButton(R.string.set_cancel, null)
            .show()
    }

    private fun chooseWidgetBgOpacity() {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.set_widget_bg_opacity)
            .setSingleChoiceItems(widgetBgOpacityLabels(), prefs.widgetBgOpacity) { d, which ->
                prefs.widgetBgOpacity = which
                d.dismiss()
                bind()
                WidgetUtil.notifyWidgetsUpdate(requireContext())
            }
            .setNegativeButton(R.string.set_cancel, null)
            .show()
    }

    private fun writeBackup(uri: android.net.Uri) {
        val app = requireContext().applicationContext
        val version = org.mhs.deenlypro.data.UpdateRepository.currentVersion(app)
        Bg.load({ BackupManager.export(app, uri, version) }) { _, err ->
            if (!isAdded) return@load
            Toast.makeText(
                requireContext(), if (err == null) R.string.backup_done else R.string.backup_failed, Toast.LENGTH_SHORT
            ).show()
        }
    }

    /** Reads the file first, shows what it holds, and only replaces the current data after confirmation. */
    private fun confirmRestore(uri: android.net.Uri) {
        val app = requireContext().applicationContext
        Bg.load({ BackupManager.inspect(app, uri) }) { info, err ->
            if (!isAdded) return@load
            if (info == null) {
                Toast.makeText(
                    requireContext(), getString(R.string.backup_read_failed, err?.message ?: "-"), Toast.LENGTH_LONG
                ).show()
                return@load
            }
            AlertDialog.Builder(requireContext())
                .setTitle(R.string.backup_confirm_title)
                .setMessage(getString(R.string.backup_confirm_text, info.createdAt, info.appVersion, info.trackedDays))
                .setPositiveButton(R.string.backup_confirm_ok) { _, _ -> runRestore(uri) }
                .setNegativeButton(R.string.set_cancel, null)
                .show()
        }
    }

    private fun runRestore(uri: android.net.Uri) {
        val app = requireContext().applicationContext
        Bg.load({
            BackupManager.restore(app, uri)
            // Re-arm the alarms for the restored reminder settings; a failure here must not count as a failed restore.
            runCatching { ReminderScheduler.scheduleAll(app) }
        }) { _, err ->
            if (!isAdded) return@load
            if (err != null) {
                Toast.makeText(requireContext(), getString(R.string.backup_read_failed, err.message ?: "-"), Toast.LENGTH_LONG).show()
                return@load
            }
            Toast.makeText(requireContext(), R.string.backup_restored, Toast.LENGTH_SHORT).show()
            DeenlyApp.applyTheme(Prefs(requireContext()).theme)
            WidgetUtil.notifyWidgetsUpdate(requireContext())
            // Rebuild every screen so tracker, bookmarks and settings show the restored data.
            requireActivity().recreate()
        }
    }

    private fun translitStyleLabels() = arrayOf(
        getString(R.string.set_translit_style_simple),
        getString(R.string.set_translit_style_spelling),
        getString(R.string.set_translit_style_diacritic)
    )

    private fun chooseTranslitStyle() {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.set_translit_style)
            .setSingleChoiceItems(translitStyleLabels(), prefs.translitStyle) { d, which ->
                prefs.translitStyle = which
                d.dismiss()
                bind()
            }
            .setNegativeButton(R.string.set_cancel, null)
            .show()
    }

    private fun preLabel(min: Int): String =
        if (min == 0) getString(R.string.set_pre_off) else getString(R.string.set_pre_minutes, min)

    private fun themeLabels() = arrayOf(
        getString(R.string.set_theme_system), getString(R.string.set_theme_light), getString(R.string.set_theme_dark)
    )

    private fun sizeLabels() = arrayOf(
        getString(R.string.set_size_small), getString(R.string.set_size_medium), getString(R.string.set_size_large)
    )

    private fun chooseCity() {
        val names = Cities.ALL.map { it.name }.toTypedArray()
        val current = Cities.ALL.indexOfFirst { it.name == prefs.savedPlace()?.name }
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.set_city_dialog)
            .setSingleChoiceItems(names, current) { d, which ->
                prefs.saveCity(Cities.ALL[which])
                prefs.autoLocation = false
                d.dismiss()
                bind(); changed()
            }
            .setNegativeButton(R.string.set_cancel, null)
            .show()
    }

    private fun chooseMethod() {
        val keys = resources.getStringArray(R.array.method_keys)
        val labels = resources.getStringArray(R.array.method_labels)
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.set_method)
            .setSingleChoiceItems(labels, keys.indexOf(prefs.method)) { d, which ->
                prefs.method = keys[which]
                d.dismiss()
                bind(); changed()
            }
            .setNegativeButton(R.string.set_cancel, null)
            .show()
    }

    private fun chooseMadhab() {
        val labels = arrayOf(getString(R.string.set_madhab_shafi), getString(R.string.set_madhab_hanafi))
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.set_madhab)
            .setSingleChoiceItems(labels, if (prefs.hanafi) 1 else 0) { d, which ->
                prefs.hanafi = which == 1
                d.dismiss()
                bind(); changed()
            }
            .setNegativeButton(R.string.set_cancel, null)
            .show()
    }

    private fun choosePre() {
        val options = resources.getIntArray(R.array.pre_minutes_options)
        val labels = options.map { preLabel(it) }.toTypedArray()
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.set_pre_reminder)
            .setSingleChoiceItems(labels, options.indexOf(prefs.preMinutes)) { d, which ->
                prefs.preMinutes = options[which]
                d.dismiss()
                bind(); changed()
            }
            .setNegativeButton(R.string.set_cancel, null)
            .show()
    }

    private fun chooseTheme() {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.set_theme)
            .setSingleChoiceItems(themeLabels(), prefs.theme) { d, which ->
                prefs.theme = which
                d.dismiss()
                DeenlyApp.applyTheme(which)
            }
            .setNegativeButton(R.string.set_cancel, null)
            .show()
    }

    private fun timeFormatLabels() = arrayOf(
        getString(R.string.set_time_system), getString(R.string.set_time_24), getString(R.string.set_time_12)
    )

    private fun chooseTimeFormat() {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.set_time_format)
            .setSingleChoiceItems(timeFormatLabels(), prefs.timeFormat) { d, which ->
                prefs.timeFormat = which
                d.dismiss()
                bind()
            }
            .setNegativeButton(R.string.set_cancel, null)
            .show()
    }

    private fun chooseSize() {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.set_arabic_size)
            .setSingleChoiceItems(sizeLabels(), prefs.arabicSize) { d, which ->
                prefs.arabicSize = which
                d.dismiss()
                bind()
            }
            .setNegativeButton(R.string.set_cancel, null)
            .show()
    }

    /** Version line plus a badge: gold "Pembaruan baru" for a normal release, outlined "Pre-release" for a test build. */
    private fun refreshUpdateBadge() {
        val v = view ?: return
        val ctx = requireContext().applicationContext
        v.findViewById<TextView>(R.id.val_update).text =
            getString(R.string.set_update_version, org.mhs.deenlypro.data.UpdateRepository.currentVersion(ctx))
        Bg.load({
            val list = org.mhs.deenlypro.data.UpdateRepository.releases(ctx)
            org.mhs.deenlypro.data.UpdateRepository.status(ctx, list)
        }) { status, _ ->
            if (!isAdded || status == null) return@load
            val badge = view?.findViewById<TextView>(R.id.badge_update) ?: return@load
            when {
                status.stable != null -> {
                    badge.setText(R.string.badge_update)
                    badge.setBackgroundResource(R.drawable.bg_badge_gold)
                    badge.setTextColor(ContextCompat.getColor(requireContext(), R.color.green_900))
                    badge.visibility = View.VISIBLE
                }
                status.pre != null -> {
                    badge.setText(R.string.badge_pre)
                    badge.setBackgroundResource(R.drawable.bg_chip_outline)
                    badge.setTextColor(ContextCompat.getColor(requireContext(), R.color.gold_deep))
                    badge.visibility = View.VISIBLE
                }
                else -> badge.visibility = View.GONE
            }
        }
    }
}
