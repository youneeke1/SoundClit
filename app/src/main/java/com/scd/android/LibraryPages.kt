package com.scd.android

import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal object LibraryPages {
    enum class ListKind { LIKES, HISTORY }

    @Serializable
    data class Page(val tracks: List<Track>, val more: Boolean, val nextHref: String? = null)

    var store: android.content.SharedPreferences? = null
    private val lock = Any()

    fun clear() = synchronized(lock) { store?.edit()?.clear()?.apply(); Unit }

    private val json = Json { ignoreUnknownKeys = true }

    private fun key(kind: ListKind, page: Int) = "library_${kind.name}_$page"

    suspend fun save(kind: ListKind, page: Int, tracks: List<Track>, more: Boolean, session: String?, nextHref: String? = null) = withContext(kotlinx.coroutines.Dispatchers.IO) {
        if (session == null || session != Api.sessionId) return@withContext
        val payload = json.encodeToString(Page.serializer(), Page(tracks, more, nextHref))
        synchronized(lock) {
            if (session == Api.sessionId) store?.edit()?.putString(key(kind, page), payload)?.apply()
        }
        Unit
    }

    suspend fun read(kind: ListKind, page: Int): Page? = withContext(kotlinx.coroutines.Dispatchers.IO) {
        val session = Api.sessionId ?: return@withContext null
        val text = store?.getString(key(kind, page), null) ?: return@withContext null
        runCatching { json.decodeFromString(Page.serializer(), text) }.getOrNull()?.takeIf { session == Api.sessionId }
    }

    internal fun updatedLikeRows(rows: List<Track>, track: Track, liked: Boolean): List<Track> =
        if (liked) (listOf(track) + rows.filterNot { it.urn == track.urn })
        else rows.filterNot { it.urn == track.urn }

    // Keep already cached pages usable after a local like/unlike. We deliberately
    // do not repaginate partial caches: doing so could skip rows on the next server page.
    fun applyLikeMutation(track: Track, liked: Boolean, session: String) = synchronized(lock) {
        if (session != Api.sessionId) return@synchronized
        val prefs = store ?: return@synchronized
        val editor = prefs.edit()
        var changed = false
        for (page in 0 until 250) {
            val raw = prefs.getString(key(ListKind.LIKES, page), null) ?: break
            val cached = runCatching { json.decodeFromString(Page.serializer(), raw) }.getOrNull() ?: continue
            val rows = updatedLikeRows(cached.tracks, track, liked && page == 0)
            if (rows != cached.tracks) {
                editor.putString(key(ListKind.LIKES, page), json.encodeToString(Page.serializer(), cached.copy(tracks = rows)))
                changed = true
            }
        }
        if (changed && session == Api.sessionId) editor.apply()
    }
}
