package org.mhs.deenlypro.data

import androidx.annotation.StringRes
import org.mhs.deenlypro.R

/**
 * Everything that can be ticked in the prayer tracker. [bit] is the position in the stored day mask:
 * bits 0..4 are the five obligatory prayers (unchanged, so old records stay valid); new items use higher bits.
 */
enum class TrackItem(
    val key: String,
    @param:StringRes val label: Int,
    @param:StringRes val note: Int,
    val wajib: Boolean,
    val bit: Int,
    /** Prayer whose time is shown (and whose start time gates ticking today), if any. */
    val prayer: Prayer?,
    val fridayOnly: Boolean = false
) {
    FAJR("fajr", R.string.prayer_fajr, 0, true, 0, Prayer.FAJR),
    DHUHR("dhuhr", R.string.prayer_dhuhr, 0, true, 1, Prayer.DHUHR),
    ASR("asr", R.string.prayer_asr, 0, true, 2, Prayer.ASR),
    MAGHRIB("maghrib", R.string.prayer_maghrib, 0, true, 3, Prayer.MAGHRIB),
    ISHA("isha", R.string.prayer_isha, 0, true, 4, Prayer.ISHA),
    JUMAT("jumat", R.string.track_jumat, R.string.track_note_jumat, true, 5, Prayer.DHUHR, true),

    TAHAJUD("tahajud", R.string.track_tahajud, R.string.track_note_tahajud, false, 6, null),
    WITIR("witir", R.string.track_witir, R.string.track_note_witir, false, 7, null),
    QABLIYAH_SUBUH("qabliyah_subuh", R.string.track_qabliyah_subuh, R.string.track_note_qabliyah_subuh, false, 8, null),
    DUHA("duha", R.string.track_duha, R.string.track_note_duha, false, 9, null),
    QABLIYAH_DZUHUR("qabliyah_dzuhur", R.string.track_qabliyah_dzuhur, R.string.track_note_qabliyah_dzuhur, false, 10, null),
    BAKDIYAH_DZUHUR("bakdiyah_dzuhur", R.string.track_bakdiyah_dzuhur, R.string.track_note_bakdiyah_dzuhur, false, 11, null),
    BAKDIYAH_MAGHRIB("bakdiyah_maghrib", R.string.track_bakdiyah_maghrib, R.string.track_note_bakdiyah_maghrib, false, 12, null),
    BAKDIYAH_ISYA("bakdiyah_isya", R.string.track_bakdiyah_isya, R.string.track_note_bakdiyah_isya, false, 13, null),
    TAUBAT("taubat", R.string.track_taubat, R.string.track_note_taubat, false, 14, null);

    /** Only the five obligatory prayers can be made up (qadha); Jumat and sunnah prayers cannot. */
    val canQadha: Boolean get() = wajib && !fridayOnly
}
