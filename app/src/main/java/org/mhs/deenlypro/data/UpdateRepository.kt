package org.mhs.deenlypro.data

import android.content.Context
import org.json.JSONArray
import org.mhs.deenlypro.util.Http
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max

data class ApkAsset(val name: String, val url: String, val size: Long)

data class ReleaseInfo(
    val tag: String,
    val title: String,
    val notes: String,
    val prerelease: Boolean,
    val htmlUrl: String,
    val publishedAt: String,
    val apks: List<ApkAsset>
) {
    val apkUrl: String? get() = apks.firstOrNull()?.url
}

/** [stable] is a newer normal release (shows a popup); [pre] is a newer pre-release (badge only). */
data class UpdateStatus(val stable: ReleaseInfo?, val pre: ReleaseInfo?)

/** Reads the GitHub releases of the app and compares them with the installed version. */
object UpdateRepository {
    const val REPO = "mulyasaputra/deenly-muslim-assistant"
    const val REPO_URL = "https://github.com/$REPO"
    private const val API = "https://api.github.com/repos/$REPO/releases?per_page=30"
    private const val FILE = "releases.json"
    private const val MAX_AGE = 6 * 60 * 60 * 1000L
    private const val RETRY_AFTER = 10 * 60 * 1000L

    fun currentVersion(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "0"
    } catch (_: Exception) {
        "0"
    }

    /**
     * Blocking. Uses a 6 hour cache unless [force]. When not forced and the network fails, falls back to the
     * cached list; when forced, the error is thrown so the screen can tell the user.
     */
    fun releases(ctx: Context, force: Boolean = false): List<ReleaseInfo> {
        val app = ctx.applicationContext
        val cached = FileCache.read(app, FILE)
        val flags = app.getSharedPreferences("deenly_flags", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!force) {
            if (cached != null && FileCache.ageMillis(app, FILE) < MAX_AGE) return parse(cached)
            // Recently failed (offline / rate limited): do not hammer the API on every app start.
            if (now - flags.getLong("update_failed_at", 0L) < RETRY_AFTER) {
                return if (cached != null) parse(cached) else emptyList()
            }
        }
        return try {
            val text = Http.get(API)
            val list = parse(text)
            FileCache.write(app, FILE, text)
            flags.edit().remove("update_failed_at").apply()
            list
        } catch (e: Exception) {
            flags.edit().putLong("update_failed_at", now).apply()
            if (!force && cached != null) parse(cached) else throw e
        }
    }

    fun parse(text: String): List<ReleaseInfo> {
        val arr = JSONArray(text)
        val out = ArrayList<ReleaseInfo>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optBoolean("draft")) continue
            val tag = o.optString("tag_name")
            if (tag.isBlank()) continue
            val apks = ArrayList<ApkAsset>()
            val assets = o.optJSONArray("assets")
            if (assets != null) {
                for (j in 0 until assets.length()) {
                    val a = assets.getJSONObject(j)
                    val name = a.optString("name")
                    val url = a.optString("browser_download_url")
                    if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) {
                        apks.add(ApkAsset(name, url, a.optLong("size")))
                    }
                }
            }
            out.add(
                ReleaseInfo(
                    tag = tag,
                    title = o.optString("name").ifBlank { tag },
                    notes = cleanNotes(o.optString("body")),
                    prerelease = o.optBoolean("prerelease"),
                    htmlUrl = o.optString("html_url").ifBlank { "$REPO_URL/releases" },
                    publishedAt = o.optString("published_at"),
                    apks = apks
                )
            )
        }
        return out
    }

    fun status(ctx: Context, list: List<ReleaseInfo>): UpdateStatus {
        val current = currentVersion(ctx)
        val byVersion = Comparator<ReleaseInfo> { a, b -> compareVersions(a.tag, b.tag) }
        val stable = list.filter { !it.prerelease }.maxWithOrNull(byVersion)
            ?.takeIf { compareVersions(it.tag, current) > 0 }
        val pre = list.filter { it.prerelease }.maxWithOrNull(byVersion)
            ?.takeIf { compareVersions(it.tag, current) > 0 && (stable == null || compareVersions(it.tag, stable.tag) > 0) }
        return UpdateStatus(stable, pre)
    }

    /** The newest normal release, whether or not it is newer than the installed version. */
    fun newestStable(list: List<ReleaseInfo>): ReleaseInfo? =
        list.filter { !it.prerelease }.maxWithOrNull { a, b -> compareVersions(a.tag, b.tag) }

    // --- Version comparison: "v1.2.0" > "1.1", "1.2.0" > "1.2.0-beta.2"

    fun compareVersions(a: String, b: String): Int {
        val (ca, sa) = split(a)
        val (cb, sb) = split(b)
        for (i in 0 until max(ca.size, cb.size)) {
            val x = ca.getOrElse(i) { 0 }
            val y = cb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return when {
            sa.isEmpty() && sb.isEmpty() -> 0
            sa.isEmpty() -> 1
            sb.isEmpty() -> -1
            else -> natural(sa, sb)
        }
    }

    private fun split(version: String): Pair<List<Int>, String> {
        var t = version.trim().removePrefix("v").removePrefix("V")
        val plus = t.indexOf('+')
        if (plus >= 0) t = t.substring(0, plus)
        val dash = t.indexOf('-')
        val core = if (dash >= 0) t.substring(0, dash) else t
        val suffix = if (dash >= 0) t.substring(dash + 1) else ""
        val nums = Regex("\\d+").findAll(core).mapNotNull { it.value.toIntOrNull() }.toList()
        return nums to suffix
    }

    private fun natural(a: String, b: String): Int {
        val ta = Regex("\\d+|\\D+").findAll(a).map { it.value }.toList()
        val tb = Regex("\\d+|\\D+").findAll(b).map { it.value }.toList()
        for (i in 0 until minOf(ta.size, tb.size)) {
            val x = ta[i]
            val y = tb[i]
            val nx = x.toIntOrNull()
            val ny = y.toIntOrNull()
            val c = if (nx != null && ny != null) nx.compareTo(ny) else x.compareTo(y)
            if (c != 0) return c
        }
        return ta.size.compareTo(tb.size)
    }

    // --- Presentation helpers

    /** "v1.2.0" -> "1.2.0" for display next to the app name. */
    fun display(tag: String): String = tag.trim().removePrefix("v").removePrefix("V")

    fun formatDate(iso: String): String {
        if (iso.isBlank()) return ""
        return try {
            val inFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            val date = inFmt.parse(iso) ?: return ""
            SimpleDateFormat("d MMM yyyy", Locale("id", "ID")).format(date)
        } catch (_: Exception) {
            ""
        }
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale("id", "ID"), "%.1f MB", mb)
    }

    /** Turns GitHub markdown into plain readable text. */
    fun cleanNotes(md: String): String {
        if (md.isBlank()) return ""
        val lines = md.replace("\r", "").lines().map { raw ->
            var l = raw.trim()
            l = l.replace(Regex("^#{1,6}\\s*"), "")
            l = l.replace(Regex("^[-*+]\\s+"), "• ")
            l = l.replace(Regex("!\\[[^\\]]*]\\([^)]*\\)"), "")
            l = l.replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1")
            l = l.replace("**", "").replace("__", "").replace("`", "")
            l
        }
        return lines.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()
    }
}
