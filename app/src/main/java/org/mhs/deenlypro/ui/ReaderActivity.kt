package org.mhs.deenlypro.ui

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.Prefs
import org.mhs.deenlypro.data.QuranRepository
import org.mhs.deenlypro.data.SurahData
import org.mhs.deenlypro.util.Bg
import org.mhs.deenlypro.util.QuranAudioPlayer

class ReaderActivity : AppCompatActivity() {

    private var surah = 1
    private var targetAyah = 1
    private var loaded = false

    private lateinit var prefs: Prefs
    private lateinit var adapter: AyahAdapter
    private lateinit var layoutManager: LinearLayoutManager
    private lateinit var list: RecyclerView
    private lateinit var progress: View
    private lateinit var errorBox: View

    private lateinit var btnPlaySurah: ImageButton
    private lateinit var audioBar: View
    private lateinit var btnAudioPrev: ImageButton
    private lateinit var btnAudioToggle: ImageButton
    private lateinit var btnAudioNext: ImageButton
    private lateinit var btnAudioClose: ImageButton
    private lateinit var audioStatusSub: TextView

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
        setContentView(R.layout.activity_reader)
        prefs = Prefs(this)

        surah = intent.getIntExtra(EXTRA_SURAH, 1).coerceIn(1, 114)
        targetAyah = intent.getIntExtra(EXTRA_AYAH, 1)

        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !night
        controller.isAppearanceLightNavigationBars = !night

