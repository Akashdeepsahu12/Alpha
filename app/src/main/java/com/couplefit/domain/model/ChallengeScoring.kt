package com.couplefit.domain.model

/**
 * Challenge scoring, identical to `scoreChallenge` in functions/src/index.ts.
 *
 * On the Spark plan there is no server to score challenges, so the app computes progress from
 * the couple's daily aggregates it can already read. When the Cloud Functions are deployed they
 * write the same numbers, so either source agrees.
 *
 * - STEPS_RACE / TOTAL_STEPS: cumulative steps inside the challenge window.
 * - ACTIVE_MINUTES_STREAK: longest run of consecutive recorded days with >= 30 active minutes.
 * A challenge completes when either person reaches the goal or the end date has passed.
 */
object ChallengeScoring {

    data class Day(val uid: String, val date: String, val steps: Long, val activeMinutes: Long)

    data class Score(val mine: Long, val partner: Long, val completed: Boolean, val winnerUid: String?)

    const val TIE = "TIE"
    private const val STREAK_MINUTES = 30L

    fun score(
        type: String,
        goal: Long,
        start: String,
        end: String,
        myUid: String,
        partnerUid: String,
        days: List<Day>,
        today: String
    ): Score {
        val inWindow = days.filter { (start.isBlank() || it.date >= start) && (end.isBlank() || it.date <= end) }
        fun progressOf(uid: String): Long {
            val mine = inWindow.filter { it.uid == uid }.sortedBy { it.date }
            return if (type == "ACTIVE_MINUTES_STREAK") {
                var run = 0L
                var best = 0L
                mine.forEach { d ->
                    run = if (d.activeMinutes >= STREAK_MINUTES) run + 1 else 0L
                    best = maxOf(best, run)
                }
                best
            } else {
                mine.sumOf { it.steps }
            }
        }
        val me = progressOf(myUid)
        val partner = progressOf(partnerUid)
        val completed = me >= goal || partner >= goal || (end.isNotBlank() && today > end)
        val winner = when {
            !completed -> null
            me > partner -> myUid
            partner > me -> partnerUid
            else -> TIE
        }
        return Score(me, partner, completed, winner)
    }
}
