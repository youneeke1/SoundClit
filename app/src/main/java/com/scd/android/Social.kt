package com.scd.android

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

fun scIdOf(urn: String?): String? {
    val raw = urn?.trim().orEmpty()
    if (raw.isEmpty()) return null
    if (raw.all { it.isDigit() }) return raw
    return raw.substringAfterLast(':').takeIf { it.isNotEmpty() && it.all { c -> c.isDigit() } }
}

val Track.hidden: Boolean get() = Dislikes.isDisliked(urn) || BlockedArtists.blocks(this)

object BlockedArtists {
    private lateinit var sp: SharedPreferences
    private val json = Json { ignoreUnknownKeys = true }
    private const val KEY = "entries"

    var entries by mutableStateOf<List<BlockedArtist>>(emptyList())
        private set

    private var indexed: List<BlockedArtist>? = null
    private var users: Set<String> = emptySet()
    private var artists: Set<String> = emptySet()

    fun init(context: Context) {
        sp = context.getSharedPreferences("blocked_artists", Context.MODE_PRIVATE)
        entries = sp.getString(KEY, null)
            ?.let { runCatching { json.decodeFromString(ListSerializer(BlockedArtist.serializer()), it) }.getOrNull() }
            .orEmpty()
    }

    private fun save(list: List<BlockedArtist>) {
        entries = list
        if (::sp.isInitialized) runCatching { sp.edit().putString(KEY, json.encodeToString(ListSerializer(BlockedArtist.serializer()), list)).apply() }
    }

    fun reset() = save(emptyList())

    suspend fun refresh() {
        if (Prefs.userUrn == null || Prefs.offline) return
        runCatching { Api.blockedArtists() }.onSuccess { save(it) }
    }

    private fun index() {
        val current = entries
        if (current === indexed) return
        val u = HashSet<String>()
        val a = HashSet<String>()
        for (e in current) {
            if (e.kind == "artist") a.add(e.id) else u.add(e.id)
            u.addAll(e.sc_user_ids)
        }
        users = u
        artists = a
        indexed = current
    }

    fun blocks(t: Track): Boolean {
        if (entries.isEmpty()) return false
        index()
        scIdOf(t.user?.urn)?.let { if (it in users) return true }
        val e = t.enrichment ?: return false
        e.primary_artist?.let { p ->
            if (p.id in artists) return true
            if (scIdOf(p.sc_user_id)?.let { it in users } == true) return true
        }
        return e.participants.any { it.artist.id in artists }
    }

    fun isBlocked(kind: String, id: String): Boolean = entries.any { it.kind == kind && it.id == id }

    fun userTarget(urn: String, name: String, avatar: String?): BlockedArtist? {
        val id = scIdOf(urn) ?: return null
        return BlockedArtist("user", id, name, avatar, listOf(id))
    }

    fun artistTarget(a: CatalogArtist) = BlockedArtist("artist", a.id, a.name, a.avatar_url, a.mainScUsers)

    fun targets(t: Track): List<BlockedArtist> {
        val out = mutableListOf<BlockedArtist>()
        t.catalogArtist?.let { p ->
            out += BlockedArtist("artist", p.id, p.name, p.avatar_url, listOfNotNull(scIdOf(p.sc_user_id)))
        }
        val u = t.user
        if (u?.urn != null) {
            userTarget(u.urn, u.username, u.avatar_url)?.let { up ->
                if (out.none { up.id in it.sc_user_ids }) out += up
            }
        }
        return out
    }

    suspend fun block(entry: BlockedArtist): Boolean = withContext(NonCancellable) {
        val before = entries
        save(before.filterNot { it.kind == entry.kind && it.id == entry.id } + entry)
        val ok = runCatching { Api.blockArtist(entry) }.isSuccess
        if (!ok) save(before)
        if (ok) Logs.add("block", "${entry.kind} ${entry.name.take(30)}")
        ok
    }

    suspend fun unblock(kind: String, id: String): Boolean = withContext(NonCancellable) {
        val before = entries
        save(before.filterNot { it.kind == kind && it.id == id })
        val ok = runCatching { Api.unblockArtist(kind, id) }.isSuccess
        if (!ok) save(before)
        ok
    }
}

object Follows {
    private val state = mutableStateMapOf<String, Boolean>()
    private val busy = mutableStateMapOf<String, Boolean>()

    fun isFollowing(urn: String): Boolean? = state[urn]

    fun isBusy(urn: String): Boolean = busy[urn] == true

    fun canFollow(urn: String): Boolean {
        val me = Prefs.userUrn ?: return false
        return !Prefs.offline && scIdOf(me) != scIdOf(urn)
    }

    suspend fun load(urn: String) {
        val me = Prefs.userUrn ?: return
        if (!canFollow(urn)) return
        runCatching { Api.isFollowing(me, urn) }.onSuccess { state[urn] = it }
    }

    suspend fun toggle(urn: String): Boolean = withContext(NonCancellable) {
        val next = state[urn] != true
        state[urn] = next
        busy[urn] = true
        val ok = runCatching { if (next) Api.follow(urn) else Api.unfollow(urn) }.isSuccess
        if (!ok) state[urn] = !next
        busy.remove(urn)
        ok
    }
}

object DiscordInfo {
    var link by mutableStateOf<DiscordLink?>(null)
        private set
    var loaded by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    fun reset() {
        link = null
        loaded = false
        failed = false
    }

    suspend fun load() {
        if (Prefs.userUrn == null || Prefs.offline) return
        runCatching { Api.paySubscription() }
            .onSuccess {
                link = it.discord
                loaded = true
                failed = false
            }
            .onFailure { failed = true }
    }
}

fun isScUrn(urn: String?): Boolean = urn != null && urn.startsWith("soundcloud:")

val Track.external: Boolean get() = !isScUrn(urn)
