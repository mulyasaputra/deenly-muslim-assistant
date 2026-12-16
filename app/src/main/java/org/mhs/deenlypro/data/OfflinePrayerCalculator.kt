package org.mhs.deenlypro.data

import org.mhs.deenlypro.util.TimeUtil
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * Astronomical offline prayer times calculator fallback.
 * Uses exact solar declination and equation of time formulas (MABIMS / Kemenag / MWL / ISNA / Umm al-Qura).
 */
object OfflinePrayerCalculator {

    fun calculate(place: Place, dateStr: String, method: String, hanafi: Boolean): Map<Prayer, String> {
        val parts = dateStr.split("-")
        val year = parts[0].toInt()
        val month = parts[1].toInt()
        val day = parts[2].toInt()

        val tz = TimeZone.getTimeZone(TimeUtil.timeZoneId())
        val cal = Calendar.getInstance(tz)
        cal.set(year, month - 1, day, 12, 0, 0)
        val tzOffsetHours = tz.getOffset(cal.timeInMillis) / 3_600_000.0

        val (fajrAngle, ishaAngle, ishaMinAfterMaghrib) = when (method) {
            "MWL" -> Triple(18.0, 17.0, null)
            "ISNA" -> Triple(15.0, 15.0, null)
            "UmmAlQura" -> Triple(18.5, 0.0, 90)
            "Egypt" -> Triple(19.5, 17.5, null)
            else -> Triple(20.0, 18.0, null) // Kemenag / MABIMS / Singapore default
        }

        val jd = julianDate(year, month, day)
        val (decl, eqT) = solarPosition(jd)

        // Solar noon (Dhuhr)
        val dhuhr = 12.0 + tzOffsetHours - (place.lng / 15.0) - eqT + (2.0 / 60.0)

        // Fajr & Sunrise
        val fajrH = hourAngle(-fajrAngle, place.lat, decl)
        val fajr = dhuhr - fajrH

        val sunriseH = hourAngle(-0.833, place.lat, decl)
        val sunrise = dhuhr - sunriseH

        // Asr
        val k = if (hanafi) 2.0 else 1.0
        val asrAltDeg = Math.toDegrees(atan(1.0 / (k + tan(Math.toRadians(abs(place.lat - decl))))))
        val asrH = hourAngle(asrAltDeg, place.lat, decl)
        val asr = dhuhr + asrH

        // Maghrib
        val maghribH = hourAngle(-0.833, place.lat, decl)
        val maghrib = dhuhr + maghribH + (2.0 / 60.0)

        // Isha
        val isha = if (ishaMinAfterMaghrib != null) {
            maghrib + (ishaMinAfterMaghrib / 60.0)
        } else {
            val ishaH = hourAngle(-ishaAngle, place.lat, decl)
            dhuhr + ishaH
        }

        val map = HashMap<Prayer, String>()
        map[Prayer.FAJR] = formatTime(fajr)
        map[Prayer.SUNRISE] = formatTime(sunrise)
        map[Prayer.DHUHR] = formatTime(dhuhr)
        map[Prayer.ASR] = formatTime(asr)
        map[Prayer.MAGHRIB] = formatTime(maghrib)
        map[Prayer.ISHA] = formatTime(isha)
        return map
    }

    private fun julianDate(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2.0 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private fun solarPosition(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sin(Math.toRadians(g)) + 0.020 * sin(Math.toRadians(2 * g)))
        val e = 23.439 - 0.00000036 * d

        val ra = fixHour(Math.toDegrees(atan2(cos(Math.toRadians(e)) * sin(Math.toRadians(l)), cos(Math.toRadians(l)))) / 15.0)
        val eqT = (q / 15.0) - ra
        val decl = Math.toDegrees(asin(sin(Math.toRadians(e)) * sin(Math.toRadians(l))))

        return Pair(decl, eqT)
    }

    private fun hourAngle(altitudeDeg: Double, lat: Double, decl: Double): Double {
        val latRad = Math.toRadians(lat)
        val declRad = Math.toRadians(decl)
        val altRad = Math.toRadians(altitudeDeg)

        var cosH = (sin(altRad) - sin(latRad) * sin(declRad)) / (cos(latRad) * cos(declRad))
        cosH = cosH.coerceIn(-1.0, 1.0)
        return Math.toDegrees(acos(cosH)) / 15.0
    }

    private fun fixAngle(deg: Double): Double {
        var a = deg % 360.0
        if (a < 0) a += 360.0
        return a
    }

    private fun fixHour(h: Double): Double {
        var a = h % 24.0
        if (a < 0) a += 24.0
        return a
    }

    private fun formatTime(hours: Double): String {
        var totalMinutes = (fixHour(hours) * 60).toInt()
        var h = (totalMinutes / 60) % 24
        var m = totalMinutes % 60
        return String.format(Locale.US, "%02d:%02d", h, m)
    }
}
