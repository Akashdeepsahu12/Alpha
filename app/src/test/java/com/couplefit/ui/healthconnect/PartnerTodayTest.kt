package com.couplefit.ui.healthconnect

import com.couplefit.data.local.PartnerDailyEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * UI-STALE-01: the dashboard counts only today's partner record as "today". An older record says
 * when the partner last synced and is never added to today's totals.
 */
class PartnerTodayTest {

    private val today = "2026-12-02"

    private fun row(date: String, steps: Long, mins: Long = 40L) = PartnerDailyEntity(
        id = "partner_x_$date",
        partnerId = "partner_x",
        dateStr = date,
        steps = steps,
        activeMinutes = mins,
        calories = 300L,
        avgHr = 71.0,
        avgSpo2 = null
    )

    @Test
    fun todaysRecordCounts() {
        val r = partnerToday(today = row(today, 4_200L), latest = row(today, 4_200L), todayStr = today)
        assertTrue(r.hasTodayData)
        assertEquals(4_200L, r.steps)
        assertEquals(40L, r.activeMinutes)
        assertEquals(71.0, r.avgHeartRate, 0.0)
        assertEquals(0.0, r.avgSpo2, 0.0)
        assertNull(r.lastSyncedDate)
    }

    @Test
    fun recordFromWeeksAgoIsNotToday() {
        // The emulator case: a 5,928-step record from more than a week ago was shown as today's.
        val r = partnerToday(today = null, latest = row("2026-11-20", 5_928L), todayStr = today)
        assertFalse(r.hasTodayData)
        assertEquals(0L, r.steps)
        assertEquals(0L, r.activeMinutes)
        assertEquals(0L, r.calories)
        assertEquals("2026-11-20", r.lastSyncedDate)
    }

    @Test
    fun yesterdaysRecordIsNotTodayEither() {
        val r = partnerToday(today = null, latest = row("2026-12-01", 9_000L), todayStr = today)
        assertFalse(r.hasTodayData)
        assertEquals(0L, r.steps)
        assertEquals("2026-12-01", r.lastSyncedDate)
    }

    @Test
    fun noRecordAtAll() {
        val r = partnerToday(today = null, latest = null, todayStr = today)
        assertFalse(r.hasTodayData)
        assertEquals(0L, r.steps)
        assertNull(r.lastSyncedDate)
    }

    @Test
    fun latestThatIsTodayStillCounts() {
        // The today flow can lag the one-shot latest query by an emission.
        val r = partnerToday(today = null, latest = row(today, 1_500L), todayStr = today)
        assertTrue(r.hasTodayData)
        assertEquals(1_500L, r.steps)
    }

    @Test
    fun wrongDateInTodaySlotIsIgnored() {
        val r = partnerToday(today = row("2026-11-30", 7_000L), latest = row("2026-11-30", 7_000L), todayStr = today)
        assertFalse(r.hasTodayData)
        assertEquals(0L, r.steps)
        assertEquals("2026-11-30", r.lastSyncedDate)
    }

    @Test
    fun futureDatedRecordIsNotLastSynced() {
        val r = partnerToday(today = null, latest = row("2026-12-05", 3_000L), todayStr = today)
        assertFalse(r.hasTodayData)
        assertNull(r.lastSyncedDate)
    }

    @Test
    fun syncNoteWording() {
        assertEquals("Last synced yesterday", partnerSyncNote("2026-12-01", today, Locale.US))
        assertEquals("Last synced Nov 20", partnerSyncNote("2026-11-20", today, Locale.US))
        assertEquals("Last synced Dec 30, 2025", partnerSyncNote("2025-12-30", today, Locale.US))
        assertEquals("Not synced yet", partnerSyncNote(null, today, Locale.US))
        assertEquals("Not synced yet", partnerSyncNote("not-a-date", today, Locale.US))
    }
}
