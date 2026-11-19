package com.couplefit.challenge

import com.couplefit.domain.model.ChallengeScoring
import com.couplefit.domain.model.ChallengeScoring.Day
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mirrors functions/test/scoring.test.ts so the in-app (Spark) scorer and the server agree. */
class ChallengeScoringTest {

    private val a = "alice"
    private val b = "bob"

    @Test
    fun `steps race sums steps inside the window only`() {
        val days = listOf(
            Day(a, "2026-11-01", 9000, 0), Day(a, "2026-11-02", 9000, 0),
            Day(b, "2026-11-01", 12000, 0), Day(a, "2026-10-31", 99999, 0)
        )
        for (type in listOf("STEPS_RACE", "TOTAL_STEPS")) {
            val s = ChallengeScoring.score(type, 50000, "2026-11-01", "2026-11-07", a, b, days, "2026-11-03")
            assertEquals(18000L, s.mine)
            assertEquals(12000L, s.partner)
            assertFalse(s.completed)
            assertNull(s.winnerUid)
        }
    }

    @Test
    fun `completes on goal and names the leader`() {
        val s = ChallengeScoring.score("STEPS_RACE", 20000, "", "", a, b, listOf(Day(a, "2026-11-01", 21000, 0), Day(b, "2026-11-01", 5000, 0)), "2026-11-01")
        assertTrue(s.completed)
        assertEquals(a, s.winnerUid)
    }

    @Test
    fun `completes after the end date and reports a tie`() {
        val s = ChallengeScoring.score("STEPS_RACE", 50000, "", "2026-11-02", a, b, listOf(Day(a, "2026-11-01", 100, 0), Day(b, "2026-11-02", 100, 0)), "2026-11-03")
        assertTrue(s.completed)
        assertEquals(ChallengeScoring.TIE, s.winnerUid)
    }

    @Test
    fun `scores the longest 30 minute active streak`() {
        val days = listOf(
            Day(a, "2026-11-01", 0, 30), Day(a, "2026-11-02", 0, 45), Day(a, "2026-11-03", 0, 10),
            Day(a, "2026-11-04", 0, 31), Day(b, "2026-11-01", 0, 60)
        )
        val s = ChallengeScoring.score("ACTIVE_MINUTES_STREAK", 7, "", "", a, b, days, "2026-11-04")
        assertEquals(2L, s.mine)
        assertEquals(1L, s.partner)
    }
}
