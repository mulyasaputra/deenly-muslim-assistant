package org.mhs.deenlypro.ui

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.Prefs
import org.mhs.deenlypro.reminder.AlarmPermissions
import org.mhs.deenlypro.reminder.ReminderScheduler
import org.mhs.deenlypro.util.Bg

class MainActivity : AppCompatActivity() {

    private lateinit var nav: BottomNavBar
    private val tags = arrayOf("home", "quran", "doa", "calendar", "tracker")

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)

        nav = findViewById(R.id.nav)
        // The bar is docked at the bottom; extend it under the gesture / navigation area.
        nav.applyBottomInset()

        val fm = supportFragmentManager
        if (savedInstanceState == null) {
            val frags: List<Fragment> = listOf(
                HomeFragment(), QuranFragment(), DoaFragment(), CalendarFragment(), TrackerFragment()
            )
            val t = fm.beginTransaction()
            frags.forEachIndexed { i, f ->
                t.add(R.id.container, f, tags[i])
                if (i != 0) t.hide(f)
            }
            t.commit()
        }
        val start = savedInstanceState?.getInt("tab", 0) ?: 0
        nav.select(start, false)
        showTab(start)
        nav.onSelected = { showTab(it) }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (nav.selectedIndex != 0) {
                    nav.select(0, true)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        askNotificationPermissionOnce()

        // Normal releases get a popup (pre-releases only get a badge in Settings). Wait a moment so the UI settles first.
        if (savedInstanceState == null) {
            window.decorView.postDelayed({ UpdateDialog.maybeShow(this) }, 1800)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", nav.selectedIndex)
    }

    override fun onStart() {
        super.onStart()
        maybeShowAlarmSetup()
        val app = applicationContext
        Bg.io {
            // Remove update files that were already installed (or are outdated).
            org.mhs.deenlypro.data.UpdateInstaller.cleanup(app)
            // Warm the cache (skipped when a recent attempt failed, e.g. while offline), then re-arm alarms.
            val flags = app.getSharedPreferences("deenly_flags", MODE_PRIVATE)
            val now = System.currentTimeMillis()
            if (now - flags.getLong("prefetch_failed_at", 0L) > 10 * 60_000L) {
                val place = org.mhs.deenlypro.data.LocationHelper.resolve(app)
                val missing = (0 until 30).any {
                    org.mhs.deenlypro.data.PrayerRepository.cachedDay(
                        app, place, org.mhs.deenlypro.util.TimeUtil.dateString(it)
                    ) == null
                }
                if (missing) {
                    org.mhs.deenlypro.data.PrayerRepository.prefetch(app, place, 30)
                    val stillMissing = (0 until 7).any {
                        org.mhs.deenlypro.data.PrayerRepository.cachedDay(
                            app, place, org.mhs.deenlypro.util.TimeUtil.dateString(it)
                        ) == null
                    }
                    if (stillMissing) flags.edit().putLong("prefetch_failed_at", now).apply()
                }
            }
            ReminderScheduler.scheduleAll(app)
        }
    }

    private var shownIndex = -1

    private fun showTab(index: Int) {
        val fm = supportFragmentManager
        val t = fm.beginTransaction()
        t.setReorderingAllowed(true)
        // Slide + fade in the direction of travel (skipped for the very first show).
        if (shownIndex >= 0 && shownIndex != index) {
            if (index > shownIndex) t.setCustomAnimations(R.anim.slide_in_right, R.anim.slide_out_left)
            else t.setCustomAnimations(R.anim.slide_in_left, R.anim.slide_out_right)
        }
        shownIndex = index
        tags.forEachIndexed { i, tag ->
            val f = fm.findFragmentByTag(tag) ?: return@forEachIndexed
            if (i == index) t.show(f) else t.hide(f)
        }
        t.commitAllowingStateLoss()
        updateSystemBars(index)
    }

    private fun updateSystemBars(index: Int) {
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        // Home has a dark green hero behind the status bar; other tabs use the plain background.
        controller.isAppearanceLightStatusBars = !night && index != 0
        controller.isAppearanceLightNavigationBars = !night
    }

    fun openTab(index: Int) {
        nav.select(index, true)
    }

    fun openDoa(categoryId: String) {
        nav.select(2, true)
        (supportFragmentManager.findFragmentByTag("doa") as? DoaFragment)?.selectCategory(categoryId)
    }

    /**
     * Android never asks for "alarm at exact time" or "display over other apps" by itself, so without this guide
     * the full-screen reminder silently falls back to a plain notification when the app is closed.
     * Shown once after install or update, and again whenever an alarm could not start the full-screen reminder.
     */
    private fun maybeShowAlarmSetup() {
        val prefs = Prefs(this)
        if (!prefs.fullScreenAlarm || !prefs.notificationsEnabled) return
        if (AlarmPermissions.missingRequired(this) == 0) {
            prefs.alarmDegraded = false
            return
        }
        if (prefs.alarmSetupShown && !prefs.alarmDegraded) return
        window.decorView.postDelayed({
            if (isFinishing || isDestroyed) return@postDelayed
            prefs.alarmSetupShown = true
            prefs.alarmDegraded = false
            AlarmSetupSheet.show(supportFragmentManager)
        }, 2600)
    }

    private fun askNotificationPermissionOnce() {
        if (Build.VERSION.SDK_INT < 33) return
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        val flags = getSharedPreferences("deenly_flags", MODE_PRIVATE)
        if (!granted && Prefs(this).notificationsEnabled && !flags.getBoolean("asked_notif", false)) {
            flags.edit().putBoolean("asked_notif", true).apply()
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
