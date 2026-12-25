package org.mhs.deenlypro.data

import android.content.Context
import android.content.SharedPreferences

class Prefs(context: Context) {
    private val appContext: Context = context.applicationContext
    private val sp: SharedPreferences =
        appContext.getSharedPreferences("deenly_prefs", Context.MODE_PRIVATE)

    /** 0 = follow system, 1 = 24-hour, 2 = 12-hour (AM/PM) */
    var timeFormat: Int
        get() = sp.getInt("time_format", 0)
        set(v) = sp.edit().putInt("time_format", v).apply()

    fun use24h(): Boolean = when (timeFormat) {
        1 -> true
        2 -> false
        else -> android.text.format.DateFormat.is24HourFormat(appContext)
    }

    // --- Location
    var autoLocation: Boolean
        get() = sp.getBoolean("auto_location", true)
        set(v) = sp.edit().putBoolean("auto_location", v).apply()

    var cityName: String?
        get() = sp.getString("city_name", null)
        set(v) = sp.edit().putString("city_name", v).apply()

    var cityLat: Float
        get() = sp.getFloat("city_lat", Float.NaN)
        set(v) = sp.edit().putFloat("city_lat", v).apply()

    var cityLng: Float
        get() = sp.getFloat("city_lng", Float.NaN)
        set(v) = sp.edit().putFloat("city_lng", v).apply()

    fun savedPlace(): Place? {
        val name = cityName ?: return null
        val lat = cityLat
        val lng = cityLng
        if (lat.isNaN() || lng.isNaN()) return null
        return Place(name, lat.toDouble(), lng.toDouble())
    }

    fun saveCity(place: Place) {
        sp.edit()
            .putString("city_name", place.name)
            .putFloat("city_lat", place.lat.toFloat())
            .putFloat("city_lng", place.lng.toFloat())
            .apply()
    }

    /** Last position obtained from the device (kept so we stay stable while offline). */
    fun lastAutoPlace(): Place? {
        val name = sp.getString("auto_name", null) ?: return null
        val lat = sp.getFloat("auto_lat", Float.NaN)
        val lng = sp.getFloat("auto_lng", Float.NaN)
        if (lat.isNaN() || lng.isNaN()) return null
        return Place(name, lat.toDouble(), lng.toDouble())
    }

    fun saveAutoPlace(place: Place) {
        sp.edit()
            .putString("auto_name", place.name)
            .putFloat("auto_lat", place.lat.toFloat())
            .putFloat("auto_lng", place.lng.toFloat())
            .apply()
    }

    // --- Calculation
    var method: String
        get() = sp.getString("method", "Singapore") ?: "Singapore"
        set(v) = sp.edit().putString("method", v).apply()

    var hanafi: Boolean
        get() = sp.getBoolean("hanafi", false)
        set(v) = sp.edit().putBoolean("hanafi", v).apply()

    // --- Reminders
    var notificationsEnabled: Boolean
        get() = sp.getBoolean("notif_enabled", true)
        set(v) = sp.edit().putBoolean("notif_enabled", v).apply()

    var preMinutes: Int
        get() = sp.getInt("pre_minutes", 10)
        set(v) = sp.edit().putInt("pre_minutes", v).apply()

    /** Full-screen, alarm-style reminder when an obligatory prayer time begins. */
    var fullScreenAlarm: Boolean
        get() = sp.getBoolean("full_screen_alarm", true)
        set(v) = sp.edit().putBoolean("full_screen_alarm", v).apply()

    /** One short vibration when the full-screen reminder appears (the reminder itself is silent). */
    var alarmVibrate: Boolean
        get() = sp.getBoolean("alarm_vibrate", true)
        set(v) = sp.edit().putBoolean("alarm_vibrate", v).apply()

    /** Sound when the prayer time begins. Off by default: the reminder is silent unless the user turns this on. */
    var alarmAudio: Boolean
        get() = sp.getBoolean("alarm_audio", false)
        set(v) = sp.edit().putBoolean("alarm_audio", v).apply()

