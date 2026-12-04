package com.scd.android

import android.content.Context
import androidx.media3.common.MediaItem
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * Device-local listening ledger. It intentionally does not call the SoundClit
 * analytics service: all aggregates are derived from playback time recorded here.
 */
object LocalListeningStats {
    private const val PREFS = "soundclit_local_listening"
    private const val KEY_ROWS = "rows"
    private const val MAX_ROWS = 6000

    @Synchronized
    fun record(context: Context, item: MediaItem?, listenedMs: Long, completedPlay: Boolean = false) {
        if (item == null || (listenedMs <= 0L && !completedPlay)) return
        val urn = item.mediaId.takeIf { it.isNotBlank() } ?: return
        val meta = item.mediaMetadata
        val title = meta.title?.toString().orEmpty().ifBlank { "Unknown track" }
        val artist = meta.artist?.toString().orEmpty().ifBlank { "Unknown artist" }
        val artwork = meta.artworkUri?.toString().orEmpty()
        val date = LocalDate.now().toString()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val rows = runCatching { JSONArray(prefs.getString(KEY_ROWS, "[]")) }.getOrElse { JSONArray() }
        var target: JSONObject? = null
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            if (row.optString("date") == date && row.optString("urn") == urn) {
                target = row
                break
            }
        }
        val row = target ?: JSONObject().apply {
            put("date", date)
            put("urn", urn)
            put("title", title)
            put("artist", artist)
            put("artwork", artwork)
            put("plays", 0)
            put("ms", 0L)
            rows.put(this)
        }
        row.put("title", title)
        row.put("artist", artist)
        if (artwork.isNotBlank()) row.put("artwork", artwork)
        row.put("ms", row.optLong("ms") + listenedMs)
        if (completedPlay) row.put("plays", row.optLong("plays") + 1L)
        while (rows.length() > MAX_ROWS) rows.remove(0)
        prefs.edit().putString(KEY_ROWS, rows.toString()).apply()
    }

    fun snapshot(context: Context, period: String): ListeningStats {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val rows = runCatching { JSONArray(prefs.getString(KEY_ROWS, "[]")) }.getOrElse { JSONArray() }
        val today = LocalDate.now()
        val start = when (period) {
            "week" -> today.with(WeekFields.of(Locale.getDefault()).dayOfWeek(), 1)
            "month" -> today.withDayOfMonth(1)
            "year" -> today.withDayOfYear(1)
            else -> LocalDate.of(1970, 1, 1)
        }
        val filtered = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
            .filter { runCatching { LocalDate.parse(it.optString("date")) >= start }.getOrDefault(false) }
        val totalMs = filtered.sumOf { it.optLong("ms").coerceAtLeast(0L) }
        val totalPlays = filtered.sumOf { it.optLong("plays").coerceAtLeast(0L) }
        val trackGroups = filtered.groupBy { it.optString("urn") }
        val topTracks = trackGroups.map { (urn, entries) ->
            val last = entries.last()
            TopTrack(
                trackUrn = urn,
                title = last.optString("title"),
                artistName = last.optString("artist"),
                artworkUrl = last.optString("artwork").takeIf { it.isNotBlank() },
                plays = entries.sumOf { it.optLong("plays") },
                listenedMs = entries.sumOf { it.optLong("ms") },
            )
        }.sortedByDescending { it.listenedMs }.take(30)
        val artistGroups = filtered.groupBy { it.optString("artist").ifBlank { "Unknown artist" } }
        val topArtists = artistGroups.map { (artist, entries) ->
            TopArtist(
                artistName = artist,
                artworkUrl = entries.lastOrNull()?.optString("artwork")?.takeIf { !it.isNullOrBlank() },
                plays = entries.sumOf { it.optLong("plays") },
                tracks = entries.map { it.optString("urn") }.distinct().size.toLong(),
                listenedMs = entries.sumOf { it.optLong("ms") },
            )
        }.sortedByDescending { it.listenedMs }.take(30)
        val timeline = filtered.groupBy { it.optString("date") }.map { (date, entries) ->
            TimelinePoint(date, entries.sumOf { it.optLong("plays") }, entries.sumOf { it.optLong("ms") })
        }.sortedBy { it.date }
        val unit = when (period) { "year" -> "month"; "all" -> "month"; else -> "day" }
        val filled = if (period == "week" || period == "month") {
            val byDate = timeline.associateBy { it.date }
            val days = generateSequence(start) { d -> if (d < today) d.plusDays(1) else null }.toList()
            days.map { byDate[it.toString()] ?: TimelinePoint(it.toString()) }
        } else timeline
        return ListeningStats(
            period = period,
            unit = unit,
            from = start.toString(),
            to = today.toString(),
            totals = StatsTotals(
                plays = totalPlays,
                listenedMs = totalMs,
                tracks = trackGroups.size.toLong(),
                artists = artistGroups.size.toLong(),
            ),
            topTracks = topTracks,
            topArtists = topArtists,
            timeline = filled,
        )
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_ROWS).apply()
    }
}
