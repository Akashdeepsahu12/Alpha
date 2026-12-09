package com.couplefit.ui.settings

import com.couplefit.data.local.MetricSharingPreferences
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pure rules behind the Settings redesign (Phase 84): tab names, motion direction, sharing count, labels. */
class SettingsModelTest {

    @Test fun `tabs are the four short names in order`() =
        assertEquals(listOf("Couple", "Sync", "Display", "Privacy"), SettingsHub.entries.map { it.label })

    @Test fun `slide direction follows tab order`() {
        assertEquals(1, hubSlideDirection(SettingsHub.PARTNERSHIP, SettingsHub.PRIVACY))
        assertEquals(-1, hubSlideDirection(SettingsHub.PRIVACY, SettingsHub.HEALTH_SYNC))
        assertEquals(0, hubSlideDirection(SettingsHub.EXPERIENCE, SettingsHub.EXPERIENCE))
    }

    @Test fun `shared flags follow the five switches`() {
        val p = MetricSharingPreferences(
            shareSteps = true, shareWorkouts = false, shareCalories = true, shareHr = true, shareSpo2 = false
        )
        assertEquals(listOf(true, false, true, true, false), p.sharedFlags())
        assertEquals(3, MetricSharingPreferences().sharedFlags().count { it })
    }

    @Test fun `sync label covers syncing, never and a time today`() {
        val zone = ZoneOffset.UTC
        val today = LocalDate.now(zone)
        val now = today.atTime(18, 0).toInstant(zone)
        val f = DateTimeFormatter.ofPattern("h:mm a", Locale.US).withZone(zone)
        val earlierToday = today.atTime(0, 13).toInstant(zone)
        assertEquals("Syncing…", settingsSyncLabel(true, earlierToday, f, now, zone, Locale.US))
        assertEquals("Not synced yet", settingsSyncLabel(false, null, f, now, zone, Locale.US))
        assertEquals("Synced 12:13 AM", settingsSyncLabel(false, earlierToday, f, now, zone, Locale.US))
    }

    @Test fun `sync label dates a sync from an earlier day`() {
        val zone = ZoneOffset.UTC
        val today = LocalDate.now(zone)
        val now = today.atTime(18, 0).toInstant(zone)
        val f = DateTimeFormatter.ofPattern("h:mm a", Locale.US).withZone(zone)
        val yesterday = today.minusDays(1).atTime(9, 41).toInstant(zone)
        assertEquals("Last synced yesterday", settingsSyncLabel(false, yesterday, f, now, zone, Locale.US))
        val older = today.minusDays(10)
        val date = older.format(DateTimeFormatter.ofPattern(if (older.year == today.year) "MMM d" else "MMM d, yyyy", Locale.US))
        assertEquals("Last synced $date", settingsSyncLabel(false, older.atTime(9, 41).toInstant(zone), f, now, zone, Locale.US))
    }

    @Test fun `tab resize settles without a visible bounce`() {
        val damping = hubResizeSpring<Float>().dampingRatio.toDouble()
        // A spring's first overshoot as a share of the move: e^(-ζπ / √(1 − ζ²)); none once ζ ≥ 1.
        val overshoot = if (damping >= 1.0) 0.0 else exp(-damping * PI / sqrt(1 - damping * damping))
        assertTrue("the tab container overshoots by ${overshoot * 100} %", overshoot <= 0.01)
    }

    @Test fun `avatar initial is the first letter`() {
        assertEquals("T", avatarInitial("TaleOrbit"))
        assertEquals("A", avatarInitial("  akash"))
        assertEquals("?", avatarInitial(""))
        assertEquals("?", avatarInitial(null))
        assertEquals("É", avatarInitial("élan"))
    }

    @Test fun `heartbeat runs flat to flat with one spike`() {
        assertEquals(0f to 0.5f, HeartbeatPoints.first())
        assertEquals(1f to 0.5f, HeartbeatPoints.last())
        assertTrue(HeartbeatPoints.zipWithNext().all { (a, b) -> b.first >= a.first })
        assertTrue(HeartbeatPoints.minOf { it.second } < 0.15f)
        assertTrue(HeartbeatPoints.maxOf { it.second } > 0.8f)
    }

    @Test fun `tab bar drops to two rows when labels don't fit`() {
        assertEquals(1, hubBarRowCount(400f, listOf(60f, 40f, 70f, 65f), 12f)) // widest needs 94 of 100
        assertEquals(2, hubBarRowCount(400f, listOf(60f, 40f, 90f, 65f), 12f)) // widest needs 114 of 100
    }

    @Test fun `hero core keeps the text on ink and the avatar row on colour`() {
        for (top in listOf(0.3f, 0.45f, 0.6f)) {
            val b = heroCoreBounds(top)
            assertTrue("text top-left at $top", inkAt(b, 0.04f, top) >= 0.5f)
            assertTrue("text top-right at $top", inkAt(b, 0.96f, top) >= 0.5f)
            assertTrue("text bottom at $top", inkAt(b, 0.04f, top + 0.4f) >= 0.5f)
            assertTrue("heartbeat row at $top", inkAt(b, 0.5f, top - 0.2f) <= 0.15f)
        }
    }

    /** AuraCard's core (drawAuraCore): solid ink out to 42% of the ellipse radius, then fading to clear. */
    private fun inkAt(b: FloatArray, x: Float, y: Float): Float {
        val dx = (x - (b[0] + b[2]) / 2f) / ((b[2] - b[0]) / 2f)
        val dy = (y - (b[1] + b[3]) / 2f) / ((b[3] - b[1]) / 2f)
        return (1f - (sqrt(dx * dx + dy * dy) - 0.42f) / 0.58f).coerceIn(0f, 1f)
    }
}
