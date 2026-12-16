package org.mhs.deenlypro.util

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import java.util.Locale

object QuranAudioPlayer {

    private var mediaPlayer: MediaPlayer? = null
    private var currentSurah = 0
    private var currentAyah = 0
    private var totalAyahs = 0
    private var activePlaying = false

    var onAyahChange: ((surah: Int, ayah: Int) -> Unit)? = null
    var onStateChange: ((isPlaying: Boolean) -> Unit)? = null
    var onError: ((message: String) -> Unit)? = null

    fun playSurah(ctx: Context, surah: Int, startAyah: Int, totalAyahCount: Int) {
        currentSurah = surah
        currentAyah = startAyah.coerceIn(1, totalAyahCount)
        totalAyahs = totalAyahCount
        playCurrentAyah(ctx)
    }

    private fun playCurrentAyah(ctx: Context) {
        stop()
        val url = audioUrl(currentSurah, currentAyah)
        try {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(url)
                setOnPreparedListener { mp ->
                    mp.start()
                    activePlaying = true
                    onStateChange?.invoke(true)
                    onAyahChange?.invoke(currentSurah, currentAyah)
                }
                setOnCompletionListener {
                    if (currentAyah < totalAyahs) {
                        currentAyah++
                        playCurrentAyah(ctx)
                    } else {
                        stop()
                    }
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    onError?.invoke("Gagal memuat audio murottal")
                    true
                }
                prepareAsync()
            }
        } catch (e: Exception) {
            stop()
            onError?.invoke("Gagal memuat audio: ${e.message}")
        }
    }

    fun togglePlayPause(ctx: Context) {
        val mp = mediaPlayer
        if (mp != null) {
            if (mp.isPlaying) {
                mp.pause()
                activePlaying = false
                onStateChange?.invoke(false)
            } else {
                mp.start()
                activePlaying = true
                onStateChange?.invoke(true)
            }
        } else if (currentSurah > 0 && currentAyah > 0) {
            playCurrentAyah(ctx)
        }
    }

    fun nextAyah(ctx: Context) {
        if (currentSurah > 0 && currentAyah < totalAyahs) {
            currentAyah++
            playCurrentAyah(ctx)
        }
    }

    fun prevAyah(ctx: Context) {
        if (currentSurah > 0 && currentAyah > 1) {
            currentAyah--
            playCurrentAyah(ctx)
        }
    }

    fun stop() {
        try {
            mediaPlayer?.apply {
                if (isPlaying) stop()
                release()
            }
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
            activePlaying = false
            onStateChange?.invoke(false)
        }
    }

    fun isPlaying(): Boolean = activePlaying

    fun playingAyah(): Int = currentAyah

    fun playingSurah(): Int = currentSurah

    private fun audioUrl(surah: Int, ayah: Int): String {
        val s = String.format(Locale.US, "%03d", surah)
        val a = String.format(Locale.US, "%03d", ayah)
        return "https://everyayah.com/data/Alafasy_128kbps/$s$a.mp3"
    }
}
