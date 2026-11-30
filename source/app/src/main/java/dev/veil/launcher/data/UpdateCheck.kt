package dev.veil.launcher.data

import org.json.JSONObject
import java.time.Instant

/**
 * "Is there a newer Chronos?" One unauthenticated request to GitHub's public API for the latest Release.
 * Releases are named v1.0.N, and the APK inside has versionCode 100 + N, so "newer" is a plain number compare
 * with this build's own versionCode. No account, ID or device info is sent.
 */
object UpdateCheck {
    const val REPO = "V0RTEXxC138/Chronos"

    /** [sha] is the release tag (kept under this name so "hide until the next update" still works). */
    data class Update(
        val sha: String, val time: Long, val title: String,
        val code: Int = 0, val url: String = "",
        /** The APK attached to the Release (for the in-app updater), and its size in bytes. */
        val apkUrl: String = "", val apkSize: Long = 0,
    )

    fun latest(): Update? {
        val (status, text) = runCatching {
            Http.call(
                "GET", "https://api.github.com/repos/$REPO/releases/latest",
                mapOf("Accept" to "application/vnd.github+json"),
            )
        }.getOrNull() ?: return null
        if (status != 200) return null
        val r = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val tag = r.optString("tag_name").takeIf { it.isNotBlank() } ?: return null
        val n = Regex("""(\d+)$""").find(tag)?.value?.toIntOrNull() ?: return null
        val time = runCatching { Instant.parse(r.optString("published_at")).toEpochMilli() }.getOrDefault(0L)
        val name = r.optString("name").ifBlank { tag }
        // The release page (short, so its QR code is easy to scan); the APK is its first download.
        val url = r.optString("html_url").ifBlank { "https://github.com/$REPO/releases/latest" }
        var apkUrl = ""; var apkSize = 0L
        r.optJSONArray("assets")?.let { assets ->
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                    apkUrl = a.optString("browser_download_url"); apkSize = a.optLong("size"); break
                }
            }
        }
        return Update(tag, time, name, code = 100 + n, url = url, apkUrl = apkUrl, apkSize = apkSize)
    }
}
