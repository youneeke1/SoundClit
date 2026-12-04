package com.scd.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.prefs.Preferences

data class MusicItem(
    val urn: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val artwork: String?,
    val permalink: String?,
    val access: String? = null,
)

data class OwnedPlaylist(val urn: String, val title: String, val trackCount: Int, val sharing: String)

object SoundCloudGateway {
    private const val API = "https://api.scnative.dev"
    private val API_HOSTS = listOf(API, "https://api.r1.relay.scnative.dev", "https://api.r2.relay.scnative.dev", "https://api.r3.relay.scnative.dev", "https://api.r4.relay.scnative.dev")
    private val prefs = Preferences.userRoot().node("app/soundclit")
    private val http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()
    @Volatile private var sessionId: String? = prefs.get("session_id", null)

    fun hasSession() = !sessionId.isNullOrBlank()
    fun accountLabel() = if (hasSession()) prefs.get("username", "Connected session") else "Not connected"
    fun clearSession() { sessionId = null; prefs.remove("session_id"); prefs.remove("username") }

    private fun enc(s: String) = URLEncoder.encode(s, Charsets.UTF_8)
    private suspend fun request(path: String, fresh: Boolean = false): JsonElement = withContext(Dispatchers.IO) {
        var lastFailure: Exception? = null
        for (host in API_HOSTS) {
            try {
                val builder = HttpRequest.newBuilder(URI.create(host + path))
                    .timeout(Duration.ofSeconds(45))
                    .header("Accept", "application/json")
                    .header("User-Agent", "SoundClit-Desktop/0.2")
                    .GET()
                sessionId?.let { builder.header("x-session-id", it) }
                if (fresh) builder.header("Cache-Control", "no-cache")
                val response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString())
                if (response.statusCode() in 200..299) return@withContext Json.parseToJsonElement(response.body())
                val failure = IllegalStateException("SoundClit API HTTP ${response.statusCode()}: ${response.body().take(220)}")
                if (response.statusCode() in 400..499) throw failure
                lastFailure = failure
            } catch (e: Exception) {
                if (e is IllegalStateException && e.message?.startsWith("SoundClit API HTTP 4") == true) throw e
                lastFailure = e
            }
        }
        throw IllegalStateException("All SoundClit API nodes failed: ${lastFailure?.message ?: "network unavailable"}", lastFailure)
    }

    private suspend fun mutate(method: String, path: String, payload: String): JsonElement = withContext(Dispatchers.IO) {
        check(hasSession()) { "Connect your SoundCloud account first." }
        var lastFailure: Exception? = null
        for (host in API_HOSTS) {
            try {
                val builder = HttpRequest.newBuilder(URI.create(host + path))
                    .timeout(Duration.ofSeconds(45))
                    .header("Accept", "application/json")
                    .header("Content-Type", "application/json")
                    .header("User-Agent", "SoundClit-Desktop/0.2")
                    .header("x-session-id", sessionId!!)
                    .method(method, HttpRequest.BodyPublishers.ofString(payload))
                val response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString())
                if (response.statusCode() in 200..299) {
                    return@withContext response.body().takeIf { it.isNotBlank() }?.let { Json.parseToJsonElement(it) } ?: JsonNull
                }
                val failure = IllegalStateException("SoundClit API HTTP ${response.statusCode()}: ${response.body().take(180)}")
                if (response.statusCode() in 400..499) throw failure
                lastFailure = failure
            } catch (e: Exception) {
                if (e is IllegalStateException && e.message?.startsWith("SoundClit API HTTP 4") == true) throw e
                lastFailure = e
            }
        }
        throw IllegalStateException("All SoundClit API nodes failed: ${lastFailure?.message ?: "network unavailable"}", lastFailure)
    }

    suspend fun createPlaylist(title: String, sharing: String): OwnedPlaylist? {
        val payload = buildJsonObject {
            put("playlist", buildJsonObject { put("title", title); put("sharing", sharing) })
        }.toString()
        val result = mutate("POST", "/playlists", payload)
        val obj = result as? JsonObject ?: return null
        val urn = obj["urn"]?.jsonPrimitive?.contentOrNull ?: return null
        return OwnedPlaylist(urn, title, 0, sharing)
    }

    suspend fun setPlaylistSharing(urn: String, sharing: String) {
        mutate("PUT", "/playlists/${enc(urn)}/sharing", buildJsonObject { put("sharing", sharing) }.toString())
    }

    suspend fun beginLogin(): Pair<String, String> {
        val json = request("/auth/login", true).jsonObject
        val url = json["url"]?.jsonPrimitive?.content ?: error("Login URL missing")
        val id = json["loginRequestId"]?.jsonPrimitive?.content ?: error("Login request ID missing")
        return url to id
    }

    suspend fun pollLogin(id: String): String? {
        val json = request("/auth/login/status?id=${enc(id)}", true).jsonObject
        val sid = json["sessionId"]?.jsonPrimitive?.contentOrNull
        if (!sid.isNullOrBlank()) {
            sessionId = sid
            prefs.put("session_id", sid)
            val username = json["username"]?.jsonPrimitive?.contentOrNull ?: "SoundCloud account"
            prefs.put("username", username)
            return username
        }
        val state = json["status"]?.jsonPrimitive?.contentOrNull ?: "pending"
        val authError = json["error"]?.jsonPrimitive?.contentOrNull
        if (state == "failed" || state == "expired" || state == "error" || !authError.isNullOrBlank()) {
            throw IllegalStateException(authError ?: if (state == "expired") "SoundCloud sign-in link expired" else "SoundCloud sign-in failed")
        }
        return null
    }

    suspend fun searchTracks(query: String): List<MusicItem> {
        if (query.isBlank()) return emptyList()
        val root = request("/tracks?limit=50&page=0&q=${enc(query)}").jsonObject
        return root["collection"]?.jsonArray?.mapNotNull { parseTrack(it) } ?: emptyList()
    }

    suspend fun wave(): List<MusicItem> {
        // The mobile API returns WaveRec(id: JsonPrimitive, track: Track?).
        // Keep the inline track when present and hydrate missing IDs individually.
        val root = request("/recommendations/wave?limit=50", true).jsonObject
        val records = root["tracks"]?.jsonArray ?: return emptyList()
        val inline = LinkedHashMap<String, MusicItem>()
        val ids = ArrayList<String>()
        records.forEach { record ->
            val obj = record.jsonObject
            obj["track"]?.let(::parseTrack)?.let { inline[it.urn.substringAfterLast(':')] = it }
            val rawId = obj["id"]?.jsonPrimitive?.contentOrNull
            if (!rawId.isNullOrBlank()) ids += rawId.substringAfterLast(':')
        }
        val missing = ids.distinct().filterNot { it in inline }
        val hydrated = missing.mapNotNull { id ->
            runCatching {
                parseTrack(request("/tracks/${enc("soundcloud:tracks:$id")}", true))
            }.getOrNull()
        }.associateBy { it.urn.substringAfterLast(':') }
        val byId = inline + hydrated
        return ids.mapNotNull { byId[it] }.distinctBy { it.urn }
    }

    suspend fun resolvePlayableUrl(track: MusicItem): String {
        val id = enc(track.urn)
        val sid = sessionId
        var lastFailure: Exception? = null
        for (host in listOf("https://stream.scnative.dev", "https://stream.r1.relay.scnative.dev", "https://stream.r2.relay.scnative.dev", "https://stream.r3.relay.scnative.dev", "https://stream.r4.relay.scnative.dev")) {
            try {
                val url = "$host/download/$id" + (sid?.let { "?session_id=${enc(it)}" } ?: "")
                val builder = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(45))
                    .header("Accept", "application/json")
                    .header("User-Agent", "SoundClit-Desktop/0.2")
                    .GET()
                sid?.let { builder.header("x-session-id", it) }
                val response = withContext(Dispatchers.IO) { http.send(builder.build(), HttpResponse.BodyHandlers.ofString()) }
                if (response.statusCode() !in 200..299) {
                    val failure = IllegalStateException("Stream resolver HTTP ${response.statusCode()}: ${response.body().take(180)}")
                    if (response.statusCode() in 400..499) throw failure
                    lastFailure = failure
                    continue
                }
                val candidates = Json.parseToJsonElement(response.body()).jsonObject["candidates"]?.jsonArray.orEmpty()
                val progressive = candidates.mapNotNull { element ->
                    val candidate = element.jsonObject
                    val kind = candidate["kind"]?.jsonPrimitive?.contentOrNull
                    val quality = candidate["quality"]?.jsonPrimitive?.contentOrNull
                    val stream = candidate["url"]?.jsonPrimitive?.contentOrNull
                    if (kind == "progressive" && !stream.isNullOrBlank() && quality != "lq") stream else null
                }
                return progressive.firstOrNull() ?: throw IllegalStateException("No supported progressive audio stream is available for this track.")
            } catch (e: Exception) {
                if (e is IllegalStateException && e.message?.startsWith("Stream resolver HTTP 4") == true) throw e
                lastFailure = e
            }
        }
        throw IllegalStateException("All stream nodes failed: ${lastFailure?.message ?: "network unavailable"}", lastFailure)
    }

    private suspend fun collectPagedTracks(firstPath: String, routeAllowed: (String) -> Boolean): List<MusicItem> {
        val out = LinkedHashMap<String, MusicItem>()
        val seen = HashSet<String>()
        var path: String? = firstPath
        repeat(100) {
            val current = path ?: return out.values.toList()
            val root = request(current, true).jsonObject
            root["collection"]?.jsonArray?.forEach { element ->
                parseTrack(element)?.let { out[it.urn] = it }
            }
            val next = root["next_href"]?.jsonPrimitive?.contentOrNull
            if (next.isNullOrBlank()) return out.values.toList()
            val uri = URI.create(next)
            val nextPath = (uri.rawPath ?: "/") + (uri.rawQuery?.let { "?$it" } ?: "")
            require(routeAllowed(uri.rawPath ?: "")) { "Unexpected track pagination URL" }
            if (!seen.add(nextPath)) return out.values.toList()
            path = nextPath
        }
        return out.values.toList()
    }

    suspend fun likedTracks(): List<MusicItem> {
        check(hasSession()) { "Connect your SoundCloud account first." }
        return collectPagedTracks("/me/likes/tracks?limit=50&page=0&linked_partitioning=true") {
            it == "/me/likes/tracks" || (it.startsWith("/users/") && it.endsWith("/likes/tracks"))
        }
    }

    suspend fun playlistTracks(urn: String): List<MusicItem> {
        check(hasSession()) { "Connect your SoundCloud account first." }
        val route = "/playlists/${enc(urn)}/tracks"
        return collectPagedTracks("$route?limit=50&page=0") { it == route }
    }


    suspend fun myPlaylists(): List<OwnedPlaylist> {
        check(hasSession()) { "Connect your SoundCloud account first." }
        val out = LinkedHashMap<String, OwnedPlaylist>()
        var page = 0
        var next: String? = null
        val seen = HashSet<String>()
        repeat(100) {
            val root = if (next == null) request("/me/playlists?show_tracks=false&linked_partitioning=true&limit=50&page=$page", true)
                else {
                    val nextUri = URI.create(next!!)
                    val path = (nextUri.rawPath ?: "/") + (nextUri.rawQuery?.let { "?$it" } ?: "")
                    require(path.startsWith("/me/playlists") || path.startsWith("/playlists")) { "Unexpected playlist cursor" }
                    request(path, true)
                }
            val obj = root.jsonObject
            obj["collection"]?.jsonArray?.forEach { el ->
                val p = el.jsonObject
                val urn = p["urn"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                out[urn] = OwnedPlaylist(
                    urn,
                    p["title"]?.jsonPrimitive?.contentOrNull ?: "Untitled playlist",
                    p["track_count"]?.jsonPrimitive?.intOrNull ?: p["tracks"]?.jsonArray?.size ?: 0,
                    p["sharing"]?.jsonPrimitive?.contentOrNull ?: "unknown"
                )
            }
            next = obj["next_href"]?.jsonPrimitive?.contentOrNull
            if (next.isNullOrBlank() || !seen.add(next!!)) return out.values.toList()
            page++
        }
        return out.values.toList()
    }

    private fun parseTrack(el: JsonElement): MusicItem? = runCatching {
        val o = el.jsonObject
        val user = o["user"]?.jsonObject
        MusicItem(
            urn = o["urn"]?.jsonPrimitive?.content ?: return null,
            title = o["title"]?.jsonPrimitive?.contentOrNull ?: "Untitled",
            artist = user?.get("username")?.jsonPrimitive?.contentOrNull ?: "Unknown artist",
            durationMs = o["full_duration"]?.jsonPrimitive?.longOrNull ?: o["duration"]?.jsonPrimitive?.longOrNull ?: 0L,
            artwork = o["artwork_url"]?.jsonPrimitive?.contentOrNull,
            permalink = o["permalink_url"]?.jsonPrimitive?.contentOrNull,
            access = o["access"]?.jsonPrimitive?.contentOrNull
        )
    }.getOrNull()
}
