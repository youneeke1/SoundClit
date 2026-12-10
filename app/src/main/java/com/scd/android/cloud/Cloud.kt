package com.scd.android.cloud

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.scd.android.Library
import com.scd.android.Likes
import com.scd.android.Logs
import com.scd.android.Prefs
import com.scd.android.Track
import com.scd.android.TrackUser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Прямая работа с SoundCloud через сессионный `oauth_token` из браузера.
 *
 * Официальный API требует платного тарифа, поэтому используется тот же неофициальный
 * api-v2, что и веб-плеер: `client_id` достаётся со страницы soundcloud.com, а доступ
 * даёт `oauth_token` из cookie. Всё выключено по умолчанию: [Prefs.cloudSync] ставится
 * только после явного согласия.
 */

internal class CloudError(val code: Int, message: String) : Exception(message)

@Serializable
data class CloudUser(
    val id: Long = 0,
    val urn: String = "",
    val username: String = "",
    val permalink_url: String? = null,
)

@Serializable
data class CloudPlaylist(
    val id: Long = 0,
    val urn: String = "",
    val title: String = "",
    val track_count: Int = 0,
    val permalink_url: String? = null,
)

@Serializable
internal data class CloudTrack(
    val id: Long = 0,
    val urn: String = "",
    val title: String = "",
    val duration: Long = 0,
    val full_duration: Long? = null,
    val artwork_url: String? = null,
    val permalink_url: String? = null,
    val genre: String? = null,
    val access: String? = null,
    val policy: String? = null,
    val monetization_model: String? = null,
    val user: CloudUser? = null,
) {
    fun toTrack(): Track = Track(
        id = id,
        urn = urn.ifBlank { "soundcloud:tracks:$id" },
        title = title,
        duration = duration,
        full_duration = full_duration,
        artwork_url = artwork_url,
        genre = genre,
        permalink_url = permalink_url,
        user = user?.let { TrackUser(urn = it.urn.ifBlank { "soundcloud:users:${it.id}" }, username = it.username, avatar_url = null) },
        access = access,
        policy = policy,
        monetization_model = monetization_model,
    )
}

@Serializable
internal data class LikesPage(val collection: List<CloudTrack> = emptyList(), val next_href: String? = null)

@Serializable
internal data class PlaylistsPage(val collection: List<CloudPlaylist> = emptyList(), val next_href: String? = null)

@Serializable
internal data class CloudCache(
    val liked: List<CloudTrack> = emptyList(),
    val playlists: List<CloudPlaylist> = emptyList(),
    val known: List<Long> = emptyList(),
    val at: Long = 0,
)

/** Достаёт `client_id` веб-плеера: без него api-v2 не отвечает даже с токеном. */
internal object ClientIds {
    private const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"
    private val script by lazy { Regex("""https://[a-z0-9.-]*sndcdn\.com/assets/[A-Za-z0-9._-]+\.js""") }
    private val id by lazy { Regex("""client_id\s*[:=]\s*["']([A-Za-z0-9]{32})["']""") }
    /** Страницы, с которых берём список скриптов: первая может ответить заглушкой. */
    private val pages = listOf("https://soundcloud.com/explore", "https://soundcloud.com/", "https://soundcloud.com/charts/top")
    @Volatile private var cached: String? = null

    suspend fun get(http: OkHttpClient, force: Boolean = false): String {
        cached?.takeIf { !force }?.let { return it }
        for (page in pages) {
            val html = runCatching { fetch(http, page) }.getOrNull() ?: continue
            val scripts = script.findAll(html).map { it.value }.distinct().take(4).toList()
            for (url in scripts) {
                val found = id.find(runCatching { fetch(http, url) }.getOrNull().orEmpty())?.groupValues?.get(1)
                if (found != null) {
                    cached = found
                    return found
                }
            }
        }
        cached?.let { if (!force) return it }
        throw CloudError(0, "client_id not found")
    }

    private suspend fun fetch(http: OkHttpClient, url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", UA).build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw CloudError(response.code, "HTTP ${response.code}")
            response.body?.string().orEmpty()
        }
    }
}

