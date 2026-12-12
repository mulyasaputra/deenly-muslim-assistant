package org.mhs.deenlypro.data

import android.content.Context
import android.icu.util.Calendar as IcuCalendar
import android.icu.util.IslamicCalendar
import org.json.JSONArray
import org.json.JSONObject
import org.mhs.deenlypro.R
import org.mhs.deenlypro.util.Http
import org.mhs.deenlypro.util.JsonUtil
import org.mhs.deenlypro.util.TimeUtil
import java.net.URLEncoder

/** Offline Hijri math (Umm al-Qura via ICU) + UmmahAPI for today's date and events. */
object Hijri {
    private fun newCal(): IslamicCalendar {
        val c = IslamicCalendar()
        c.calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
        return c
    }

    fun fromMillis(ms: Long): HijriDate {
        val c = newCal()
        c.timeInMillis = ms
        return HijriDate(
            c.get(IcuCalendar.YEAR),
            c.get(IcuCalendar.MONTH) + 1,
            c.get(IcuCalendar.DAY_OF_MONTH),
            c.getActualMaximum(IcuCalendar.DAY_OF_MONTH)
        )
    }

    fun toMillis(year: Int, month: Int, day: Int): Long {
        val c = newCal()
        c.clear()
        c.set(IcuCalendar.YEAR, year)
        c.set(IcuCalendar.MONTH, month - 1)
        c.set(IcuCalendar.DAY_OF_MONTH, day)
        return c.timeInMillis
    }

    fun daysInMonth(year: Int, month: Int): Int {
        val c = newCal()
        c.clear()
        c.set(IcuCalendar.YEAR, year)
        c.set(IcuCalendar.MONTH, month - 1)
        c.set(IcuCalendar.DAY_OF_MONTH, 1)
        return c.getActualMaximum(IcuCalendar.DAY_OF_MONTH)
    }

    fun monthName(ctx: Context, month: Int): String =
        ctx.resources.getStringArray(R.array.hijri_months)[(month - 1).coerceIn(0, 11)]

    fun format(ctx: Context, d: HijriDate): String = "${d.day} ${monthName(ctx, d.month)} ${d.year} H"

    /**
     * Blocking. Today's Hijri date according to UmmahAPI (Umm al-Qura), in the device time zone.
     * Cached per calendar day, so the network is hit at most once a day.
     */
    fun todayFromApi(ctx: Context): HijriDate {
        val date = TimeUtil.dateString(0)
        val name = "hijri_$date.json"
        FileCache.read(ctx, name)?.let { text ->
            try {
                val o = JSONObject(text)
                return HijriDate(o.getInt("y"), o.getInt("m"), o.getInt("d"), o.optInt("n", 30))
            } catch (_: Exception) {
                // fall through and refetch
            }
        }
        val url = Http.UMMAH + "/api/today-hijri?timezone=" + URLEncoder.encode(TimeUtil.timeZoneId(), "UTF-8")
        val h = JsonUtil.ummahData(Http.getJson(url)).getJSONObject("hijri")
        val result = HijriDate(h.getInt("year"), h.getInt("month"), h.getInt("day"), h.optInt("days_in_month", 30))
        val o = JSONObject()
        o.put("y", result.year).put("m", result.month).put("d", result.day).put("n", result.daysInMonth)
        FileCache.write(ctx, name, o.toString())
        val cutoff = TimeUtil.dateString(-3)
        for (old in FileCache.listNames(ctx, "hijri_")) {
            if (old.removePrefix("hijri_").removeSuffix(".json") < cutoff) FileCache.delete(ctx, old)
        }
        return result
    }
}

data class UpcomingEvent(val event: IslamicEvent, val atMillis: Long, val hijriYear: Int, val daysAway: Int)

object EventsRepository {
    private const val FILE = "islamic_events.json"
    private const val MAX_AGE = 30L * 24 * 3600 * 1000

    private val fallback = listOf(
        IslamicEvent(1, 1, "Islamic New Year"),
        IslamicEvent(1, 10, "Day of Ashura"),
        IslamicEvent(3, 12, "Mawlid an-Nabi"),
        IslamicEvent(7, 27, "Isra and Mi'raj"),
        IslamicEvent(8, 15, "Mid-Sha'ban"),
        IslamicEvent(9, 1, "Start of Ramadan"),
        IslamicEvent(9, 21, "Laylat al-Qadr window begins"),
        IslamicEvent(10, 1, "Eid al-Fitr"),
        IslamicEvent(12, 8, "Hajj begins"),
        IslamicEvent(12, 9, "Day of Arafah"),
        IslamicEvent(12, 10, "Eid al-Adha")
    )

    /** Blocking. Fresh cache -> UmmahAPI -> stale cache -> built-in list. */
    fun load(ctx: Context): List<IslamicEvent> {
        val cached = FileCache.read(ctx, FILE)?.let { parse(it) }
        if (cached != null && FileCache.ageMillis(ctx, FILE) < MAX_AGE) return cached
        try {
            val data = JsonUtil.ummahData(Http.getJson(Http.UMMAH + "/api/islamic-events"))
            val arr = data.getJSONArray("events")
            val list = parseArray(arr)
            if (list.isNotEmpty()) {
                FileCache.write(ctx, FILE, arr.toString())
                return list
            }
        } catch (_: Exception) {
            // fall through
        }
        return cached ?: fallback
    }

    private fun parse(text: String): List<IslamicEvent>? = try {
        parseArray(JSONArray(text))
    } catch (_: Exception) {
        null
    }

    private fun parseArray(arr: JSONArray): List<IslamicEvent> {
        val out = ArrayList<IslamicEvent>()
        for (i in 0 until arr.length()) {
            val o: JSONObject = arr.getJSONObject(i)
            out.add(IslamicEvent(o.getInt("month"), o.getInt("day"), o.optString("name")))
        }
        return out
    }

    fun localName(ctx: Context, e: IslamicEvent): String {
        val keys = ctx.resources.getStringArray(R.array.event_keys)
        val names = ctx.resources.getStringArray(R.array.event_names)
        val idx = keys.indexOf("${e.month}-${e.day}")
        return if (idx >= 0) names[idx] else e.name
    }

    fun upcoming(events: List<IslamicEvent>, now: Long, limit: Int): List<UpcomingEvent> {
        val today = Hijri.fromMillis(now)
        val startToday = TimeUtil.startOfDay(now)
        val result = ArrayList<UpcomingEvent>()
        for (e in events) {
            for (y in today.year..today.year + 1) {
                val ms = Hijri.toMillis(y, e.month, e.day)
                if (ms >= startToday) {
                    result.add(UpcomingEvent(e, ms, y, TimeUtil.daysBetween(now, ms)))
                    break
                }
            }
        }
        result.sortBy { it.atMillis }
        return result.take(limit)
    }
}