    // Alarm sound, chosen separately for Subuh (its adzan differs) and for the other prayers.
    private fun soundKey(name: String, fajr: Boolean) = if (fajr) "${name}_fajr" else name

    /** 0 = the phone's own alarm sound (default), 1 = adzan bundled with the app, 2 = an audio file picked by the user. */
    fun alarmSoundMode(fajr: Boolean): Int = sp.getInt(soundKey("alarm_sound_mode", fajr), 0)

    fun alarmSoundUri(fajr: Boolean): String? = sp.getString(soundKey("alarm_sound_uri", fajr), null)

    fun alarmSoundName(fajr: Boolean): String? = sp.getString(soundKey("alarm_sound_name", fajr), null)

    fun setAlarmSoundMode(fajr: Boolean, mode: Int) =
        sp.edit().putInt(soundKey("alarm_sound_mode", fajr), mode).apply()

    /** Stores a picked audio file and selects it. */
    fun setAlarmSoundFile(fajr: Boolean, uri: String, name: String?) =
        sp.edit()
            .putString(soundKey("alarm_sound_uri", fajr), uri)
            .putString(soundKey("alarm_sound_name", fajr), name)
            .putInt(soundKey("alarm_sound_mode", fajr), 2)
            .apply()

    /** The permission guide for the full-screen reminder has been shown once. */
    var alarmSetupShown: Boolean
        get() = sp.getBoolean("alarm_setup_shown", false)
        set(v) = sp.edit().putBoolean("alarm_setup_shown", v).apply()

    /** Set when an alarm could not start the full-screen reminder (missing permission); shows the guide again. */
    var alarmDegraded: Boolean
        get() = sp.getBoolean("alarm_degraded", false)
        set(v) = sp.edit().putBoolean("alarm_degraded", v).apply()

    fun reminderEnabled(p: Prayer): Boolean =
        sp.getBoolean("rem_" + p.key, p != Prayer.SUNRISE)

    fun setReminderEnabled(p: Prayer, on: Boolean) {
        sp.edit().putBoolean("rem_" + p.key, on).apply()
    }

    // --- Display
    /** 0 = follow system, 1 = light, 2 = dark */
    var theme: Int
        get() = sp.getInt("theme", 0)
        set(v) = sp.edit().putInt("theme", v).apply()

    /** 0 = small, 1 = medium, 2 = large */
    var arabicSize: Int
        get() = sp.getInt("arabic_size", 1)
        set(v) = sp.edit().putInt("arabic_size", v).apply()

    var tajweedColoring: Boolean
        get() = sp.getBoolean("tajweed_coloring", true)
        set(v) = sp.edit().putBoolean("tajweed_coloring", v).apply()

    /** 0 = Ikuti Aplikasi, 1 = Hijau Tua, 2 = Gelap, 3 = Terang, 4 = Emas */
    var widgetBgTheme: Int
        get() = sp.getInt("widget_bg_theme", 0)
        set(v) = sp.edit().putInt("widget_bg_theme", v).apply()

    /** 0 = 100% (Solid), 1 = 90%, 2 = 75%, 3 = 50%, 4 = 25% */
    var widgetBgOpacity: Int
        get() = sp.getInt("widget_bg_opacity", 0)
        set(v) = sp.edit().putInt("widget_bg_opacity", v).apply()

    fun getWidgetBgTheme(appWidgetId: Int): Int =
        if (sp.contains("widget_bg_theme_$appWidgetId")) sp.getInt("widget_bg_theme_$appWidgetId", widgetBgTheme) else widgetBgTheme

    fun setWidgetBgTheme(appWidgetId: Int, theme: Int) =
        sp.edit().putInt("widget_bg_theme_$appWidgetId", theme).apply()

    fun getWidgetBgOpacity(appWidgetId: Int): Int =
        if (sp.contains("widget_bg_opacity_$appWidgetId")) sp.getInt("widget_bg_opacity_$appWidgetId", widgetBgOpacity) else widgetBgOpacity

    fun setWidgetBgOpacity(appWidgetId: Int, opacity: Int) =
        sp.edit().putInt("widget_bg_opacity_$appWidgetId", opacity).apply()

