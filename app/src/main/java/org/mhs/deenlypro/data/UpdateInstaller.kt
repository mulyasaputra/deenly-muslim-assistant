package org.mhs.deenlypro.data

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean

/** Downloads a release APK into the app cache, checks it, hands it to the system installer and cleans up afterwards. */
object UpdateInstaller {
    private fun dir(ctx: Context): File = File(ctx.cacheDir, "updates").apply { mkdirs() }

    private fun safe(s: String) = s.replace(Regex("[^A-Za-z0-9.\\-]"), "-")

    /** "<tag>_<asset name>": the tag in front lets cleanup tell which version a file belongs to. */
    fun fileFor(ctx: Context, release: ReleaseInfo, asset: ApkAsset): File =
        File(dir(ctx), safe(release.tag) + "_" + safe(asset.name))

    fun isReady(file: File, asset: ApkAsset): Boolean =
        file.exists() && (asset.size <= 0L || file.length() == asset.size)

    /** True if the file is a valid APK of this very app. */
    fun verify(ctx: Context, file: File): Boolean = try {
        val info = ctx.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
        info != null && info.packageName == ctx.packageName
    } catch (_: Exception) {
        false
    }

    /** Blocking. [onProgress] gets (bytes done, total or -1). Throws [CancellationException] when [cancel] is set. */
    fun download(url: String, dest: File, cancel: AtomicBoolean, onProgress: (Long, Long) -> Unit) {
        dest.parentFile?.mkdirs()
        val part = File(dest.parentFile, dest.name + ".part")
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "Deenly/1.0 (Android)")
            conn.setRequestProperty("Accept", "application/octet-stream")
            if (conn.responseCode !in 200..299) throw IOException("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(32 * 1024)
                    var done = 0L
                    var last = 0L
                    while (true) {
                        if (cancel.get()) throw CancellationException()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        val now = System.currentTimeMillis()
                        if (now - last > 100) {
                            last = now
                            onProgress(done, total)
                        }
                    }
                    onProgress(done, total)
                    if (total > 0 && done != total) throw IOException("Incomplete download")
                }
            }
            dest.delete()
            if (!part.renameTo(dest)) {
                part.copyTo(dest, overwrite = true)
                part.delete()
            }
        } catch (t: Throwable) {
            part.delete()
            throw t
        } finally {
            conn.disconnect()
        }
    }

    fun canInstall(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    fun install(ctx: Context, file: File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
    }

    /**
     * Deletes downloaded APKs that are no longer needed: once the app has been updated (its version is the
     * downloaded one or newer) the local copy only wastes storage. Also drops abandoned partial downloads.
     */
    fun cleanup(ctx: Context) {
        val current = UpdateRepository.currentVersion(ctx)
        val now = System.currentTimeMillis()
        dir(ctx).listFiles()?.forEach { f ->
            val tag = f.name.substringBefore('_')
            val installedAlready = UpdateRepository.compareVersions(tag, current) <= 0
            val staleTemp = f.name.endsWith(".part") && now - f.lastModified() > 24L * 60 * 60 * 1000
            if (installedAlready || staleTemp) f.delete()
        }
    }

    private fun matchesDeviceAbi(name: String): Boolean {
        val tokens = mapOf(
            "arm64-v8a" to listOf("arm64-v8a", "arm64", "v8a"),
            "armeabi-v7a" to listOf("armeabi-v7a", "armeabi", "v7a", "arm32"),
            "x86_64" to listOf("x86_64", "x64"),
            "x86" to listOf("x86")
        )
        for (abi in Build.SUPPORTED_ABIS) {
            val keys = tokens[abi] ?: listOf(abi)
            if (keys.any { name.contains(it) }) return true
        }
        return false
    }

    /** Higher is better: a "release" build first, then a "universal" one, then one made for this phone's CPU. */
    fun rank(asset: ApkAsset): Int {
        val n = asset.name.lowercase()
        var score = 0
        if ("release" in n) score += 100
        if ("debug" in n) score -= 100
        if ("universal" in n) score += 20 else if (matchesDeviceAbi(n)) score += 10
        return score
    }

    fun sorted(assets: List<ApkAsset>): List<ApkAsset> = assets.sortedByDescending { rank(it) }

    fun recommended(assets: List<ApkAsset>): ApkAsset? = sorted(assets).firstOrNull()
}
