package org.mhs.deenlypro.data

import android.content.Context
import org.json.JSONArray
import org.mhs.deenlypro.util.Http
import org.mhs.deenlypro.util.JsonUtil

/** All duas from UmmahAPI (/api/duas), cached on disk; categories are filtered locally. */
object DuaRepository {
    private const val FILE = "duas_all.json"
    private const val MAX_AGE = 30L * 24 * 3600 * 1000

    /** Blocking. Fresh cache -> network -> stale cache -> throws. */
    fun getAll(ctx: Context): List<Dua> {
        val cachedText = FileCache.read(ctx, FILE)
        val cached = cachedText?.let { parse(it) }
        if (cached != null && cached.isNotEmpty() && FileCache.ageMillis(ctx, FILE) < MAX_AGE) return DuaTranslator.fill(ctx, cached)
        try {
            val data = JsonUtil.ummahData(Http.getJson(Http.UMMAH + "/api/duas", 25_000))
            val arr = JsonUtil.findObjectArray(data, "arabic") ?: throw IllegalStateException("No duas")
            val list = fromArray(arr)
            if (list.isNotEmpty()) {
                FileCache.write(ctx, FILE, arr.toString())
                return DuaTranslator.fill(ctx, list)
            }
        } catch (e: Exception) {
            if (cached != null && cached.isNotEmpty()) return DuaTranslator.fill(ctx, cached)
            throw e
        }
        return DuaTranslator.fill(ctx, cached ?: emptyList())
    }

    private fun parse(text: String): List<Dua>? = try {
        fromArray(JSONArray(text))
    } catch (_: Exception) {
        null
    }

    private fun fromArray(arr: JSONArray): List<Dua> {
        val out = ArrayList<Dua>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val d = Dua(
                id = o.optInt("id", i + 1),
                category = o.optString("category"),
                title = o.optString("title"),
                arabic = o.optString("arabic"),
                translit = o.optString("transliteration"),
                translation = o.optString("translation"),
                source = o.optString("source"),
                repeat = o.optInt("repeat", 1)
            )
            out.add(DuaIndonesian.localize(d))
        }
        return out
    }
}
