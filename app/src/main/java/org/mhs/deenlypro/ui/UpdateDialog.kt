package org.mhs.deenlypro.ui

import android.animation.Animator
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.CheckBox
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.Prefs
import org.mhs.deenlypro.data.ReleaseInfo
import org.mhs.deenlypro.data.UpdateRepository
import org.mhs.deenlypro.util.Bg
import kotlin.math.min

/**
 * "Update available" card, shown when the app opens and a normal (non pre-release) version is out.
 * Pre-releases never open this card; they only get a badge in Settings.
 */
object UpdateDialog {
    /** At most once per app launch, however many times the screen is recreated. */
    private var shownThisLaunch = false

    fun maybeShow(activity: AppCompatActivity) {
        if (shownThisLaunch) return
        val app = activity.applicationContext
        Bg.load({ UpdateRepository.releases(app) }) { list, _ ->
            if (list == null) return@load
            if (activity.isFinishing || activity.isDestroyed) return@load
            if (!activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@load
            val stable = UpdateRepository.status(app, list).stable ?: return@load
            if (Prefs(app).isUpdateSnoozed(stable.tag)) return@load
            shownThisLaunch = true
            show(activity, stable)
        }
    }

    private fun show(activity: AppCompatActivity, release: ReleaseInfo) {
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val v = LayoutInflater.from(activity).inflate(R.layout.dialog_update, null)
        dialog.setContentView(v)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setDimAmount(0.55f)
            val width = min((activity.resources.displayMetrics.widthPixels * 0.9f).toInt(), activity.dp(400))
            setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        val current = UpdateRepository.currentVersion(activity)
        v.findViewById<TextView>(R.id.dlg_version).text = "v" + UpdateRepository.display(release.tag)
        v.findViewById<TextView>(R.id.dlg_message).text =
            activity.getString(R.string.dlg_update_msg, UpdateRepository.display(release.tag), current)
        val notes = v.findViewById<TextView>(R.id.dlg_notes)
        if (release.notes.isBlank()) {
            v.findViewById<View>(R.id.dlg_notes_box).visibility = View.GONE
        } else {
            notes.text = org.mhs.deenlypro.util.Markdown.render(activity, release.notes, notes.textSize)
        }

        val snooze = v.findViewById<CheckBox>(R.id.dlg_snooze)
        v.findViewById<View>(R.id.dlg_later).setOnClickListener { dialog.dismiss() }
        v.findViewById<View>(R.id.dlg_now).setOnClickListener {
            activity.startActivity(Intent(activity, UpdateActivity::class.java))
            dialog.dismiss()
        }

        // Twinkling stars in the header; stopped when the card closes.
        val anims = ArrayList<Animator>()
        listOf(R.id.dlg_star_1 to 1400L, R.id.dlg_star_2 to 1900L).forEach { (id, ms) ->
            val star = v.findViewById<View>(id)
            star.alpha = 0.3f
            anims += ObjectAnimator.ofFloat(star, View.ALPHA, 0.3f, 1f).apply {
                duration = ms
                repeatMode = ValueAnimator.REVERSE
                repeatCount = ValueAnimator.INFINITE
                interpolator = AccelerateDecelerateInterpolator()
                start()
            }
        }

        dialog.setOnDismissListener {
            anims.forEach { it.cancel() }
            // "Ignore for a week" applies however the card is closed.
            if (snooze.isChecked) Prefs(activity).snoozeUpdate(release.tag)
        }

        val card = v.findViewById<View>(R.id.dlg_card)
        card.alpha = 0f
        card.scaleX = 0.9f
        card.scaleY = 0.9f
        dialog.show()
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(360)
            .setInterpolator(OvershootInterpolator(1.6f)).start()
    }

    fun openUrl(activity: AppCompatActivity, url: String) {
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(activity, R.string.update_open_failed, Toast.LENGTH_SHORT).show()
        }
    }
}
