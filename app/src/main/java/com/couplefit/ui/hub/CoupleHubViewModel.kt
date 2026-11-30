package com.couplefit.ui.hub

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.couplefit.data.local.CoupleFitPreferencesDataStore
import com.couplefit.data.local.HealthDao
import com.couplefit.data.remote.FirebaseAuthManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import com.couplefit.domain.model.PARTNER_FALLBACK_NAME
import com.couplefit.domain.model.PLACEHOLDER_PARTNER_ID

data class CoupleHubUiState(
    val userName: String = "You",
    val partnerName: String = PARTNER_FALLBACK_NAME,
    // Blank until the person (or partner) actually shares a birthday; the UI shows a prompt.
    val userBirthday: String = "",
    val partnerBirthday: String = "",
    val relationshipType: String = "Life Comrades & Fitness Partners",
    val pairedDateTimestamp: Long = 0L,
    val totalDaysPaired: Long = 1L,
    val sharedGoalStreak: Int = 0
)

@HiltViewModel
class CoupleHubViewModel @Inject constructor(
    private val preferencesDataStore: CoupleFitPreferencesDataStore,
    private val authManager: FirebaseAuthManager,
    private val healthDao: HealthDao
) : ViewModel() {

    private val _uiState = MutableStateFlow(CoupleHubUiState())
    val uiState: StateFlow<CoupleHubUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                preferencesDataStore.userNameFlow,
                preferencesDataStore.partnerNameFlow,
                preferencesDataStore.userBirthdayFlow,
                preferencesDataStore.partnerBirthdayFlow,
                preferencesDataStore.relationshipTypeFlow
            ) { user, partner, uBday, pBday, rel ->
                Triple(user, partner, Triple(uBday, pBday, rel))
            }.combine(preferencesDataStore.pairedDateTimestampFlow) { (user, partner, details), pairedTs ->
                val (uBday, pBday, rel) = details

                val session = authManager.getCurrentSession()
                val coupleId = session?.coupleId

                val effectivePairedTs = if (pairedTs > 0L) {
                    pairedTs
                } else {
                    val extracted = extractTimestampFromCoupleId(coupleId)
                    if (extracted != null && extracted > 0L) {
                        viewModelScope.launch { preferencesDataStore.savePairedDateTimestamp(extracted) }
                        extracted
                    } else {
                        // Unknown pairing date: count from today rather than inventing one.
                        System.currentTimeMillis()
                    }
                }

                val days = ((System.currentTimeMillis() - effectivePairedTs) / 86_400_000L).coerceAtLeast(1L)

                val effectivePartnerName = partner?.takeIf { it.isNotBlank() && it != PARTNER_FALLBACK_NAME }
                    ?: PARTNER_FALLBACK_NAME

                CoupleHubUiState(
                    userName = user?.ifBlank { "You" } ?: "You",
                    partnerName = effectivePartnerName,
                    userBirthday = uBday,
                    partnerBirthday = pBday,
                    relationshipType = rel.ifBlank { "Life Comrades & Fitness Partners" },
                    pairedDateTimestamp = effectivePairedTs,
                    totalDaysPaired = days,
                    sharedGoalStreak = _uiState.value.sharedGoalStreak
                )
            }.collect { state ->
                _uiState.value = state
                calculateSharedGoalStreak()
            }
        }
    }

    private fun extractTimestampFromCoupleId(coupleId: String?): Long? {
        if (coupleId.isNullOrBlank()) return null
        val match = Regex("""cpl_(\d{13})""").find(coupleId) ?: Regex("""cpl_(\d{10})""").find(coupleId)
        return match?.groupValues?.get(1)?.toLongOrNull()?.let {
            if (it < 100_000_000_000L) it * 1000L else it
        }
    }

    private fun calculateSharedGoalStreak() {
        viewModelScope.launch {
            val session = authManager.getCurrentSession()
            val partnerId = session?.partnerId ?: PLACEHOLDER_PARTNER_ID
            val today = LocalDate.now()
            val iso = DateTimeFormatter.ISO_LOCAL_DATE
            val startDate = today.minusDays(30).format(iso)
            val endDate = today.format(iso)

            val myAggs = healthDao.getDailyAggregatesBetween(startDate, endDate).associateBy { it.dateStr }
            val partnerAggs = healthDao.getPartnerDailyBetween(partnerId, startDate, endDate).associateBy { it.dateStr }

            var streak = 0
            var checkDate = today

            // If today has activity from both, count today
            val todayStr = checkDate.format(iso)
            val todayMy = myAggs[todayStr]?.totalSteps ?: 0L
            val todayPartner = partnerAggs[todayStr]?.steps ?: 0L

            if (todayMy > 0L && todayPartner > 0L) {
                streak++
                checkDate = checkDate.minusDays(1)
            } else {
                // If today is early morning / 0 steps, check backwards starting from yesterday
                checkDate = checkDate.minusDays(1)
            }

            while (checkDate.isAfter(today.minusDays(30))) {
                val dStr = checkDate.format(iso)
                val mSteps = myAggs[dStr]?.totalSteps ?: 0L
                val pSteps = partnerAggs[dStr]?.steps ?: 0L
                if (mSteps > 0L && pSteps > 0L) {
                    streak++
                    checkDate = checkDate.minusDays(1)
                } else {
                    break
                }
            }

            _uiState.value = _uiState.value.copy(sharedGoalStreak = streak)
        }
    }

    fun updateUserName(name: String) {
        viewModelScope.launch {
            preferencesDataStore.saveUserName(name)
            val session = authManager.getCurrentSession()
            if (session != null) {
                preferencesDataStore.mirrorUserNameToFirestore(session.uid, session.coupleId, name)
            }
        }
    }

    fun updatePartnerName(name: String) {
        viewModelScope.launch {
            preferencesDataStore.savePartnerName(name)
            val session = authManager.getCurrentSession()
            if (session != null) {
                preferencesDataStore.mirrorPartnerNameToFirestore(session.uid, session.coupleId, session.partnerId, name)
            }
        }
    }

    fun updateUserBirthday(bday: String) {
        viewModelScope.launch {
            val formatted = authManager.formatBirthday(bday)
            preferencesDataStore.saveUserBirthday(formatted)
            _uiState.value = _uiState.value.copy(userBirthday = formatted)
            val session = authManager.getCurrentSession()
            if (session != null) {
                preferencesDataStore.mirrorUserBirthdayToFirestore(session.uid, session.coupleId, formatted)
            }
        }
    }

    fun updatePartnerBirthday(bday: String) {
        viewModelScope.launch {
            val formatted = authManager.formatBirthday(bday)
            preferencesDataStore.savePartnerBirthday(formatted)
            _uiState.value = _uiState.value.copy(partnerBirthday = formatted)
            val session = authManager.getCurrentSession()
            if (session != null) {
                preferencesDataStore.mirrorPartnerBirthdayToFirestore(session.uid, session.coupleId, session.partnerId, formatted)
            }
        }
    }

    fun updateRelationshipType(type: String) {
        viewModelScope.launch { preferencesDataStore.saveRelationshipType(type) }
    }
}
