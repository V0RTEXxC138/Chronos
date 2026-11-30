package dev.veil.launcher.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import dev.veil.launcher.BuildConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads the newest Chronos APK from GitHub Releases and hands it to Android's installer. Every Release is signed
 * with the same project key, so Android installs it over the current version and keeps settings and sign-in.
 */
object Updater {
    class UpdateException(message: String) : Exception(message)

    enum class InstallResult { STARTED, NEEDS_PERMISSION, FAILED }

    /** Downloads [u]'s APK, checks it is really a newer Chronos, and returns the file. [onProgress] gets 0..100. */
    fun download(context: Context, u: UpdateCheck.Update, onProgress: (Int) -> Unit): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // only ever keep the one being installed
        val part = File(dir, "Chronos.apk.part")
        val target = File(dir, "Chronos.apk")
        val c = URL(u.apkUrl).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.instanceFollowRedirects = true // GitHub sends the file from another host
            c.setRequestProperty("User-Agent", "Chronos/${BuildConfig.VERSION_NAME}")
            c.setRequestProperty("Accept", "application/octet-stream")
            if (c.responseCode !in 200..299) throw UpdateException("HTTP ${c.responseCode}")
            val total = c.contentLengthLong.takeIf { it > 0 } ?: u.apkSize
            var done = 0L
            var last = -1
            c.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) {
                            val p = (done * 100 / total).toInt().coerceIn(0, 100)
                            if (p != last) { last = p; onProgress(p) }
                        }
                    }
                }
            }
            if (total > 0 && done != total) throw UpdateException("incomplete download")
        } finally {
            c.disconnect()
        }
        if (!part.renameTo(target)) throw UpdateException("could not save the file")
        // Safety: it must be Chronos itself, and newer than what is installed.
        val info = context.packageManager.getPackageArchiveInfo(target.path, 0)
            ?: throw UpdateException("not a valid APK")
        if (info.packageName != context.packageName || info.longVersionCode <= BuildConfig.VERSION_CODE) {
            target.delete()
            throw UpdateException("not a newer Chronos")
        }
        onProgress(100)
        return target
    }

    /** Opens Android's installer for [apk]. First time, the TV may ask to allow installing from Chronos. */
    fun install(context: Context, apk: File): InstallResult {
        val pm = context.packageManager
        if (!pm.canRequestPackageInstalls()) {
            val settings = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return try { context.startActivity(settings); InstallResult.NEEDS_PERMISSION } catch (e: ActivityNotFoundException) { InstallResult.FAILED }
        }
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
            val view = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(view)
            InstallResult.STARTED
        } catch (e: Exception) {
            InstallResult.FAILED
        }
    }
}
