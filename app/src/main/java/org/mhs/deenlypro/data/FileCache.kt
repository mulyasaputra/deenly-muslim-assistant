package org.mhs.deenlypro.data

import android.content.Context
import java.io.File

/** Small JSON-on-disk cache in the app's private files directory. */
object FileCache {
    private fun file(ctx: Context, name: String): File {
        val dir = File(ctx.applicationContext.filesDir, "cache")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, name)
    }

    fun read(ctx: Context, name: String): String? {
        val f = file(ctx, name)
        return if (f.exists()) try { f.readText(Charsets.UTF_8) } catch (_: Exception) { null } else null
    }

    fun write(ctx: Context, name: String, text: String) {
        try {
            val f = file(ctx, name)
            val tmp = File(f.parentFile, name + ".tmp")
            tmp.writeText(text, Charsets.UTF_8)
            if (!tmp.renameTo(f)) {
                f.writeText(text, Charsets.UTF_8)
                tmp.delete()
            }
        } catch (_: Exception) {
            // cache is best-effort
        }
    }

    fun ageMillis(ctx: Context, name: String): Long {
        val f = file(ctx, name)
        return if (f.exists()) System.currentTimeMillis() - f.lastModified() else Long.MAX_VALUE
    }

    fun listNames(ctx: Context, prefix: String): List<String> {
        val dir = File(ctx.applicationContext.filesDir, "cache")
        return dir.list()?.filter { it.startsWith(prefix) } ?: emptyList()
    }

    fun delete(ctx: Context, name: String) {
        file(ctx, name).delete()
    }
}
