package com.couplefit.ui.trends

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.couplefit.data.local.CoupleFitPreferencesDataStore
import com.couplefit.data.local.HealthDao
import com.couplefit.data.local.PartnerDailyEntity
import com.couplefit.data.remote.FirebaseAuthManager
import com.couplefit.domain.model.PLACEHOLDER_PARTNER_ID
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.min

data class StepPoint(val date: LocalDate, val you: Long?, val partner: Long?)

data class TimeHorizonData(
    val horizon: String, // "Day", "Week", "Month", "Year"
    val daysCount: Int,
    val combinedSteps: Long = 0L,
    val combinedGoal: Long = 20_000L,
    val userSteps: Long = 0L,
    val userGoal: Long = 10_000L,
    val userDailyAvg: Long = 0L,
    val userActiveMins: Long = 0L,
    val userCalories: Long = 0L,
    val partnerSteps: Long = 0L,
    val partnerGoal: Long = 10_000L,
    val partnerDailyAvg: Long = 0L,
    val partnerActiveMins: Long = 0L,
    val partnerCalories: Long = 0L,
    val userSplitPercent: Int = 50,
    val partnerSplitPercent: Int = 50,
    val synchronyPercent: Int = 100,
    val totalActiveMins: Long = 0L,
    val totalCalories: Long = 0L,
    val points: List<StepPoint> = emptyList()
)

data class HealthTrendsUiState(
    val partnerName: String = "Partner",
    val dayData: TimeHorizonData = TimeHorizonData("Day", 1),
    val weekData: TimeHorizonData = TimeHorizonData("Week", 7, combinedGoal = 140_000L, userGoal = 70_000L, partnerGoal = 70_000L),
    val monthData: TimeHorizonData = TimeHorizonData("Month", 30, combinedGoal = 600_000L, userGoal = 300_000L, partnerGoal = 300_000L),
    val yearData: TimeHorizonData = TimeHorizonData("Year", 365, combinedGoal = 7_300_000L, userGoal = 3_650_000L, partnerGoal = 3_650_000L),
    val isLoading: Boolean = true
)

