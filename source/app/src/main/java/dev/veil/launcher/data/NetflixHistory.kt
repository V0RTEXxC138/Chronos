package dev.veil.launcher.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * What you watch on Netflix, remembered by Chronos itself.
 *
 * Android only lets system apps read Netflix's own "Continue watching" list, so Chronos does it the other way
 * round: while Netflix plays, its media session says the title and the position, and this saves them. It only knows
 * what was watched since Chronos was installed, and only if Netflix publishes the title on this TV.
 */
object NetflixHistory {
    private const val KEY = "netflix_history"
    private const val MAX = 12

    private fun prefs(context: Context) = context.getSharedPreferences("veil", Context.MODE_PRIVATE)

    private fun read(context: Context): List<JSONObject> {
        val arr = runCatching { JSONArray(prefs(context).getString(KEY, "[]")) }.getOrDefault(JSONArray())
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
    }

    /** Saves where you are in [title] ([sub] is the episode or subtitle, if Netflix gives one). One entry per title. */
    fun record(context: Context, title: String, sub: String?, positionMs: Long, durationMs: Long) {
        if (title.isBlank()) return
        val list = read(context).filterNot { it.optString("title") == title }.toMutableList()
        val finished = durationMs > 0 && positionMs.toFloat() / durationMs >= 0.95f
        if (!finished) {
            list.add(0, JSONObject().put("title", title).put("sub", sub.orEmpty()).put("pos", positionMs)
                .put("dur", durationMs).put("time", System.currentTimeMillis()))
        }
        val out = JSONArray()
        list.take(MAX).forEach { out.put(it) }
        prefs(context).edit().putString(KEY, out.toString()).apply()
    }

    fun load(context: Context): List<WatchItem> = read(context).map { o ->
        val title = o.optString("title")
        val sub = o.optString("sub").takeIf { it.isNotBlank() }
        val dur = o.optLong("dur")
        val progress = if (dur > 0) (o.optLong("pos").toFloat() / dur).coerceIn(0f, 1f) else 0f
        WatchItem(
            isMovie = true, title = title, traktId = null, imdb = null, tmdb = null,
            customLine = if (sub != null) "Netflix · $sub" else "Netflix",
            progress = progress,
            runtime = if (dur > 0) (dur / 60_000).toInt().takeIf { it > 0 } else null,
            sortTime = o.optLong("time"),
            // Opens Netflix on this title's search page (falls back to just opening Netflix).
            intentUri = "https://www.netflix.com/search?q=" + URLEncoder.encode(title, "UTF-8"),
        )
    }
}
