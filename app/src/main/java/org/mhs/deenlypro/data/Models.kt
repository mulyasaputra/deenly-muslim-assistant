package org.mhs.deenlypro.data

import androidx.annotation.StringRes
import org.mhs.deenlypro.R
import org.mhs.deenlypro.util.TimeUtil

enum class Prayer(val key: String, @param:StringRes val label: Int, val aladhanKey: String) {
    FAJR("fajr", R.string.prayer_fajr, "Fajr"),
    SUNRISE("sunrise", R.string.prayer_sunrise, "Sunrise"),
    DHUHR("dhuhr", R.string.prayer_dhuhr, "Dhuhr"),
    ASR("asr", R.string.prayer_asr, "Asr"),
    MAGHRIB("maghrib", R.string.prayer_maghrib, "Maghrib"),
    ISHA("isha", R.string.prayer_isha, "Isha");

    companion object {
        /** The five obligatory prayers (no sunrise). */
        val main: List<Prayer> = listOf(FAJR, DHUHR, ASR, MAGHRIB, ISHA)
    }
}

data class Place(val name: String, val lat: Double, val lng: Double)

/** Prayer times of a single day, stored as "HH:mm" strings in the device time zone. */
data class DayTimes(val date: String, val sig: String, val hm: Map<Prayer, String>) {
    fun millis(p: Prayer): Long = TimeUtil.toMillis(date, hm.getValue(p))
    fun clock(p: Prayer): String = hm.getValue(p)
}

data class NextPrayer(val prayer: Prayer, val atMillis: Long)

data class HijriDate(val year: Int, val month: Int, val day: Int, val daysInMonth: Int)

data class IslamicEvent(val month: Int, val day: Int, val name: String)

data class Ayah(val number: Int, val arabic: String, val translit: String, val translation: String)

data class Dua(
    val id: Int,
    val category: String,
    val title: String,
    val arabic: String,
    val translit: String,
    val translation: String,
    val source: String,
    val repeat: Int
)

data class SurahMeta(
    val number: Int,
    val latin: String,
    val arabic: String,
    val ayahCount: Int,
    val medinan: Boolean
)
