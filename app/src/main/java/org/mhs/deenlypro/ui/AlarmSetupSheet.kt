package org.mhs.deenlypro.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentManager
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import org.mhs.deenlypro.R
import org.mhs.deenlypro.reminder.AlarmPermissions

/**
 * Explains and requests, one by one, what the full-screen prayer reminder needs to work while the app is closed.
 * Each row opens the matching system screen; the list refreshes when the user comes back.
 */
class AlarmSetupSheet : BottomSheetDialogFragment() {

    companion object {
        private const val TAG = "alarm_setup"

        fun show(fm: FragmentManager) {
            if (fm.findFragmentByTag(TAG) == null && !fm.isStateSaved) AlarmSetupSheet().show(fm, TAG)
        }
    }

    private class Step(
        val title: Int,
        val desc: Int,
        val isOn: (Context) -> Boolean,
        val open: () -> Unit
    )

    private lateinit var steps: List<Step>
    private lateinit var list: LinearLayout
    private lateinit var summary: TextView

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { render() }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.sheet_alarm_setup, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        list = view.findViewById(R.id.setup_list)
        summary = view.findViewById(R.id.setup_summary)
        view.findViewById<View>(R.id.setup_done).setOnClickListener { dismiss() }

        val pkg = requireContext().packageName
        val uri = Uri.parse("package:$pkg")
        val s = ArrayList<Step>()
        if (Build.VERSION.SDK_INT >= 33) {
            s.add(Step(R.string.setup_notif_title, R.string.setup_notif_desc, AlarmPermissions::hasNotification) { askNotification() })
        }
        if (Build.VERSION.SDK_INT >= 31) {
            s.add(Step(R.string.setup_exact_title, R.string.setup_exact_desc, AlarmPermissions::hasExactAlarm) {
                launch(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).setData(uri))
            })
        }
        s.add(Step(R.string.setup_overlay_title, R.string.setup_overlay_desc, AlarmPermissions::hasOverlay) {
            launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).setData(uri))
        })
        if (Build.VERSION.SDK_INT >= 34) {
            s.add(Step(R.string.setup_fsi_title, R.string.setup_fsi_desc, AlarmPermissions::hasFullScreenIntent) {
                launch(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).setData(uri))
            })
        }
        if (Build.VERSION.SDK_INT >= 23) {
            s.add(Step(R.string.setup_battery_title, R.string.setup_battery_desc, AlarmPermissions::ignoresBatteryOptimizations) {
                launch(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).setData(uri))
            })
        }
        steps = s
        render()
    }

    override fun onResume() {
        super.onResume()
        if (::steps.isInitialized) render()
    }

    /** Opens a system settings screen; falls back to the app's own details page on phones that lack it. */
    private fun launch(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.parse("package:" + requireContext().packageName))
            )
        }
    }

    private fun askNotification() {
        val ctx = requireContext()
        val flags = ctx.getSharedPreferences("deenly_flags", Context.MODE_PRIVATE)
        val denied = flags.getBoolean("asked_notif", false) &&
            !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
        if (denied) {
            // Denied with "don't ask again": the system dialog will not appear any more, so open the settings page.
            launch(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            )
        } else {
            flags.edit().putBoolean("asked_notif", true).apply()
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun render() {
        val ctx = context ?: return
        list.removeAllViews()
        val inflater = LayoutInflater.from(ctx)
        for (step in steps) {
            val row = inflater.inflate(R.layout.item_alarm_setup, list, false)
            row.findViewById<TextView>(R.id.setup_title).setText(step.title)
            row.findViewById<TextView>(R.id.setup_desc).setText(step.desc)
            val action = row.findViewById<TextView>(R.id.setup_action)
            if (step.isOn(ctx)) {
                action.setText(R.string.setup_on)
                action.setTextColor(ContextCompat.getColor(ctx, R.color.accent))
                action.background = null
                action.isClickable = false
            } else {
                action.setText(R.string.setup_allow)
                action.setTextColor(ContextCompat.getColor(ctx, R.color.green_900))
                action.setBackgroundResource(R.drawable.bg_button_gold)
                action.setOnClickListener { step.open() }
            }
            list.addView(row)
        }
        val missing = AlarmPermissions.missingRequired(ctx)
        summary.text = if (missing == 0) getString(R.string.setup_summary_ok)
        else getString(R.string.setup_summary_missing, missing)
    }
}
