package org.mhs.deenlypro.data

import android.content.Context
import org.mhs.deenlypro.util.TimeUtil
import java.util.Calendar

/**
 * Daily prayer log (obligatory + sunnah), kept on the device only.
 * Counting rules:
 *  - progress, week/month percentages: all prayers that apply to that day, wajib and sunnah together;
 *  - streak / best streak: days on which every obligatory prayer was done
 *    (on Fridays "Jumat" may stand in for Dzuhur).
 */
class TrackerStore(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("deenly_tracker", Context.MODE_PRIVATE)
    private val prefs = Prefs(context)

    private fun key(date: String) = "d_$date"

    fun mask(date: String): Int = sp.getInt(key(date), 0)

    private fun isFriday(date: String): Boolean {
        val c = Calendar.getInstance()
        c.timeInMillis = TimeUtil.toMillis(date, "12:00")
        return c.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
    }

    /** Items shown for [date] in the wajib (true) or sunnah (false) card. Jumat only appears on Fridays. */
    fun items(date: String, wajib: Boolean): List<TrackItem> {
        val friday = isFriday(date)
        if (!wajib && !prefs.showSunnah) return emptyList()
        return TrackItem.values().filter { it.wajib == wajib && (!it.fridayOnly || (friday && prefs.showJumat)) }
    }

    fun isDone(date: String, item: TrackItem): Boolean = mask(date) and (1 shl item.bit) != 0

    /** @return true if the item is marked as done after the toggle. */
    fun toggle(date: String, item: TrackItem): Boolean {
        val m = mask(date) xor (1 shl item.bit)
        if (m == 0) sp.edit().remove(key(date)).apply() else sp.edit().putInt(key(date), m).apply()
        return m and (1 shl item.bit) != 0
    }

    fun doneCount(date: String, wajib: Boolean? = null): Int = applicable(date, wajib).count { isDone(date, it) }

    fun totalCount(date: String, wajib: Boolean? = null): Int = applicable(date, wajib).size

    private fun applicable(date: String, wajib: Boolean?): List<TrackItem> = when (wajib) {
        true -> items(date, true)
        false -> items(date, false)
        null -> items(date, true) + items(date, false)
    }

    fun wajibComplete(date: String): Boolean {
        val dhuhrSlot = isDone(date, TrackItem.DHUHR) || (prefs.showJumat && isFriday(date) && isDone(date, TrackItem.JUMAT))
        return isDone(date, TrackItem.FAJR) && isDone(date, TrackItem.ASR) &&
            isDone(date, TrackItem.MAGHRIB) && isDone(date, TrackItem.ISHA) && dhuhrSlot
    }

    /** Consecutive days with every obligatory prayer done; today never breaks the run while it is incomplete. */
    fun streak(): Int {
        var offset = if (wajibComplete(TimeUtil.dateString(0))) 0 else 1
        var n = 0
        while (offset < 3650 && wajibComplete(TimeUtil.dateString(-offset))) {
            n++
            offset++
        }
        return n
    }

    fun bestStreak(): Int {
        val full = sp.all.keys.filter { it.startsWith("d_") }
            .map { it.removePrefix("d_") }
            .filter { wajibComplete(it) }
            .sorted()
        var best = 0
        var run = 0
        var prev: Long = -1
        for (d in full) {
            val ms = TimeUtil.toMillis(d, "12:00")
            run = if (prev >= 0 && TimeUtil.daysBetween(prev, ms) == 1) run + 1 else 1
            if (run > best) best = run
            prev = ms
        }
        return best
    }

    /** Percentage of all applicable prayers (wajib + sunnah) done over [days] days ending today. */
    fun percentLast(days: Int): Int {
        var done = 0
        var total = 0
        for (i in 0 until days) {
            val d = TimeUtil.dateString(-i)
            done += doneCount(d)
            total += totalCount(d)
        }
        return if (total == 0) 0 else Math.round(done * 100f / total)
    }
}
