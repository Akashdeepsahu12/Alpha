package com.couplefit.data.repository

import android.content.Context
import com.couplefit.data.local.CoupleFitPreferencesDataStore
import com.couplefit.data.local.HealthDao
import com.couplefit.domain.model.PLACEHOLDER_COUPLE_ID
import com.couplefit.domain.repository.SyncRepository
import com.couplefit.domain.repository.SyncResult
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SyncRepositoryImpl @Inject constructor(
    private val healthDao: HealthDao,
    private val dataStore: CoupleFitPreferencesDataStore,
    private val firestore: FirebaseFirestore,
    @ApplicationContext private val context: Context? = null
) : SyncRepository {

    companion object {
        const val FIFTEEN_MINUTES_MS = 15 * 60 * 1000L
    }

    override suspend fun uploadMyDailyAggregate(
        coupleId: String,
        myUid: String,
        dateStr: String,
        force: Boolean
    ): SyncResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val lastSync = dataStore.getLastSyncTimestamp()
        val lastSyncDate = dataStore.getLastSyncDate()

        // 1. Enforce 15-minute throttle per day unless forced: the first upload for a new day
        // always goes through, so the partner sees today's data right after midnight.
        if (!force && lastSyncDate == dateStr && (now - lastSync < FIFTEEN_MINUTES_MS)) {
            Timber.d("Sync throttled. Last sync was ${now - lastSync} ms ago (< 15 min)")
            return@withContext SyncResult.Throttled
        }

        try {
            // 2. Fetch local aggregate from Room (SSOT)
            val aggregate = healthDao.getDailyAggregate(dateStr)

            // 3. Fetch user's sharing preferences from DataStore
            val prefs = dataStore.getSharingPreferences()

            // 4. Construct payload strictly filtering only enabled metrics (aggregates only, no raw points).
            // Disabled metrics get a delete sentinel: the write merges, so a value uploaded before
            // sharing was turned off would otherwise stay visible to the partner.
            val payload = mutableMapOf<String, Any>(
                "userId" to myUid,
                "dateStr" to dateStr,
                "lastUpdated" to now
            )

            payload["steps"] = if (prefs.shareSteps) aggregate?.totalSteps ?: 0L else FieldValue.delete()
            payload["activeMinutes"] =
                if (prefs.shareWorkouts) aggregate?.totalActiveMinutes ?: 0L else FieldValue.delete()
            payload["calories"] =
                if (prefs.shareCalories || prefs.shareWorkouts) aggregate?.totalCalories ?: 0L else FieldValue.delete()
            if (!prefs.shareHr) {
                payload["avgHr"] = FieldValue.delete()
            } else if ((aggregate?.averageHeartRate ?: 0.0) > 0.0) {
                payload["avgHr"] = aggregate!!.averageHeartRate
            }
            if (!prefs.shareSpo2) {
                payload["avgSpo2"] = FieldValue.delete()
            } else if ((aggregate?.averageOxygenSaturation ?: 0.0) > 0.0) {
                payload["avgSpo2"] = aggregate!!.averageOxygenSaturation
            }

            // 5. Upload to couples/{coupleId}/daily/{myUid_date} with explicit 15s timeout.
            // Only the couple the person currently belongs to: health data must never be written
            // into a previous couple's shared space (the rules reject it, which used to abort the
            // whole sync and leave the partner with no data at all).
            if (coupleId.isBlank() || coupleId == PLACEHOLDER_COUPLE_ID) {
                return@withContext SyncResult.Failure(IllegalStateException("No linked couple to sync with."))
            }
            val docId = "${myUid}_$dateStr"
            kotlinx.coroutines.withTimeout(15000L) {
                firestore.collection("couples")
                    .document(coupleId)
                    .collection("daily")
                    .document(docId)
                    .set(payload, SetOptions.merge())
                    .await()
            }
            Timber.d("Synced daily aggregate to couples/$coupleId/daily/$docId")

            // 6. Record last sync timestamp strictly after confirmed upload success
            dataStore.recordLastSync(now, dateStr)
            SyncResult.Success(payload)
        } catch (e: Exception) {
            Timber.e(e, "Failed to upload daily aggregate to Firestore at couples/$coupleId/daily/${myUid}_$dateStr")
            SyncResult.Failure(e)
        }
    }

    /**
     * Executes sync on app foreground (forces upload of latest Room aggregate).
     */
    override suspend fun syncOnAppForeground(
        coupleId: String,
        myUid: String,
        dateStr: String
    ): SyncResult {
        Timber.d("Executing foreground sync for couple: $coupleId, user: $myUid, date: $dateStr")
        return uploadMyDailyAggregate(coupleId, myUid, dateStr, force = true)
    }

    override suspend fun revokeSharedMetric(coupleId: String, myUid: String, field: String) {
        if (coupleId.isBlank() || coupleId == PLACEHOLDER_COUPLE_ID || myUid.isBlank()) return
        withContext(Dispatchers.IO) {
            val docs = firestore.collection("couples")
                .document(coupleId)
                .collection("daily")
                // Match on the "{uid}_" doc id prefix the rules enforce: legacy docs may lack userId.
                .orderBy(FieldPath.documentId())
                .startAt("${myUid}_")
                .endAt("${myUid}_\uf8ff")
                .get()
                .await()
                .documents
            docs.chunked(500).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { batch.update(it.reference, field, FieldValue.delete()) }
                batch.commit().await()
            }
            Timber.d("Revoked shared '$field' from ${docs.size} daily docs in couples/$coupleId")
        }
    }
}
