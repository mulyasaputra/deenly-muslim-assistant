package org.mhs.deenlypro.ui

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.method.LinkMovementMethod
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.ApkAsset
import org.mhs.deenlypro.data.ReleaseInfo
import org.mhs.deenlypro.data.UpdateInstaller
import org.mhs.deenlypro.data.UpdateRepository
import org.mhs.deenlypro.util.Bg
import org.mhs.deenlypro.util.Haptics
import org.mhs.deenlypro.util.Markdown
import java.io.File
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * One card: whether an update exists, what is new in it (or about the installed version when up to date),
 * and a fixed pill button at the bottom that downloads the APK inside the app and then installs it.
 */
class UpdateActivity : AppCompatActivity() {

    private lateinit var installed: TextView
    private lateinit var status: TextView
    private lateinit var sub: TextView
    private lateinit var checkButton: TextView
    private lateinit var body: View
    private lateinit var pill: View
    private lateinit var pillProgress: View
    private lateinit var pillLabel: TextView
    private lateinit var pillDivider: View
    private lateinit var pillSide: FrameLayout
    private lateinit var pillIcon: ImageView

    private var loading = false
    private var starAnim: ObjectAnimator? = null

    private var target: ReleaseInfo? = null
    private var selected: ApkAsset? = null
    private var downloading = false
    private var progress = 0f
    private var cancelFlag = AtomicBoolean(false)
    private var waitingForPermission = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, R.anim.slide_in_right, R.anim.slide_out_left)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, R.anim.slide_in_left, R.anim.slide_out_right)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left)
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_update)

        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !night
        controller.isAppearanceLightNavigationBars = !night

        findViewById<View>(R.id.topbar).applyTopInset()
        findViewById<View>(R.id.up_bar).applyBottomInset()
        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }

        installed = findViewById(R.id.up_installed)
        status = findViewById(R.id.up_status)
        sub = findViewById(R.id.up_sub)
        checkButton = findViewById(R.id.up_check)
        body = findViewById(R.id.up_body)
        pill = findViewById(R.id.pill)
        pillProgress = findViewById(R.id.pill_progress)
        pillLabel = findViewById(R.id.pill_label)
        pillDivider = findViewById(R.id.pill_divider)
        pillSide = findViewById(R.id.pill_side)
        pillIcon = findViewById(R.id.pill_icon)
        pillProgress.pivotX = 0f

        installed.text = getString(R.string.update_installed, UpdateRepository.currentVersion(this))
        checkButton.setOnClickListener {
            if (downloading) return@setOnClickListener
            Haptics.tap(this)
            load(force = true)
        }
        pillLabel.setOnClickListener { onMainClick() }
        pillSide.setOnClickListener { onSideClick() }

        val star = findViewById<View>(R.id.up_star)
        star.alpha = 0.3f
        starAnim = ObjectAnimator.ofFloat(star, View.ALPHA, 0.3f, 1f).apply {
            duration = 1500
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }

        Bg.io { UpdateInstaller.cleanup(applicationContext) }
        load(force = false)
    }

    override fun onResume() {
        super.onResume()
        // Back from the "install unknown apps" settings page: carry on with the installation.
        if (waitingForPermission && UpdateInstaller.canInstall(this)) {
            waitingForPermission = false
            val file = currentFile()
            if (file != null && file.exists()) UpdateInstaller.install(this, file)
        }
    }

    override fun onDestroy() {
        cancelFlag.set(true)
        starAnim?.cancel()
        super.onDestroy()
    }

    // --- Loading

    private fun load(force: Boolean) {
        if (loading) return
        loading = true
        checkButton.isEnabled = false
        checkButton.alpha = 0.6f
        checkButton.text = getString(R.string.update_checking)
        status.text = getString(R.string.update_status_checking)
        sub.text = ""
        val app = applicationContext
        Bg.load({ UpdateRepository.releases(app, force) }) { releases, _ ->
            if (isFinishing || isDestroyed) return@load
            loading = false
            checkButton.isEnabled = true
            checkButton.alpha = 1f
            checkButton.text = getString(R.string.update_check_again)
            if (releases == null) showError() else render(releases)
        }
    }

    private fun showError() {
        status.text = getString(R.string.update_status_error)
        sub.text = getString(R.string.update_error)
        body.visibility = View.GONE
        target = null
        selected = null
        refreshPill()
    }

    private fun render(releases: List<ReleaseInfo>) {
        val st = UpdateRepository.status(this, releases)
        val update = st.stable ?: st.pre
        target = update
        when {
            st.stable != null -> {
                status.text = getString(R.string.update_status_available, UpdateRepository.display(st.stable.tag))
                sub.text = getString(R.string.update_sub_available)
            }
            st.pre != null -> {
                status.text = getString(R.string.update_status_pre, UpdateRepository.display(st.pre.tag))
                sub.text = getString(R.string.update_sub_pre)
            }
            else -> {
                status.text = getString(R.string.update_status_latest)
                sub.text = getString(R.string.update_sub_latest)
            }
        }

        // Description: the new version when there is one, otherwise the version that is installed now.
        val shown: ReleaseInfo? = update ?: releases.firstOrNull {
            UpdateRepository.compareVersions(it.tag, UpdateRepository.currentVersion(this)) == 0
        }
        val titleView = findViewById<TextView>(R.id.up_notes_title)
        val notesView = findViewById<TextView>(R.id.up_notes)
        val dateView = findViewById<TextView>(R.id.up_date)
        val prerelease = findViewById<View>(R.id.chip_pre)
        if (update != null) {
            titleView.text = getString(R.string.update_whatsnew_in, UpdateRepository.display(update.tag))
        } else {
            titleView.text = getString(R.string.update_about_version, UpdateRepository.currentVersion(this))
        }
        if (shown != null && shown.notes.isNotBlank()) {
            notesView.text = Markdown.render(this, shown.notes, notesView.textSize)
            notesView.movementMethod = LinkMovementMethod.getInstance()
            notesView.setLinkTextColor(ContextCompat.getColor(this, R.color.accent))
            notesView.alpha = 1f
        } else {
            notesView.text = getString(R.string.update_no_desc)
            notesView.alpha = 0.6f
        }
        val date = shown?.let { UpdateRepository.formatDate(it.publishedAt) }.orEmpty()
        dateView.text = date
        dateView.visibility = if (date.isEmpty()) View.GONE else View.VISIBLE
        prerelease.visibility = if (shown?.prerelease == true) View.VISIBLE else View.GONE
        val link = shown?.htmlUrl ?: "${UpdateRepository.REPO_URL}/releases"
        findViewById<View>(R.id.up_github).setOnClickListener { UpdateDialog.openUrl(this, link) }

        if (body.visibility != View.VISIBLE) {
            body.alpha = 0f
            body.visibility = View.VISIBLE
            body.animate().alpha(1f).setDuration(300).start()
        }

        selected = update?.let { UpdateInstaller.recommended(it.apks) }
        refreshPill()
    }

    // --- Pill button

    private fun currentFile(): File? {
        val r = target ?: return null
        val a = selected ?: return null
        return UpdateInstaller.fileFor(this, r, a)
    }

    private fun isReady(): Boolean {
        val f = currentFile() ?: return false
        val a = selected ?: return false
        return UpdateInstaller.isReady(f, a)
    }

    private fun refreshPill() {
        val release = target
        if (release == null) {
            pill.visibility = View.GONE
            return
        }
        if (pill.visibility != View.VISIBLE) {
            pill.alpha = 0f
            pill.translationY = dp(16).toFloat()
            pill.visibility = View.VISIBLE
            pill.animate().alpha(1f).translationY(0f).setDuration(320).start()
        }
        val gold = ContextCompat.getColor(this, R.color.gold)
        val dark = ContextCompat.getColor(this, R.color.green_900)
        val asset = selected
        val multiple = release.apks.size > 1

        when {
            downloading -> {
                pill.setBackgroundResource(R.drawable.bg_pill_gold_track)
                pillLabel.setTextColor(dark)
                pillLabel.text = getString(R.string.pill_downloading, (progress * 100).toInt())
                pillIcon.setImageResource(R.drawable.ic_close)
                pillIcon.setColorFilter(dark)
                pillDivider.setBackgroundColor(0x66000000)
                pillSide.visibility = View.VISIBLE
                pillDivider.visibility = View.VISIBLE
                pillSide.contentDescription = getString(R.string.pill_cancel_cd)
            }
            asset == null -> {
                pill.setBackgroundResource(R.drawable.bg_pill_gold)
                pillProgress.scaleX = 0f
                pillLabel.setTextColor(dark)
                pillLabel.text = getString(R.string.pill_github)
                pillSide.visibility = View.GONE
                pillDivider.visibility = View.GONE
            }
            isReady() -> {
                pill.setBackgroundResource(R.drawable.bg_pill_green)
                pillProgress.scaleX = 0f
                pillLabel.setTextColor(gold)
                pillLabel.text = getString(R.string.pill_install)
                pillDivider.setBackgroundColor(0x66E8C27A)
                pillIcon.setImageResource(R.drawable.ic_chevron_down)
                pillIcon.setColorFilter(gold)
                pillSide.visibility = if (multiple) View.VISIBLE else View.GONE
                pillDivider.visibility = if (multiple) View.VISIBLE else View.GONE
                pillSide.contentDescription = getString(R.string.pill_choose_cd)
            }
            else -> {
                pill.setBackgroundResource(R.drawable.bg_pill_gold)
                pillProgress.scaleX = 0f
                pillLabel.setTextColor(dark)
                val size = UpdateRepository.formatSize(asset.size)
                pillLabel.text = if (size.isEmpty()) getString(R.string.pill_download)
                else getString(R.string.pill_download_size, size)
                pillDivider.setBackgroundColor(0x66000000)
                pillIcon.setImageResource(R.drawable.ic_chevron_down)
                pillIcon.setColorFilter(dark)
                pillSide.visibility = if (multiple) View.VISIBLE else View.GONE
                pillDivider.visibility = if (multiple) View.VISIBLE else View.GONE
                pillSide.contentDescription = getString(R.string.pill_choose_cd)
            }
        }
    }

    private fun onMainClick() {
        val release = target ?: return
        Haptics.tap(this)
        val asset = selected
        when {
            downloading -> Unit
            asset == null -> UpdateDialog.openUrl(this, release.htmlUrl)
            isReady() -> startInstall()
            else -> startDownload()
        }
    }

    private fun onSideClick() {
        Haptics.tap(this)
        if (downloading) {
            cancelFlag.set(true)
            return
        }
        chooseApk()
    }

    private fun chooseApk() {
        val release = target ?: return
        val apks = UpdateInstaller.sorted(release.apks)
        if (apks.size < 2) return
        val recommended = UpdateInstaller.recommended(apks)
        val labels = apks.map { a ->
            val size = UpdateRepository.formatSize(a.size)
            val parts = buildList {
                add(a.name)
                if (size.isNotEmpty()) add(size)
                if (a == recommended) add(getString(R.string.apk_recommended))
            }
            parts.joinToString(" · ")
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.apk_choose_title)
            .setSingleChoiceItems(labels, apks.indexOf(selected)) { dialog, which ->
                selected = apks[which]
                refreshPill()
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // --- Download and install

    private fun startDownload() {
        val release = target ?: return
        val asset = selected ?: return
        val file = UpdateInstaller.fileFor(this, release, asset)
        val flag = AtomicBoolean(false)
        cancelFlag = flag
        downloading = true
        progress = 0f
        pillProgress.scaleX = 0f
        refreshPill()
        val app = applicationContext
        Bg.io {
            var error: Throwable? = null
            try {
                UpdateInstaller.download(asset.url, file, flag) { done, total ->
                    if (total > 0) Bg.post { if (!flag.get()) setProgress(done.toFloat() / total) }
                }
                if (!UpdateInstaller.verify(app, file)) {
                    file.delete()
                    throw java.io.IOException("Invalid APK")
                }
            } catch (t: Throwable) {
                error = t
            }
            Bg.post { onDownloadFinished(error, flag.get()) }
        }
    }

    private fun setProgress(f: Float) {
        if (isFinishing || isDestroyed || !downloading) return
        progress = f.coerceIn(0f, 1f)
        pillProgress.animate().scaleX(progress).setDuration(140).start()
        pillLabel.text = getString(R.string.pill_downloading, (progress * 100).toInt())
    }

    private fun onDownloadFinished(error: Throwable?, cancelled: Boolean) {
        if (isFinishing || isDestroyed) return
        downloading = false
        pillProgress.animate().cancel()
        pillProgress.scaleX = 0f
        when {
            cancelled || error is CancellationException ->
                Toast.makeText(this, R.string.download_cancelled, Toast.LENGTH_SHORT).show()
            error != null -> Toast.makeText(
                this,
                if (error.message == "Invalid APK") R.string.download_corrupt else R.string.download_failed,
                Toast.LENGTH_LONG
            ).show()
            else -> Haptics.success(this)
        }
        refreshPill()
    }

    private fun startInstall() {
        val file = currentFile() ?: return
        if (!file.exists()) {
            refreshPill()
            return
        }
        if (!UpdateInstaller.canInstall(this)) {
            AlertDialog.Builder(this)
                .setTitle(R.string.install_perm_title)
                .setMessage(R.string.install_perm_msg)
                .setPositiveButton(R.string.install_perm_open) { _, _ ->
                    waitingForPermission = true
                    startActivity(
                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
                    )
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
            return
        }
        UpdateInstaller.install(this, file)
    }

    @Suppress("DEPRECATION")
    override fun finish() {
        super.finish()
        if (Build.VERSION.SDK_INT < 34) overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right)
    }
}
