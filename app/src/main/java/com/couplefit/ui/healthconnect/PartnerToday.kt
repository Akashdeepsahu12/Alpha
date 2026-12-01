package com.couplefit.ui.healthconnect

import com.couplefit.data.local.PartnerDailyEntity
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The partner figures the dashboard may present as "today" (UI-STALE-01).
 *
 * Only a record dated today counts. The newest older record is kept only to say when the partner
 * last synced; it is never added to today's totals. Before this, a record weeks old was shown as
 * "Together … steps today", "% of goal" and "Who's ahead".
 */
internal data class PartnerToday(
    val steps: Long = 0L,
    val activeMinutes: Long = 0L,
    val calories: Long = 0L,
    val avgHeartRate: Double = 0.0,
    val avgSpo2: Double = 0.0,
    val hasTodayData: Boolean = false,
    /** ISO date of the newest older record when there is none for today; null otherwise. */
    val lastSyncedDate: String? = null
)

internal fun partnerToday(today: PartnerDailyEntity?, latest: PartnerDailyEntity?, todayStr: String): PartnerToday {
    val todays = today?.takeIf { it.dateStr == todayStr } ?: latest?.takeIf { it.dateStr == todayStr }
    if (todays != null) {
        return PartnerToday(
            steps = todays.steps,
            activeMinutes = todays.activeMinutes,
            calories = todays.calories,
            avgHeartRate = todays.avgHr,
            avgSpo2 = todays.avgSpo2 ?: 0.0,
            hasTodayData = true
        )
    }
    // A future-dated row (clock skew) is not "last synced" either.
    return PartnerToday(lastSyncedDate = latest?.dateStr?.takeIf { it < todayStr })
}

/** What the partner tile says instead of a count: "Last synced yesterday", "Last synced Nov 20" or "Not synced yet". */
internal fun partnerSyncNote(lastSyncedDate: String?, todayStr: String, locale: Locale = Locale.getDefault()): String {
    val last = lastSyncedDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return "Not synced yet"
    val today = runCatching { LocalDate.parse(todayStr) }.getOrNull()
    if (today != null && last == today.minusDays(1)) return "Last synced yesterday"
    val pattern = if (today != null && last.year != today.year) "MMM d, yyyy" else "MMM d"
    return "Last synced " + last.format(DateTimeFormatter.ofPattern(pattern, locale))
}