    // --- App updates: "ignore for a week" applies to one release tag.
    var updateSnoozeUntil: Long
        get() = sp.getLong("update_snooze_until", 0L)
        set(v) = sp.edit().putLong("update_snooze_until", v).apply()

    var updateSnoozeTag: String?
        get() = sp.getString("update_snooze_tag", null)
        set(v) = sp.edit().putString("update_snooze_tag", v).apply()

    fun isUpdateSnoozed(tag: String): Boolean =
        tag == updateSnoozeTag && System.currentTimeMillis() < updateSnoozeUntil

    fun snoozeUpdate(tag: String) {
        updateSnoozeTag = tag
        updateSnoozeUntil = System.currentTimeMillis() + 7L * 24 * 60 * 60 * 1000
    }

    /** Show Sunnah prayers section in the tracker. Default = true */
    var showSunnah: Boolean
        get() = sp.getBoolean("show_sunnah", true)
        set(v) = sp.edit().putBoolean("show_sunnah", v).apply()

    /** Show the "Sholat Jumat" row in the tracker on Fridays. Default = false */
    var showJumat: Boolean
        get() = sp.getBoolean("show_jumat", false)
        set(v) = sp.edit().putBoolean("show_jumat", v).apply()

    var showTranslit: Boolean
        get() = sp.getBoolean("show_translit", true)
        set(v) = sp.edit().putBoolean("show_translit", v).apply()

    /** 0 = Sederhana (Tanpa Simbol), 1 = Ejaan Indonesia (aa/ii/uu), 2 = Diakritik Simbol */
    var translitStyle: Int
        get() = sp.getInt("translit_style", 0)
        set(v) = sp.edit().putInt("translit_style", v).apply()

    // --- Quran
    var lastSurah: Int
        get() = sp.getInt("last_surah", 0)
        set(v) = sp.edit().putInt("last_surah", v).apply()

    var lastAyah: Int
        get() = sp.getInt("last_ayah", 1)
        set(v) = sp.edit().putInt("last_ayah", v).apply()

    fun bookmarks(): List<Pair<Int, Int>> {
        val set = sp.getStringSet("bookmarks", emptySet()) ?: emptySet()
        return set.mapNotNull {
            val parts = it.split(":")
            if (parts.size == 2) {
                val s = parts[0].toIntOrNull()
                val a = parts[1].toIntOrNull()
                if (s != null && a != null) Pair(s, a) else null
            } else null
        }.sortedWith(compareBy({ it.first }, { it.second }))
    }

    fun isBookmarked(surah: Int, ayah: Int): Boolean =
        (sp.getStringSet("bookmarks", emptySet()) ?: emptySet()).contains("$surah:$ayah")

    /** @return true if the ayah is bookmarked after the toggle. */
    fun toggleBookmark(surah: Int, ayah: Int): Boolean {
        val set = HashSet(sp.getStringSet("bookmarks", emptySet()) ?: emptySet())
        val key = "$surah:$ayah"
        val now = if (set.contains(key)) { set.remove(key); false } else { set.add(key); true }
        sp.edit().putStringSet("bookmarks", set).apply()
        return now
    }

    // --- Doa
    fun favoriteDuas(): Set<Int> =
        (sp.getStringSet("fav_duas", emptySet()) ?: emptySet()).mapNotNull { it.toIntOrNull() }.toSet()

    fun toggleFavoriteDua(id: Int): Boolean {
        val set = HashSet(sp.getStringSet("fav_duas", emptySet()) ?: emptySet())
        val key = id.toString()
        val now = if (set.contains(key)) { set.remove(key); false } else { set.add(key); true }
        sp.edit().putStringSet("fav_duas", set).apply()
        return now
    }

    var tasbihCount: Int
        get() = sp.getInt("tasbih_count", 0)
        set(v) = sp.edit().putInt("tasbih_count", v).apply()

    var tasbihTarget: Int
        get() = sp.getInt("tasbih_target", 33)
        set(v) = sp.edit().putInt("tasbih_target", v).apply()
}
