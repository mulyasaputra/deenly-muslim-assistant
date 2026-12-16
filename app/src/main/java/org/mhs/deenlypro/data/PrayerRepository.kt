package org.mhs.deenlypro.data

import android.content.Context
import org.json.JSONObject
import org.mhs.deenlypro.R
import org.mhs.deenlypro.util.Http
import org.mhs.deenlypro.util.JsonUtil
import org.mhs.deenlypro.util.TimeUtil
import java.net.URLEncoder
import java.util.Locale

/**
 * Prayer times. Primary source: UmmahAPI. Fallback: Aladhan API (free, no key).
 * Every day is cached on disk, keyed by date + a signature of location/method/madhab/time zone.
 */
object PrayerRepository {

    fun signature(ctx: Context, place: Place): String {
        val p = Prefs(ctx)
        return String.format(
            Locale.US, "%.2f,%.2f|%s|%s|%s",
            place.lat, place.lng, p.method, if (p.hanafi) "H" else "S", TimeUtil.timeZoneId()
        )
    }

    /** Cached day only (no network). Null if missing or computed for other settings. */
    fun cachedDay(ctx: Context, place: Place, date: String): DayTimes? {
        val sig = signature(ctx, place)
        val text = FileCache.read(ctx, "pt_$date.json") ?: return null
        return try {
            val o = JSONObject(text)
            if (o.optString("sig") != sig) return null
            val map = HashMap<Prayer, String>()
            for (p in Prayer.values()) map[p] = o.getString(p.key)
            DayTimes(date, sig, map)
        } catch (_: Exception) {
            null
        }
    }

    /** Blocking. Throws if neither the cache nor any provider can supply the day. */
    fun getDay(ctx: Context, place: Place, date: String): DayTimes {
        cachedDay(ctx, place, date)?.let { return it }
        val prefs = Prefs(ctx)
        val hm: Map<Prayer, String> = try {
            fetchUmmah(place, date, prefs.method, prefs.hanafi)
        } catch (_: Exception) {
            try {
                fetchAladhan(ctx, place, date, prefs.method, prefs.hanafi)
            } catch (_: Exception) {
                OfflinePrayerCalculator.calculate(place, date, prefs.method, prefs.hanafi)
            }
        }
        val day = DayTimes(date, signature(ctx, place), hm)
        store(ctx, day)
        prune(ctx)
        return day
    }

    private fun store(ctx: Context, day: DayTimes) {
        val o = JSONObject()
        o.put("sig", day.sig)
        for (p in Prayer.values()) o.put(p.key, day.hm.getValue(p))
        FileCache.write(ctx, "pt_${day.date}.json", o.toString())
    }

    private fun prune(ctx: Context) {
        val cutoff = TimeUtil.dateString(-3)
        for (name in FileCache.listNames(ctx, "pt_")) {
            val date = name.removePrefix("pt_").removeSuffix(".json")
            if (date < cutoff) FileCache.delete(ctx, name)
        }
    }

    private fun normalizeHm(raw: String): String {
        val m = Regex("(\\d{1,2}):(\\d{2})").find(raw) ?: throw IllegalStateException("Bad time: $raw")
        return String.format(Locale.US, "%02d:%02d", m.groupValues[1].toInt(), m.groupValues[2].toInt())
    }

    private fun fetchUmmah(place: Place, date: String, method: String, hanafi: Boolean): Map<Prayer, String> {
        val sb = StringBuilder(Http.UMMAH).append("/api/prayer-times")
        sb.append("?lat=").append(place.lat).append("&lng=").append(place.lng)
        sb.append("&date=").append(date)
        sb.append("&method=").append(URLEncoder.encode(method, "UTF-8"))
        sb.append("&madhab=").append(if (hanafi) "Hanafi" else "Shafi")
        sb.append("&timezone=").append(URLEncoder.encode(TimeUtil.timeZoneId(), "UTF-8"))
        if (Math.abs(place.lat) > 48.0) sb.append("&highLatitudeRule=recommended")
        val data = JsonUtil.ummahData(Http.getJson(sb.toString()))
        val times = data.getJSONObject("prayer_times")
        val out = HashMap<Prayer, String>()
        for (p in Prayer.values()) out[p] = normalizeHm(times.getString(p.key))
        return out
    }

    private fun fetchAladhan(ctx: Context, place: Place, date: String, method: String, hanafi: Boolean): Map<Prayer, String> {
        val d = date.split("-")
        val keys = ctx.resources.getStringArray(R.array.method_keys)
        val ids = ctx.resources.getIntArray(R.array.method_aladhan_ids)
        val idx = keys.indexOf(method).let { if (it < 0) 0 else it }
        val sb = StringBuilder(Http.ALADHAN).append("/v1/timings/").append(d[2]).append('-').append(d[1]).append('-').append(d[0])
        sb.append("?latitude=").append(place.lat).append("&longitude=").append(place.lng)
        sb.append("&method=").append(ids[idx])
        sb.append("&school=").append(if (hanafi) 1 else 0)
        sb.append("&timezonestring=").append(URLEncoder.encode(TimeUtil.timeZoneId(), "UTF-8"))
        val root = Http.getJson(sb.toString())
        val timings = root.getJSONObject("data").getJSONObject("timings")
        val out = HashMap<Prayer, String>()
        for (p in Prayer.values()) out[p] = normalizeHm(timings.getString(p.aladhanKey))
        return out
    }

    /**
     * Blocking. Downloads any missing day among the next [days] days (sequentially, stopping at the
     * first failure) so the app and its reminders keep working offline for up to a month.
     * @return how many days were fetched from the network.
     */
    fun prefetch(ctx: Context, place: Place, days: Int = 30): Int {
        var fetched = 0
        for (offset in 0 until days) {
            val date = TimeUtil.dateString(offset)
            if (cachedDay(ctx, place, date) != null) continue
            try {
                getDay(ctx, place, date)
                fetched++
            } catch (_: Exception) {
                break
            }
        }
        return fetched
    }

    /** First upcoming obligatory prayer after [now]; falls back to tomorrow's Fajr. */
    fun nextPrayer(today: DayTimes, tomorrow: DayTimes?, now: Long): NextPrayer? {
        for (p in Prayer.main) {
            val t = today.millis(p)
            if (t > now) return NextPrayer(p, t)
        }
        return tomorrow?.let { NextPrayer(Prayer.FAJR, it.millis(Prayer.FAJR)) }
    }
}