internal object CloudApi {
    private const val BASE = "https://api-v2.soundcloud.com"
    private const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private suspend fun request(path: String, token: String, method: String = "GET"): String =
        withContext(Dispatchers.IO) {
            val clientId = ClientIds.get(http)
            val separator = if ('?' in path) '&' else '?'
            val url = "$BASE$path${separator}client_id=$clientId&oauth_token=$token"
            val builder = Request.Builder()
                .url(url)
                .header("User-Agent", UA)
                .header("Accept", "application/json")
                .header("Authorization", "OAuth $token")
            when (method) {
                "POST" -> builder.post(ByteArray(0).toRequestBody("application/json".toMediaType()))
                "DELETE" -> builder.delete()
                else -> builder.get()
            }
            http.newCall(builder.build()).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw CloudError(response.code, "HTTP ${response.code}")
                body
            }
        }

    suspend fun me(token: String): CloudUser = json.decodeFromString(request("/me", token))

    suspend fun likes(token: String, next: String? = null): LikesPage =
        json.decodeFromString(request(next?.let { path(it) } ?: "/me/likes/tracks?limit=200&linked_partitioning=1", token))

    suspend fun playlists(token: String, next: String? = null): PlaylistsPage =
        json.decodeFromString(request(next?.let { path(it) } ?: "/me/playlists?limit=50&linked_partitioning=1", token))

    suspend fun like(token: String, id: Long) { request("/likes/tracks/$id", token, "POST") }

    suspend fun unlike(token: String, id: Long) { request("/likes/tracks/$id", token, "DELETE") }

    /** `next_href` приходит полным адресом; оставляем только путь, query добавляем сами. */
    private fun path(href: String): String {
        val withoutHost = href.removePrefix("https://api-v2.soundcloud.com").removePrefix(BASE)
        val query = withoutHost.substringAfter('?', "")
        val kept = query.split('&').filter { it.isNotBlank() && !it.startsWith("client_id=") && !it.startsWith("oauth_token=") }
        val route = withoutHost.substringBefore('?')
        return if (kept.isEmpty()) route else "$route?" + kept.joinToString("&")
    }
}

sealed interface CloudState {
    data object Off : CloudState
    data object NoToken : CloudState
    data object Checking : CloudState
    data class Ready(val name: String) : CloudState
    data class Expired(val message: String) : CloudState
    data class Error(val message: String) : CloudState
}

object Cloud {
    var state by mutableStateOf<CloudState>(CloudState.Off)
        private set
    var busy by mutableStateOf(false)
        private set
    var progress by mutableStateOf("")
        private set
    var detail by mutableStateOf("")
        private set
    var tracks by mutableStateOf<List<Track>>(emptyList())
        private set
    var playlists by mutableStateOf<List<CloudPlaylist>>(emptyList())
        private set
    var lastSync by mutableStateOf(0L)
        private set

    private val gate = Mutex()
    /** Работа идёт отдельно от экрана: закрытие окна или страницы не отменяет её. */
    private val work = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val json = Json { ignoreUnknownKeys = true }
    private var known = emptySet<Long>()
    private var file: File? = null
    private var userName = ""

    val enabled: Boolean get() = Prefs.cloudSync && Prefs.cloudToken.isNotBlank()
    val saved: Boolean get() = Prefs.cloudToken.isNotBlank()

    /** Запускает задачу в фоновой области: она не умрёт вместе с экраном. */
    fun start(action: suspend () -> Unit) {
        work.launch { action() }
    }

    fun init(context: Context) {
        file = File(context.filesDir, "cloud-sync.json")
        lastSync = Prefs.cloudLastSync
        state = when {
            Prefs.cloudToken.isBlank() -> if (Prefs.cloudSync) CloudState.NoToken else CloudState.Off
            !Prefs.cloudSync -> CloudState.Off
            else -> CloudState.Ready(userName)
        }
        val cached = runCatching { file?.takeIf { it.isFile }?.readText()?.let { json.decodeFromString<CloudCache>(it) } }.getOrNull() ?: return
        known = cached.known.toSet()
        tracks = cached.liked.map { it.toTrack() }
        playlists = cached.playlists
    }