        findViewById<View>(R.id.topbar).applyTopInset()
        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }

        val meta = SurahData.byNumber(surah)
        findViewById<TextView>(R.id.reader_title).text = meta.latin
        findViewById<TextView>(R.id.reader_arabic).text = meta.arabic
        findViewById<TextView>(R.id.reader_sub).text = getString(
            R.string.quran_surah_meta,
            getString(if (meta.medinan) R.string.quran_medinan else R.string.quran_meccan),
            meta.ayahCount
        )

        btnPlaySurah = findViewById(R.id.btn_play_surah)
        audioBar = findViewById(R.id.reader_audio_bar)
        btnAudioPrev = findViewById(R.id.btn_audio_prev)
        btnAudioToggle = findViewById(R.id.btn_audio_toggle)
        btnAudioNext = findViewById(R.id.btn_audio_next)
        btnAudioClose = findViewById(R.id.btn_audio_close)
        audioStatusSub = findViewById(R.id.audio_status_sub)

        list = findViewById(R.id.reader_list)
        progress = findViewById(R.id.reader_progress)
        errorBox = findViewById(R.id.reader_error_box)
        layoutManager = LinearLayoutManager(this)
        list.layoutManager = layoutManager
        adapter = AyahAdapter(
            surah = surah,
            prefs = prefs,
            onToggleBookmark = { ayah, added ->
                Toast.makeText(
                    this,
                    getString(if (added) R.string.reader_bookmark_added else R.string.reader_bookmark_removed, ayah),
                    Toast.LENGTH_SHORT
                ).show()
            },
            onPlayAudio = { ayah ->
                playOrToggleAudio(ayah)
            }
        )
        list.adapter = adapter

        val basePad = list.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(list) { v, insets ->
            val bottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
            v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, basePad + bottom)
            insets
        }

        btnPlaySurah.setOnClickListener { playOrToggleAudio(1) }
        btnAudioToggle.setOnClickListener { QuranAudioPlayer.togglePlayPause(this) }
        btnAudioPrev.setOnClickListener { QuranAudioPlayer.prevAyah(this) }
        btnAudioNext.setOnClickListener { QuranAudioPlayer.nextAyah(this) }
        btnAudioClose.setOnClickListener {
            QuranAudioPlayer.stop()
            audioBar.visibility = View.GONE
        }

        setupAudioListeners(meta.ayahCount)

        findViewById<View>(R.id.reader_retry).setOnClickListener { load() }
        load()
    }

    private fun setupAudioListeners(totalAyahs: Int) {
        QuranAudioPlayer.onAyahChange = { s, a ->
            if (!isFinishing && !isDestroyed && s == surah) {
                adapter.updateAudioState(a, true)
                val pos = adapter.positionOf(a)
                if (pos >= 0) layoutManager.scrollToPositionWithOffset(pos, 80)
                updateAudioBarUI(a, true, totalAyahs)
            }
        }

        QuranAudioPlayer.onStateChange = { playing ->
            if (!isFinishing && !isDestroyed && QuranAudioPlayer.playingSurah() == surah) {
                val a = QuranAudioPlayer.playingAyah()
                adapter.updateAudioState(a, playing)
                updateAudioBarUI(a, playing, totalAyahs)
            }
        }

        QuranAudioPlayer.onError = { msg ->
            if (!isFinishing && !isDestroyed) {
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                updateAudioBarUI(0, false, totalAyahs)
            }
        }
    }

    private fun playOrToggleAudio(startAyah: Int) {
        val meta = SurahData.byNumber(surah)
        if (QuranAudioPlayer.playingSurah() == surah && QuranAudioPlayer.playingAyah() == startAyah) {
            QuranAudioPlayer.togglePlayPause(this)
        } else {
            QuranAudioPlayer.playSurah(this, surah, startAyah, meta.ayahCount)
        }
    }

    private fun updateAudioBarUI(ayah: Int, playing: Boolean, totalAyahs: Int) {
        val meta = SurahData.byNumber(surah)
        if (ayah > 0) {
            audioBar.visibility = View.VISIBLE
            audioStatusSub.text = "QS. ${meta.latin} · Ayat $ayah dari $totalAyahs"
            btnAudioToggle.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
            btnPlaySurah.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
        } else {
            audioBar.visibility = View.GONE
            btnPlaySurah.setImageResource(R.drawable.ic_play)
        }
    }

    private fun load() {
        progress.visibility = View.VISIBLE
        errorBox.visibility = View.GONE
        val app = applicationContext
        val meta = SurahData.byNumber(surah)
        Bg.load({ QuranRepository.getSurah(app, surah) }) { res, err ->
            if (isFinishing || isDestroyed) return@load
            progress.visibility = View.GONE
            if (res == null || err != null) {
                errorBox.visibility = View.VISIBLE
                return@load
            }
            adapter.submit(res)
            loaded = true
            list.post { layoutManager.scrollToPositionWithOffset(adapter.positionOf(targetAyah), 0) }

            // Restore audio UI state if playing this surah
            if (QuranAudioPlayer.playingSurah() == surah && QuranAudioPlayer.isPlaying()) {
                val a = QuranAudioPlayer.playingAyah()
                adapter.updateAudioState(a, true)
                updateAudioBarUI(a, true, meta.ayahCount)
            }
        }
    }

    @Suppress("DEPRECATION")
    override fun finish() {
        super.finish()
        if (Build.VERSION.SDK_INT < 34) overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right)
    }

    override fun onDestroy() {
        if (QuranAudioPlayer.playingSurah() == surah) {
            QuranAudioPlayer.stop()
        }
        super.onDestroy()
    }

    override fun onPause() {
        super.onPause()
        if (loaded) {
            val pos = layoutManager.findFirstVisibleItemPosition()
            val ayah = adapter.ayahAt(if (pos < 0) 0 else pos) ?: adapter.ayahAt(pos + 1) ?: 1
            prefs.lastSurah = surah
            prefs.lastAyah = ayah
        }
    }

    companion object {
        private const val EXTRA_SURAH = "surah"
        private const val EXTRA_AYAH = "ayah"

        fun intent(ctx: Context, surah: Int, ayah: Int = 1): Intent =
            Intent(ctx, ReaderActivity::class.java)
                .putExtra(EXTRA_SURAH, surah)
                .putExtra(EXTRA_AYAH, ayah)
    }
}
