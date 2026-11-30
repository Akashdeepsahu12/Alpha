package com.couplefit.domain.repository

sealed class SyncResult {
    data class Success(val uploadedMetrics: Map<String, Any>) : SyncResult()
    object Throttled : SyncResult()
    data class Failure(val error: Throwable) : SyncResult()
}

interface SyncRepository {
    /**
     * Uploads user's daily aggregate to couples/{coupleId}/daily/{myUid_date}.
     * STRICT CONSTRAINTS:
     * - Only metrics the user has enabled sharing for in MetricSharingPreferences are included.
     * - Throttled to at most once every 15 minutes unless [force] is true.
     */
    suspend fun uploadMyDailyAggregate(
        coupleId: String,
        myUid: String,
        dateStr: String,
        force: Boolean = false
    ): SyncResult

    /**
     * Triggered on app foreground:
     * Uploads user's daily aggregate.
     */
    suspend fun syncOnAppForeground(
        coupleId: String,
        myUid: String,
        dateStr: String
    ): SyncResult

    /**
     * Removes [field] from every daily aggregate this user uploaded to couples/{coupleId}/daily,
     * so a metric whose sharing was turned off is no longer visible to the partner for past days.
     * Throws on failure.
     */
    suspend fun revokeSharedMetric(coupleId: String, myUid: String, field: String)
}
