package org.mhs.deenlypro.data

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Fallback English -> Indonesian for duas that are not in [DuaIndonesian].
 * On-device (ML Kit), model downloaded once; results are cached so it only runs once per dua.
 * Blocking: call from a background thread only.
 */
object DuaTranslator {
    private const val FILE = "duas_id_auto_v2.json"

    fun fill(ctx: Context, list: List<Dua>): List<Dua> {
        val pending = list.filter { !DuaIndonesian.has(it.id) }
        if (pending.isEmpty()) return list

        val cache = try { JSONObject(FileCache.read(ctx, FILE) ?: "{}") } catch (_: Exception) { JSONObject() }
        val missing = pending.filter { !cache.has(it.id.toString()) }

        if (missing.isNotEmpty()) {
            val translator = Translation.getClient(
                TranslatorOptions.Builder()
                    .setSourceLanguage(TranslateLanguage.ENGLISH)
                    .setTargetLanguage(TranslateLanguage.INDONESIAN)
                    .build()
            )
            try {
                Tasks.await(translator.downloadModelIfNeeded(DownloadConditions.Builder().build()), 90, TimeUnit.SECONDS)
                for (d in missing) {
                    val title = Tasks.await(translator.translate(tidy(d.title)), 20, TimeUnit.SECONDS)
                    val text = if (d.translation.isBlank()) "" else
                        Tasks.await(translator.translate(d.translation), 30, TimeUnit.SECONDS)
                    cache.put(d.id.toString(), JSONObject().put("t", tidy(fixTitle(title))).put("tr", text))
                }
            } catch (_: Throwable) {
                // Offline / model not ready: keep what we have, retry on next load.
            } finally {
                translator.close()
                FileCache.write(ctx, FILE, cache.toString())
            }
        }

        return list.map { d ->
            val e = cache.optJSONObject(d.id.toString())
            if (e == null) d else d.copy(
                title = tidy(e.optString("t", d.title).ifBlank { d.title }),
                translation = e.optString("tr", d.translation).ifBlank { d.translation }
            )
        }
    }

    private fun fixTitle(t: String): String =
        t.replace(Regex("(?i)\\bdu'?a\\b"), "Doa")

    /** "DOA FOR RIZQ" -> "Doa for Rizq": ALL-CAPS words become Capitalized, first letter always upper. */
    fun tidy(t: String): String {
        val words = t.trim().split(" ").map { w ->
            val letters = w.filter { it.isLetter() }
            if (letters.length > 1 && letters.all { it.isUpperCase() })
                w.lowercase().replaceFirstChar { c -> c.uppercase() }
            else w
        }
        return words.joinToString(" ").replaceFirstChar { it.uppercase() }
    }
}