    suspend fun connect(raw: String) {
        val token = raw.trim()
        Logs.add("cloud", "connect pressed, token length ${token.length}")
        if (token.length < 8) {
            state = CloudState.Error("short")
            Logs.add("cloud", "connect failed: token is too short")
            return
        }
        state = CloudState.Checking
        try {
            val me = CloudApi.me(token)
            Prefs.saveCloudToken(token)
            Prefs.markCloudPrompted()
            Prefs.changeCloudSync(true)
            userName = me.username
            state = CloudState.Ready(userName)
            Logs.add("cloud", "connected as ${me.username.ifBlank { me.id.toString() }}")
            sync(full = true)
        } catch (e: CloudError) {
            state = if (e.code == 401 || e.code == 403) CloudState.Expired(e.message ?: "HTTP ${e.code}")
            else CloudState.Error(e.message ?: "HTTP ${e.code}")
            Logs.add("cloud", "connect failed: ${e.code} ${e.message}")
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) {
                if (state is CloudState.Checking) {
                    state = if (Prefs.cloudToken.isBlank()) CloudState.NoToken else CloudState.Off
                }
                throw e
            }
            state = CloudState.Error(e.message ?: e.javaClass.simpleName)
            Logs.add("cloud", "connect failed: ${e.javaClass.simpleName} ${e.message?.take(80) ?: ""}")
        }
    }

    /** Включает синхронизацию по уже сохранённому токену: заново вставлять его не нужно. */
    suspend fun enable() {
        if (Prefs.cloudToken.isBlank()) {
            state = CloudState.NoToken
            Logs.add("cloud", "enable failed: no token")
            return
        }
        Prefs.changeCloudSync(true)
        Prefs.markCloudPrompted()
        state = CloudState.Ready(userName)
        Logs.add("cloud", "sync turned on")
        sync(full = true)
    }

    /** Выключает синхронизацию. Токен остаётся на устройстве, чтобы включить снова одной кнопкой. */
    fun off() {
        Prefs.changeCloudSync(false)
        state = if (Prefs.cloudToken.isBlank()) CloudState.NoToken else CloudState.Off
        detail = ""
        Logs.add("cloud", "sync turned off")
    }

    /** Удаляет сохранённый токен. */
    fun forget() {
        Prefs.changeCloudSync(false)
        Prefs.saveCloudToken("")
        userName = ""
        state = CloudState.NoToken
        detail = ""
        Logs.add("cloud", "token deleted")
    }

    fun disconnect() = off()

    suspend fun syncIfStale(maxAgeMs: Long = 15 * 60_000L) {
        if (!enabled || Prefs.offline) return
        if (System.currentTimeMillis() - lastSync < maxAgeMs) return
        runCatching { sync(full = false) }
    }

    suspend fun sync(full: Boolean) {
        if (!enabled) {
            state = if (Prefs.cloudToken.isBlank()) CloudState.NoToken else CloudState.Off
            return
        }
        val token = Prefs.cloudToken
        gate.withLock {
            busy = true
            progress = ""
            try {
                val remote = LinkedHashMap<Long, CloudTrack>()
                var next: String? = null
                var pages = 0
                do {
                    val page = CloudApi.likes(token, next)
                    page.collection.forEach { if (it.id > 0) remote[it.id] = it }
                    next = page.next_href
                    pages++
                    progress = "$pages"
                } while (next != null)
                progress = ""
                val remoteIds = remote.keys
                val localIds = Likes.urns.mapNotNull(::idOf).toSet()
                val toLike = (localIds - remoteIds).take(300)
                val toUnlike = (known - localIds).intersect(remoteIds).take(200)
                for (id in toLike) runCatching { CloudApi.like(token, id) }
                for (id in toUnlike) runCatching { CloudApi.unlike(token, id) }
                if (full) runCatching { playlists = allPlaylists(token) }.onFailure { Logs.add("cloud", "playlists: ${it.message}") }
                val ordered = remote.values.map { it.toTrack() }
                known = remoteIds + toLike - toUnlike.toSet()
                tracks = ordered
                Library.applyCloudLikes(ordered)
                state = CloudState.Ready(userName)
                lastSync = System.currentTimeMillis()
                Prefs.saveCloudLastSync(lastSync)
                detail = "${ordered.size} / ${playlists.size} / ${toLike.size}"
                save()
                Logs.add("cloud", "sync done: likes=${ordered.size} playlists=${playlists.size} pushed=${toLike.size} removed=${toUnlike.size}")
            } catch (e: CloudError) {
                state = if (e.code == 401 || e.code == 403) CloudState.Expired(e.message ?: "HTTP ${e.code}")
                else CloudState.Error(e.message ?: "HTTP ${e.code}")
                Logs.add("cloud", "sync failed: ${e.code} ${e.message}")
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                state = CloudState.Error(e.message ?: e.javaClass.simpleName)
                Logs.add("cloud", "sync failed: ${e.javaClass.simpleName} ${e.message?.take(80) ?: ""}")
            } finally {
                busy = false
                progress = ""
            }
        }
    }

    private suspend fun allPlaylists(token: String): List<CloudPlaylist> {
        val out = LinkedHashMap<Long, CloudPlaylist>()
        var next: String? = null
        do {
            val page = CloudApi.playlists(token, next)
            page.collection.forEach { if (it.id > 0) out[it.id] = it }
            next = page.next_href
        } while (next != null)
        return out.values.toList()
    }

    private fun save() {
        val target = file ?: return
        runCatching {
            target.writeText(json.encodeToString(CloudCache(known = known.toList(), at = lastSync,
                liked = tracks.map { toCloud(it) }, playlists = playlists)))
        }.onFailure { Logs.add("cloud", "cache write failed: ${it.javaClass.simpleName}") }
    }

    private fun idOf(urn: String): Long? = urn.substringAfterLast(':').toLongOrNull()

    private fun toCloud(track: Track): CloudTrack = CloudTrack(
        id = track.id.takeIf { it > 0 } ?: idOf(track.urn) ?: 0,
        urn = track.urn,
        title = track.title,
        duration = track.duration,
        full_duration = track.full_duration,
        artwork_url = track.artwork_url,
        permalink_url = track.permalink_url,
        genre = track.genre,
        user = track.user?.let { CloudUser(username = it.username, urn = it.urn.orEmpty()) },
    )

    fun clearCache() {
        tracks = emptyList()
        playlists = emptyList()
        known = emptySet()
        lastSync = 0
        Prefs.saveCloudLastSync(0)
        runCatching { file?.delete() }
    }
}
