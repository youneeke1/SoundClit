package com.scd.android

import kotlinx.serialization.Serializable

@Serializable
data class CollectionSync(
    val status: String? = null,
    val lastCompletedAt: String? = null,
    val baselineGeneration: Long? = null,
    val observedAt: String? = null,
    val errorCode: String? = null,
    val retryAfterSeconds: Long? = null,
) {
    // A previous successful snapshot is useful for offline/cache fallback, but it
    // must not be presented as the current complete collection while a refresh
    // is explicitly in progress.
    val snapshotReady: Boolean
        get() = when (status?.lowercase()) {
            "refreshing" -> lastCompletedAt != null
            "ready", "synced", "pending" -> true
            else -> status == null || lastCompletedAt != null ||
                (baselineGeneration ?: 0) > 0 || observedAt != null
        }
}
