package com.couplefit.data.remote

import com.couplefit.data.model.SharingPreferences
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Privacy contract for the shared daily aggregate. It only builds payloads; the single upload
 * path is SyncRepositoryImpl (couples/{coupleId}/daily/{uid}_{date}).
 */
@Singleton
class FirebaseSyncManager @Inject constructor() {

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
}
