package dev.veil.launcher.data

import android.content.Context
import android.net.Uri

/**
 * Netflix's own "Continuar viendo" entries, read from Android TV's Watch Next list.
 *
 * Netflix never sends your progress to Trakt, so this is the only place it can come from. Android only lets an
 * app read another app's Watch Next entries if the TV grants it the READ_EPG_DATA permission, so on some TVs this
 * returns nothing (it fails quietly and the Trakt row is shown as usual).
 */
object NetflixWatchNext {
    const val PACKAGE = "com.netflix.ninja"
    private val URI = Uri.parse("content://android.media.tv/watch_next_program")

    /** True when the last read was refused by Android (this TV does not grant READ_EPG_DATA to Chronos). */
    @Volatile var denied = false
        private set

    fun load(context: Context): List<WatchItem> {
        val out = ArrayList<WatchItem>()
        denied = false
        val cursor = try {
            context.contentResolver.query(URI, null, "package_name=?", arrayOf(PACKAGE), null)
        } catch (e: Exception) {
            denied = e is SecurityException // no permission (or this TV has no Watch Next provider)
            null
        } ?: return out
        cursor.use { c ->
            fun str(name: String): String? = c.getColumnIndex(name).takeIf { it >= 0 }?.let { c.getString(it) }?.takeIf { it.isNotBlank() }
            fun long(name: String): Long = c.getColumnIndex(name).takeIf { it >= 0 }?.let { if (c.isNull(it)) 0L else c.getLong(it) } ?: 0L
            while (c.moveToNext()) {
                val title = str("title") ?: continue
                val duration = long("duration_millis")
                val position = long("last_playback_position_millis")
                val progress = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
                if (progress >= 0.95f) continue
                val type = long("type").toInt() // 0 = movie, 3 = TV episode
                val poster = str("poster_art_uri")
                val thumb = str("thumbnail_uri") ?: poster
                out += WatchItem(
                    isMovie = type == 0,
                    title = title,
                    traktId = null, imdb = null, tmdb = null,
                    season = str("season_display_number")?.toIntOrNull() ?: 0,
                    episode = str("episode_display_number")?.toIntOrNull() ?: 0,
                    episodeTitle = str("episode_title"),
                    progress = progress,
                    runtime = if (duration > 0) (duration / 60_000).toInt().takeIf { it > 0 } else null,
                    sortTime = long("last_engagement_time_utc_millis"),
                    backdrop = thumb, thumb = thumb, poster = poster,
                    intentUri = str("intent_uri"),
                )
            }
        }
        return out
    }
}
