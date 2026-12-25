package org.mhs.deenlypro.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Backup and restore of everything the user created in the app: settings, Quran bookmarks and last position,
 * favourite doa, tasbih counter and the whole prayer-tracker log (including qadha marks).
 * Prayer times, Quran texts and other downloaded caches are not included; they are fetched again when needed.
 *
 * The backup is a single JSON file written to / read from a location chosen with the system file picker.
 */
object BackupManager {
    private const val FORMAT = "deenly-backup"
    private const val VERSION = 1
    private const val MAX_BYTES = 8L * 1024 * 1024

    private const val PREFS_FILE = "deenly_prefs"
    private const val TRACKER_FILE = "deenly_tracker"

    /** Device-specific or transient values that must not travel between phones. */
    private val EXCLUDED_PREFS = setOf(
        "auto_name", "auto_lat", "auto_lng", "update_snooze_until", "update_snooze_tag",
        "alarm_setup_shown", "alarm_degraded", "alarm_sound_mode", "alarm_sound_uri", "alarm_sound_name",
        "alarm_sound_mode_fajr", "alarm_sound_uri_fajr", "alarm_sound_name_fajr"
    )
    /** Home-screen widget settings are stored per widget id, and ids differ on every device. */
    private val WIDGET_ID_KEY = Regex("^widget_bg_(theme|opacity)_\\d+$")
    private fun keepPref(key: String) = key !in EXCLUDED_PREFS && !WIDGET_ID_KEY.matches(key)
    private val TRACKER_KEY = Regex("^[dq]_\\d{4}-\\d{2}-\\d{2}$")

    class InvalidBackupException(message: String) : Exception(message)

    /** What a backup file holds, shown to the user before restoring. */
    data class Summary(val createdAt: String, val trackedDays: Int, val appVersion: String)

    fun suggestedFileName(): String =
        "deenly-backup-" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".json"

    // ---------------------------------------------------------------- export

    /** Blocking. Writes the backup to [uri]. */
    fun export(ctx: Context, uri: Uri, appVersion: String) {
        val app = ctx.applicationContext
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("version", VERSION)
        root.put("app_version", appVersion)
        root.put("created_at", SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()))
        root.put("prefs", dump(app.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)) { keepPref(it) })
        root.put("tracker", dump(app.getSharedPreferences(TRACKER_FILE, Context.MODE_PRIVATE)) { TRACKER_KEY.matches(it) })
        val out = app.contentResolver.openOutputStream(uri, "wt") ?: throw InvalidBackupException("Tidak bisa menulis file")
        out.use { it.write(root.toString(2).toByteArray(Charsets.UTF_8)) }
    }

    private fun dump(sp: SharedPreferences, keep: (String) -> Boolean): JSONObject {
        val o = JSONObject()
        for ((k, v) in sp.all) {
            if (!keep(k) || v == null) continue
            val e = JSONObject()
            when (v) {
                is Boolean -> e.put("t", "b").put("v", v)
                is Int -> e.put("t", "i").put("v", v)
                is Long -> e.put("t", "l").put("v", v)
                is Float -> e.put("t", "f").put("v", v.toDouble())
                is String -> e.put("t", "s").put("v", v)
                is Set<*> -> e.put("t", "S").put("v", JSONArray(v.filterIsInstance<String>()))
                else -> continue
            }
            o.put(k, e)
        }
        return o
    }

    // --------------------------------------------------------------- restore

    /** Blocking. Reads and validates the file without changing anything. */
    fun inspect(ctx: Context, uri: Uri): Summary = summary(parse(ctx, uri))

    /** Blocking. Replaces the app's settings and tracker log with the content of the backup at [uri]. */
    fun restore(ctx: Context, uri: Uri): Summary {
        val app = ctx.applicationContext
        val root = parse(app, uri)
        val summary = summary(root)
        apply(
            app.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE),
            root.optJSONObject("prefs") ?: JSONObject()
        ) { keepPref(it) }
        apply(
            app.getSharedPreferences(TRACKER_FILE, Context.MODE_PRIVATE),
            root.optJSONObject("tracker") ?: JSONObject()
        ) { TRACKER_KEY.matches(it) }
        return summary
    }

    private fun parse(ctx: Context, uri: Uri): JSONObject {
        val text = ctx.applicationContext.contentResolver.openInputStream(uri)?.use { input ->
            val buf = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val n = input.read(chunk)
                if (n < 0) break
                total += n
                if (total > MAX_BYTES) throw InvalidBackupException("File terlalu besar")
                buf.write(chunk, 0, n)
            }
            buf.toString("UTF-8")
        } ?: throw InvalidBackupException("File tidak bisa dibuka")
        val root = try {
            JSONObject(text)
        } catch (_: Exception) {
            throw InvalidBackupException("Bukan file cadangan Deenly")
        }
        if (root.optString("format") != FORMAT) throw InvalidBackupException("Bukan file cadangan Deenly")
        if (root.optInt("version", 0) !in 1..VERSION) throw InvalidBackupException("Versi cadangan tidak didukung")
        return root
    }

    private fun summary(root: JSONObject): Summary {
        val tracker = root.optJSONObject("tracker") ?: JSONObject()
        val days = tracker.keys().asSequence().count { it.startsWith("d_") }
        return Summary(root.optString("created_at", "-"), days, root.optString("app_version", "-"))
    }

    /** Replaces the entries accepted by [keep] with those of [data]; other entries stay as they are. */
    private fun apply(sp: SharedPreferences, data: JSONObject, keep: (String) -> Boolean) {
        val ed = sp.edit()
        for (k in sp.all.keys) if (keep(k)) ed.remove(k)
        for (k in data.keys()) {
            if (!keep(k)) continue
            val e = data.optJSONObject(k) ?: continue
            try {
                when (e.getString("t")) {
                    "b" -> ed.putBoolean(k, e.getBoolean("v"))
                    "i" -> ed.putInt(k, e.getInt("v"))
                    "l" -> ed.putLong(k, e.getLong("v"))
                    "f" -> ed.putFloat(k, e.getDouble("v").toFloat())
                    "s" -> ed.putString(k, e.getString("v"))
                    "S" -> {
                        val arr = e.getJSONArray("v")
                        ed.putStringSet(k, (0 until arr.length()).map { arr.getString(it) }.toSet())
                    }
                }
            } catch (_: Exception) {
                // skip a malformed entry, keep the rest
            }
        }
        ed.commit()
    }
}
