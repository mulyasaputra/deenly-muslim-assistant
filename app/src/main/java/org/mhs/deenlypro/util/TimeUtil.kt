package org.mhs.deenlypro.util

import android.content.Context
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import org.mhs.deenlypro.data.Prefs
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

object TimeUtil {
    private val ID = Locale("id", "ID")

    fun dateString(offsetDays: Int = 0, from: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = from
        cal.add(Calendar.DAY_OF_YEAR, offsetDays)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    /** Epoch millis for "yyyy-MM-dd" + "HH:mm" in the device time zone. */
    fun toMillis(date: String, hm: String): Long {
        val d = date.split("-")
        val t = hm.split(":")
        val cal = Calendar.getInstance()
        cal.clear()
        cal.set(d[0].toInt(), d[1].toInt() - 1, d[2].toInt(), t[0].toInt(), t[1].toInt(), 0)
        return cal.timeInMillis
    }

    fun clock(millis: Long): String =
        SimpleDateFormat("HH:mm", Locale.US).format(millis)

    /** Formats a 24-hour "HH:mm" string for display according to the user's time-format setting. */
    fun display(ctx: Context, hm: String): String {
        if (Prefs(ctx).use24h()) return hm
        val parts = hm.split(":")
        val h = parts[0].toInt()
        val m = parts[1].toInt()
        val suffix = if (h < 12) "AM" else "PM"
        val h12 = if (h % 12 == 0) 12 else h % 12
        return String.format(Locale.US, "%d:%02d %s", h12, m, suffix)
    }

    /** Like [display], but the AM/PM suffix is rendered smaller (for large clock text). */
    fun styled(ctx: Context, hm: String): CharSequence {
        val text = display(ctx, hm)
        val space = text.indexOf(' ')
        if (space < 0) return text
        val s = SpannableString(text)
        s.setSpan(RelativeSizeSpan(0.4f), space, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return s
    }

    fun longDate(millis: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("EEEE, d MMMM yyyy", ID).format(millis)

    fun shortMonthYear(millis: Long): String =
        SimpleDateFormat("MMM yyyy", ID).format(millis)

    fun startOfDay(millis: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun daysBetween(fromMillis: Long, toMillis: Long): Int {
        val a = startOfDay(fromMillis)
        val b = startOfDay(toMillis)
        return Math.round((b - a) / 86_400_000.0).toInt()
    }

    fun timeZoneId(): String = TimeZone.getDefault().id
}