@HiltViewModel
class HealthTrendsViewModel @Inject constructor(
    private val healthDao: HealthDao,
    private val authManager: FirebaseAuthManager,
    private val preferencesDataStore: CoupleFitPreferencesDataStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(HealthTrendsUiState())
    val uiState: StateFlow<HealthTrendsUiState> = _uiState.asStateFlow()
    private val today = MutableStateFlow(LocalDate.now())

    fun refreshDate() {
        today.value = LocalDate.now()
    }

    init {
        observePartnerName()
        observeTelemetryAggregates()
    }

    private fun observePartnerName() {
        viewModelScope.launch {
            preferencesDataStore.partnerNameFlow.collectLatest { name ->
                val resolved = name?.takeIf { it.isNotBlank() && it != com.couplefit.domain.model.PARTNER_FALLBACK_NAME }
                    ?: com.couplefit.domain.model.PARTNER_FALLBACK_NAME
                // Atomic: the horizon collector writes the same state from another coroutine.
                _uiState.update { it.copy(partnerName = resolved) }
            }
        }
    }

    private fun observeTelemetryAggregates() {
        viewModelScope.launch {
            combine(authManager.observeUserSession(), today) { session, date ->
                val partnerId = session?.takeIf { it.isLinked }?.partnerId?.takeUnless { it == PLACEHOLDER_PARTNER_ID }
                Triple(session?.uid, partnerId, date)
            }.distinctUntilChanged().collectLatest { (_, partnerId, date) ->
                _uiState.update { HealthTrendsUiState(partnerName = it.partnerName) }
                loadAllHorizons(partnerId, date)
            }
        }
    }

    /**
     * Collects in the caller's coroutine, so collectLatest cancels it when the session changes.
     * It used to launch a fresh collector per emission and never stop the old ones, so a collector
     * for an earlier partner id (the placeholder at cold start) kept overwriting the trends.
     */
    private suspend fun loadAllHorizons(partnerId: String?, today: LocalDate) {
        val yearStart = today.minusDays(364).toString()
        val yearEnd = today.toString()
        // A blank partner ID is a wildcard in HealthDao.
        val partnerRows = if (partnerId == null) flowOf(emptyList<PartnerDailyEntity>())
        else healthDao.getPartnerDailyBetweenFlow(partnerId, yearStart, yearEnd)

        combine(
            healthDao.getDailyAggregatesBetweenFlow(yearStart, yearEnd),
            partnerRows
        ) { myHistory, partnerHistory ->
            val mine = myHistory.associateBy { it.dateStr }
            val theirs = partnerHistory.associateBy { it.dateStr }
            val days = List(365) { i ->
                val date = today.minusDays(364L - i)
                val key = date.toString()
                StepPoint(date, mine[key]?.totalSteps, theirs[key]?.steps)
            }
            fun horizon(label: String, count: Int): TimeHorizonData {
                val window = days.takeLast(count)
                return computeHorizonData(label, window, myHistory, partnerHistory)
            }
            HealthTrendsUiState(
                dayData = horizon("Day", 1),
                weekData = horizon("Week", 7),
                monthData = horizon("Month", 30),
                yearData = horizon("Year", 365),
                isLoading = false
            )
        }.collect { data -> _uiState.update { data.copy(partnerName = it.partnerName) } }
    }

    private fun computeHorizonData(
        horizon: String,
        days: List<StepPoint>,
        myHistory: List<com.couplefit.data.local.HealthDailyAggregateEntity>,
        partnerHistory: List<PartnerDailyEntity>
    ): TimeHorizonData {
        val daysCount = days.size
        val startDate = days.first().date.toString()
        val endDate = days.last().date.toString()
        val userGoal = daysCount * 10_000L
        val points = if (horizon != "Year") days else {
            days.groupBy { YearMonth.from(it.date) }.values.map { month ->
                StepPoint(
                    month.first().date,
                    month.mapNotNull { it.you }.takeIf { it.isNotEmpty() }?.sum(),
                    month.mapNotNull { it.partner }.takeIf { it.isNotEmpty() }?.sum()
                )
            }
        }
        val filteredMy = myHistory.filter { it.dateStr in startDate..endDate }
        val filteredPartner = partnerHistory.filter { it.dateStr in startDate..endDate }

        val userSteps = filteredMy.sumOf { it.totalSteps }
        val userActiveMins = filteredMy.sumOf { it.totalActiveMinutes }
        val userCalories = filteredMy.sumOf { it.totalCalories }

        val partnerSteps = filteredPartner.sumOf { it.steps }
        val partnerActiveMins = filteredPartner.sumOf { it.activeMinutes }
        val partnerCalories = filteredPartner.sumOf { it.calories }

        val combinedSteps = userSteps + partnerSteps
        val combinedGoal = userGoal * 2L

        val userDailyAvg = userSteps / filteredMy.size.coerceAtLeast(1)
        val partnerDailyAvg = partnerSteps / filteredPartner.size.coerceAtLeast(1)

        val totalForSplit = combinedSteps
        val userSplitPercent = if (totalForSplit > 0L) {
            // No 1..99 clamp: someone with 0 steps has a 0 % share, not "1 %".
            ((userSteps.toDouble() / totalForSplit.toDouble()) * 100).toInt().coerceIn(0, 100)
        } else {
            50
        }
        val partnerSplitPercent = if (totalForSplit > 0L) {
            100 - userSplitPercent
        } else {
            50
        }

        val synchronyPercent = if (userSteps > 0L && partnerSteps > 0L) {
            val r = min(userSteps, partnerSteps).toDouble() / max(userSteps, partnerSteps).toDouble()
            (r * 100).toInt().coerceIn(1, 100)
        } else if (userSteps == 0L && partnerSteps == 0L) {
            100
        } else {
            // Only one of you has moved: there is no shared rhythm yet. The old penalty formula
            // reported up to 95 % here, which read as "in sync" with a partner at 0 steps.
            0
        }

        return TimeHorizonData(
            points = points,
            horizon = horizon,
            daysCount = daysCount,
            combinedSteps = combinedSteps,
            combinedGoal = combinedGoal,
            userSteps = userSteps,
            userGoal = userGoal,
            userDailyAvg = userDailyAvg,
            userActiveMins = userActiveMins,
            userCalories = userCalories,
            partnerSteps = partnerSteps,
            partnerGoal = userGoal,
            partnerDailyAvg = partnerDailyAvg,
            partnerActiveMins = partnerActiveMins,
            partnerCalories = partnerCalories,
            userSplitPercent = userSplitPercent,
            partnerSplitPercent = partnerSplitPercent,
            synchronyPercent = synchronyPercent,
            totalActiveMins = userActiveMins + partnerActiveMins,
            totalCalories = userCalories + partnerCalories
        )
    }
}
