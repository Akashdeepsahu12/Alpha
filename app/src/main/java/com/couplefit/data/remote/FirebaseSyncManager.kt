package com.couplefit.data.remote

import android.util.Log
import com.couplefit.data.model.HealthSnapshot
import com.couplefit.data.model.SharingPreferences
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.text.SimpleDateFormat
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirebaseSyncManager(
    private val firestore: FirebaseFirestore? = null
) {
    @Inject
    constructor() : this(
        try {
            FirebaseFirestore.getInstance()
        } catch (e: Exception) {
            null
        }
    )

    /**
     * Builds a sanitized, aggregate-only Firestore payload.
     * STRICT PRIVACY RULES:
     * - Every metric respects its per-metric toggle in SharingPreferences.
     * - Only daily aggregated metrics are included.
     * - Raw biometric/vital samples (heart rate or SpO2 points) are NEVER uploaded.
     */
    fun prepareDailyAggregatePayload(
        userId: String,
        dateStr: String,
        steps: Long,
        activeMinutes: Long,
        calories: Long,
        averageHeartRate: Double,
        averageOxygenSaturation: Double,
        prefs: SharingPreferences
    ): Map<String, Any> {
        val payload = mutableMapOf<String, Any>()
        payload["userId"] = userId
        payload["dateStr"] = dateStr
        payload["updatedAt"] = System.currentTimeMillis()

        // 1. Steps
        if (prefs.shareSteps) {
            payload["steps"] = steps
        }

        // 2. Active minutes & Calories (Workouts)
        if (prefs.shareWorkouts) {
            payload["activeMinutes"] = activeMinutes
            payload["calories"] = calories
        }

        // 3. Heart Rate (Daily Aggregate ONLY - never raw points)
        if (prefs.shareHR && averageHeartRate > 0.0) {
            payload["averageHeartRate"] = averageHeartRate
        }

        // 4. Oxygen Saturation SpO2 (Daily Aggregate ONLY - never raw points)
        if (prefs.shareSpO2 && averageOxygenSaturation > 0.0) {
            payload["averageOxygenSaturation"] = averageOxygenSaturation
        }

        return payload
    }

    /**
     * Backwards-compatible overload for HealthSnapshot
     */
    fun syncHealthSnapshot(snapshot: HealthSnapshot, prefs: SharingPreferences) {
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(snapshot.date)
        val payload = prepareDailyAggregatePayload(
            userId = snapshot.userId,
            dateStr = dateStr,
            steps = snapshot.steps.toLong(),
            activeMinutes = snapshot.activeMinutes.toLong(),
            calories = snapshot.activeCalories.toLong(),
            averageHeartRate = snapshot.averageHeartRate ?: 0.0,
            averageOxygenSaturation = snapshot.averageOxygenSaturation ?: 0.0,
            prefs = prefs
        )

        // Only push if there are shared metrics beyond the metadata
        if (payload.keys.any { it !in setOf("userId", "dateStr", "updatedAt") }) {
            uploadPayload(snapshot.userId, dateStr, payload)
        }
    }

    private fun uploadPayload(userId: String, dateStr: String, payload: Map<String, Any>) {
        val db = firestore ?: run {
            try {
                Log.w(TAG, "Firestore is not available (mock/testing environment)")
            } catch (_: Exception) {}
            return
        }

        db.collection("users")
            .document(userId)
            .collection("sharedView")
            .document(dateStr)
            .set(payload, SetOptions.merge())
            .addOnSuccessListener {
                try {
                    Log.d(TAG, "Successfully synced daily aggregate to Firestore for date: $dateStr")
                } catch (_: Exception) {}
            }
            .addOnFailureListener { e ->
                try {
                    Log.e(TAG, "Failed to sync daily aggregate to Firestore", e)
                } catch (_: Exception) {}
            }
    }

    companion object {
        private const val TAG = "FirebaseSyncManager"
    }
}
