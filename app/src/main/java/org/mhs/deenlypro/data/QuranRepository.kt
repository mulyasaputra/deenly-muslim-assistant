package org.mhs.deenlypro.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import org.mhs.deenlypro.util.Http
import org.mhs.deenlypro.util.JsonUtil

data class AyahSearchResult(
    val surahNumber: Int,
    val ayahNumber: Int,
    val surahLatin: String,
    val arabic: String,
    val translation: String
)

/** Surah text from UmmahAPI (Arabic + transliteration + Indonesian translation), cached on disk. */
object QuranRepository {

    private fun cacheName(n: Int) = "surah_$n.json"

    /** Blocking. Cache first (the text never changes), otherwise download once. */
    fun getSurah(ctx: Context, number: Int): List<Ayah> {
        FileCache.read(ctx, cacheName(number))?.let { text ->
            try {
                val list = fromCache(JSONArray(text))
                if (list.isNotEmpty()) return list
            } catch (_: Exception) {
                // corrupted cache, re-download
            }
        }
        val url = Http.UMMAH + "/api/quran/surah/" + number + "?translation=indonesian&reciter=1"
        val data = JsonUtil.ummahData(Http.getJson(url, 40_000))
        val verses = JsonUtil.findObjectArray(data, "arabic")
            ?: throw IllegalStateException("No verses in response")
        val out = ArrayList<Ayah>()
        for (i in 0 until verses.length()) {
            val v = verses.getJSONObject(i)
            val n = if (v.has("ayah")) v.getInt("ayah") else v.optInt("number", i + 1)
            out.add(Ayah(n, v.optString("arabic"), v.optString("transliteration"), pickTranslation(v)))
        }
        if (out.isEmpty()) throw IllegalStateException("Empty surah")
        FileCache.write(ctx, cacheName(number), toCache(out).toString())
        return out
    }

    fun isCached(ctx: Context, number: Int): Boolean = FileCache.read(ctx, cacheName(number)) != null

    fun searchTranslation(ctx: Context, query: String): List<AyahSearchResult> {
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()
        val results = ArrayList<AyahSearchResult>()
        for (meta in SurahData.all) {
            val cachedText = FileCache.read(ctx, cacheName(meta.number)) ?: continue
            try {
                val ayahs = fromCache(JSONArray(cachedText))
                for (a in ayahs) {
                    if (a.translation.lowercase().contains(q) || a.translit.lowercase().contains(q)) {
                        results.add(
                            AyahSearchResult(
                                surahNumber = meta.number,
                                ayahNumber = a.number,
                                surahLatin = meta.latin,
                                arabic = a.arabic,
                                translation = a.translation
                            )
                        )
                    }
                }
            } catch (_: Exception) {
            }
        }
        return results
    }

    private fun pickTranslation(v: JSONObject): String {
        val t = v.optJSONObject("translations")
        if (t != null) {
            if (t.has("indonesian")) return t.optString("indonesian")
            val keys = t.keys()
            if (keys.hasNext()) return t.optString(keys.next())
        }
        return v.optString("translation")
    }

    private fun toCache(list: List<Ayah>): JSONArray {
        val arr = JSONArray()
        for (a in list) {
            val o = JSONObject()
            o.put("n", a.number)
            o.put("a", a.arabic)
            o.put("t", a.translit)
            o.put("i", a.translation)
            arr.put(o)
        }
        return arr
    }

    private fun fromCache(arr: JSONArray): List<Ayah> {
        val out = ArrayList<Ayah>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(Ayah(o.getInt("n"), o.getString("a"), o.optString("t"), o.optString("i")))
        }
        return out
    }
}
