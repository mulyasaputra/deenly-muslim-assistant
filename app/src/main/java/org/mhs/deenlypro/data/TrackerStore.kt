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

    private fun qKey(date: String) = "q_$date"

    fun mask(date: String): Int = sp.getInt(key(date), 0)

    /** Bits of obligatory prayers that were done as qadha (made up). Always a subset of [mask]. */
    private fun qadhaMask(date: String): Int = sp.getInt(qKey(date), 0)

    private fun putQadhaMask(date: String, m: Int) {
        if (m == 0) sp.edit().remove(qKey(date)).apply() else sp.edit().putInt(qKey(date), m).apply()
    }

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

    /** Done, and done as qadha (gold tick). */
    fun isQadha(date: String, item: TrackItem): Boolean =
        item.canQadha && isDone(date, item) && qadhaMask(date) and (1 shl item.bit) != 0

    /**
     * Plain tap: ticks as done on time (green), or clears the item whatever it was
     * (a qadha mark is cleared with it).
     * @return true if the item is marked as done after the toggle.
     */
    fun toggle(date: String, item: TrackItem): Boolean {
        val m = mask(date) xor (1 shl item.bit)
        if (m == 0) sp.edit().remove(key(date)).apply() else sp.edit().putInt(key(date), m).apply()
        putQadhaMask(date, qadhaMask(date) and (1 shl item.bit).inv())
        return m and (1 shl item.bit) != 0
    }

    /**
     * Long press: not done -> done as qadha; done on time -> switched to qadha; qadha -> back to on time.
     * Ignored for items that cannot be made up.
     * @return true if the item is qadha after the call.
     */
    fun toggleQadha(date: String, item: TrackItem): Boolean {
        if (!item.canQadha) return false
        val bit = 1 shl item.bit
        val nowQadha = isQadha(date, item)
        sp.edit().putInt(key(date), mask(date) or bit).apply()
        putQadhaMask(date, if (nowQadha) qadhaMask(date) and bit.inv() else qadhaMask(date) or bit)
        return !nowQadha
    }

    /** All obligatory prayers are done and at least one of them was made up (qadha). */
    fun wajibCompleteWithQadha(date: String): Boolean {
        if (!wajibComplete(date)) return false
        val jumatStands = prefs.showJumat && isFriday(date) && isDone(date, TrackItem.JUMAT)
        return listOf(TrackItem.FAJR, TrackItem.ASR, TrackItem.MAGHRIB, TrackItem.ISHA).any { isQadha(date, it) } ||
            (!jumatStands && isQadha(date, TrackItem.DHUHR))
    }

    /**
     * Status of the five obligatory prayers (Subuh, Dzuhur, Asar, Maghrib, Isya) on [date]:
     * 0 = not done, 1 = done on time, 2 = done as qadha. On Fridays a ticked Jumat stands in for Dzuhur.
     */
    fun wajibStatus(date: String): IntArray {
        val order = listOf(TrackItem.FAJR, TrackItem.DHUHR, TrackItem.ASR, TrackItem.MAGHRIB, TrackItem.ISHA)
        val out = IntArray(order.size)
        for ((i, item) in order.withIndex()) {
            out[i] = when {
                isQadha(date, item) -> 2
                isDone(date, item) -> 1
                item == TrackItem.DHUHR && prefs.showJumat && isFriday(date) && isDone(date, TrackItem.JUMAT) -> 1
                else -> 0
            }
        }
        return out
    }

    /** Earliest day that has anything ticked, "yyyy-MM-dd", or null when nothing was ever recorded. */
    fun firstRecordedDate(): String? =
        sp.all.entries
            .filter { it.key.startsWith("d_") && (it.value as? Int ?: 0) != 0 }
            .minOfOrNull { it.key.removePrefix("d_") }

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
