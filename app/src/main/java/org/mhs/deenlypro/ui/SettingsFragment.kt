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

    private val pickTone =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) useToneFile(uri, fajr = false)
        }
    private val pickFajrTone =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) useToneFile(uri, fajr = true)
        }

    /** A settings category: its row on the overview, the page it opens and the page title. */
    private class Page(val entry: Int, val content: Int, val title: Int)

    private val pages = listOf(
        Page(R.id.hub_location, R.id.page_location, R.string.hub_location),
        Page(R.id.hub_reminders, R.id.page_reminders, R.string.hub_reminders),
        Page(R.id.hub_alarm, R.id.page_alarm, R.string.hub_alarm),
        Page(R.id.hub_display, R.id.page_display, R.string.hub_display),
        Page(R.id.hub_tracker, R.id.page_tracker, R.string.hub_tracker),
        Page(R.id.hub_backup, R.id.page_backup, R.string.hub_backup),
        Page(R.id.hub_about, R.id.page_about, R.string.hub_about)
    )

    /** Index into [pages] of the open category, -1 on the overview. */
    private var openPage = -1

    private fun showPage(index: Int, animate: Boolean) {
        val v = view ?: return
        openPage = index
        v.findViewById<View>(R.id.hub).visibility = if (index < 0) View.VISIBLE else View.GONE
        pages.forEachIndexed { i, p ->
            v.findViewById<View>(p.content).visibility = if (i == index) View.VISIBLE else View.GONE
        }
        (activity as? SettingsActivity)?.setPageTitle(pages.getOrNull(index)?.title)
        if (animate) {
            val shown = v.findViewById<View>(pages.getOrNull(index)?.content ?: R.id.hub)
            shown.alpha = 0f
            shown.translationX = (if (index < 0) -24 else 24) * resources.displayMetrics.density
            shown.animate().alpha(1f).translationX(0f).setDuration(160).start()
        }
    }

    /** @return true if a category page was open and has been closed. */
    fun closePage(): Boolean {
        if (openPage < 0) return false
        showPage(-1, animate = true)
        return true
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("page", openPage)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        prefs = Prefs(requireContext())
        view.findViewById<View>(R.id.hub).applyBottomInset()
        pages.forEachIndexed { i, p ->
            view.findViewById<View>(p.content).applyBottomInset()
            click(view, p.entry) { showPage(i, animate = true) }
        }
        showPage(savedInstanceState?.getInt("page", -1) ?: -1, animate = false)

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
        click(view, R.id.row_alarm_vibrate) {
            prefs.alarmVibrate = !prefs.alarmVibrate
            bind()
        }
        click(view, R.id.row_alarm_audio) {
            prefs.alarmAudio = !prefs.alarmAudio
            bind()
        }
        click(view, R.id.row_alarm_tone_fajr) { chooseTone(fajr = true) }
        click(view, R.id.row_alarm_tone) { chooseTone(fajr = false) }
        click(view, R.id.row_alarm_setup) { AlarmSetupSheet.show(parentFragmentManager) }
        click(view, R.id.row_alarm_test) { chooseTest() }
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
        v.findViewById<SwitchCompat>(R.id.sw_alarm_vibrate).isChecked = prefs.alarmVibrate
        v.findViewById<SwitchCompat>(R.id.sw_alarm_audio).isChecked = prefs.alarmAudio
        v.findViewById<TextView>(R.id.val_alarm_tone_fajr).text = toneLabel(fajr = true)
        v.findViewById<TextView>(R.id.val_alarm_tone).text = toneLabel(fajr = false)
        // The sounds only matter while audio is on.
        v.findViewById<View>(R.id.row_alarm_tone_fajr).alpha = if (prefs.alarmAudio) 1f else 0.5f
        v.findViewById<View>(R.id.row_alarm_tone).alpha = if (prefs.alarmAudio) 1f else 0.5f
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
        bindOverview(v)
    }

    /** One-line state of each category, shown on the overview. */
    private fun bindOverview(v: View) {
        fun set(id: Int, text: String) {
            v.findViewById<TextView>(id).text = text
        }
        fun value(id: Int) = v.findViewById<TextView>(id).text.toString()
        fun onOff(on: Boolean) = getString(if (on) R.string.hub_sub_on_short else R.string.hub_sub_off_short)

        set(R.id.sub_location, getString(R.string.hub_sub_location, value(R.id.val_city), value(R.id.val_madhab)))
        set(
            R.id.sub_reminders,
            if (prefs.notificationsEnabled) getString(R.string.hub_sub_reminders_on, value(R.id.val_pre))
            else getString(R.string.hub_sub_off)
        )
        val alarm = listOfNotNull(
            getString(R.string.set_alarm_overlay).takeIf { prefs.fullScreenAlarm },
            getString(R.string.set_alarm_vibrate).takeIf { prefs.alarmVibrate },
            getString(R.string.set_alarm_audio).takeIf { prefs.alarmAudio }
        )
        set(R.id.sub_alarm, if (alarm.isEmpty()) getString(R.string.hub_sub_alarm_none) else alarm.joinToString(" · "))
        set(R.id.sub_display, value(R.id.val_theme) + " · " + value(R.id.val_size))
        set(R.id.sub_tracker, getString(R.string.hub_sub_tracker, onOff(prefs.showSunnah), onOff(prefs.showJumat)))
        set(R.id.sub_backup, getString(R.string.hub_sub_backup))
        val version = org.mhs.deenlypro.data.UpdateRepository.currentVersion(requireContext())
        set(R.id.sub_about, getString(R.string.set_update_version, version))
    }

    private fun toneLabel(fajr: Boolean): String = when {
        prefs.alarmSoundMode(fajr) == 1 -> getString(R.string.set_tone_azan)
        prefs.alarmSoundMode(fajr) == 2 && prefs.alarmSoundUri(fajr) != null ->
            prefs.alarmSoundName(fajr) ?: getString(R.string.set_tone_file_default)
        else -> getString(R.string.set_tone_system)
    }

    /** Phone alarm tone (default), the bundled adzan (Subuh has its own recording) or any audio file. */
    private fun chooseTone(fajr: Boolean) {
        val labels = ArrayList<String>()
        val actions = ArrayList<() -> Unit>()
        labels.add(getString(R.string.set_tone_system))
        actions.add { prefs.setAlarmSoundMode(fajr, 0) }
        labels.add(getString(R.string.set_tone_azan))
        actions.add { prefs.setAlarmSoundMode(fajr, 1) }
        if (prefs.alarmSoundUri(fajr) != null) {
            val name = prefs.alarmSoundName(fajr) ?: getString(R.string.set_tone_file_default)
            labels.add(getString(R.string.set_tone_file, name))
            actions.add { prefs.setAlarmSoundMode(fajr, 2) }
        }
        labels.add(getString(R.string.set_tone_pick))
        actions.add { (if (fajr) pickFajrTone else pickTone).launch(arrayOf("audio/*")) }
        // Modes 0, 1 and 2 are listed in that order, so the mode is also the checked position.
        val checked = prefs.alarmSoundMode(fajr).coerceAtMost(labels.size - 2)

        AlertDialog.Builder(requireContext())
            .setTitle(if (fajr) R.string.set_alarm_tone_fajr else R.string.set_alarm_tone)
            .setSingleChoiceItems(labels.toTypedArray(), checked) { d, which ->
                actions[which]()
                d.dismiss()
                bind()
            }
            .setNegativeButton(R.string.set_cancel, null)
            .show()
    }

    /** Shows the reminder right away, as for Subuh or as for another prayer, so both sounds can be checked. */
    private fun chooseTest() {
        val labels = arrayOf(getString(R.string.set_test_fajr), getString(R.string.set_test_other))
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.set_alarm_test)
            .setItems(labels) { _, which ->
                val prayer = if (which == 0) Prayer.FAJR else Prayer.DHUHR
                PrayerAlarmService.start(requireContext().applicationContext, prayer, System.currentTimeMillis(), test = true)
            }
            .setNegativeButton(R.string.set_cancel, null)
            .show()
    }

    private fun useToneFile(uri: Uri, fajr: Boolean) {
        val resolver = requireContext().contentResolver
        // Keep read access so the alarm can still open the file after a restart.
        runCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val name = runCatching {
            resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull()
        prefs.setAlarmSoundFile(fajr, uri.toString(), name)
        bind()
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
