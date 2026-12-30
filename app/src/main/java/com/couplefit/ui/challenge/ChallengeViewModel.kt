package com.couplefit.ui.challenge

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.couplefit.data.local.CoupleChallengeEntity
import com.couplefit.data.remote.FirebaseAuthManager
import com.couplefit.domain.model.PLACEHOLDER_COUPLE_ID
import com.couplefit.domain.model.PLACEHOLDER_PARTNER_ID
import com.couplefit.domain.repository.ChallengeRepository
import com.couplefit.util.RemoteConfigManager
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class ChallengeUiState(
    val challenges: List<CoupleChallengeEntity> = emptyList(),
    val activeChallenge: CoupleChallengeEntity? = null,
    val partnerName: String = "Partner",
    val coupleId: String = PLACEHOLDER_COUPLE_ID,
    val partnerUid: String = PLACEHOLDER_PARTNER_ID,
    val isLoading: Boolean = false,
    val startSucceeded: Boolean? = null
)

// Both scorers count the start and end dates.
internal fun LocalDate.duelEnd(durationDays: Long): LocalDate = plusDays(durationDays - 1)

@HiltViewModel
class ChallengeViewModel @Inject constructor(
    private val challengeRepository: ChallengeRepository,
    private val auth: FirebaseAuth,
    private val authManager: FirebaseAuthManager,
    private val remoteConfigManager: RemoteConfigManager,
    private val preferencesDataStore: com.couplefit.data.local.CoupleFitPreferencesDataStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChallengeUiState())
    val uiState: StateFlow<ChallengeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            authManager.observeUserSession()
                .distinctUntilChangedBy { Triple(it?.uid, it?.coupleId, it?.partnerId) }
                .collectLatest { session ->
                    val coupleId = session?.coupleId
                    val partnerId = session?.partnerId
                    if (session == null || coupleId.isNullOrBlank() || partnerId.isNullOrBlank() ||
                        coupleId == PLACEHOLDER_COUPLE_ID || partnerId == PLACEHOLDER_PARTNER_ID
                    ) {
                        _uiState.value = ChallengeUiState()
                        return@collectLatest
                    }
                    val previous = _uiState.value
                    _uiState.value = ChallengeUiState(
                        coupleId = coupleId,
                        partnerUid = partnerId,
                        partnerName = if (previous.partnerUid == PLACEHOLDER_PARTNER_ID || previous.partnerUid == partnerId)
                            previous.partnerName else com.couplefit.domain.model.PARTNER_FALLBACK_NAME
                    )
                    challengeRepository.listenToCoupleChallenges(coupleId, session.uid, partnerId).collect { list ->
                        _uiState.value = _uiState.value.copy(
                            challenges = list, activeChallenge = list.firstOrNull { it.status == "ACTIVE" }
                        )
                    }
                }
        }

        viewModelScope.launch {
            preferencesDataStore.partnerNameFlow.collectLatest { name ->
                val resolved = name?.takeIf { it.isNotBlank() && it != com.couplefit.domain.model.PARTNER_FALLBACK_NAME }
                    ?: com.couplefit.domain.model.PARTNER_FALLBACK_NAME
                _uiState.value = _uiState.value.copy(partnerName = resolved)
            }
        }
    }

    fun createChallenge(
        coupleId: String = _uiState.value.coupleId,
        type: String = "STEPS_RACE",
        goal: Long? = null,
        durationDays: Long = 7
    ) {
        if (_uiState.value.isLoading || coupleId != _uiState.value.coupleId || coupleId == PLACEHOLDER_COUPLE_ID) return
        val myUid = auth.currentUser?.uid ?: return
        _uiState.value = _uiState.value.copy(isLoading = true, startSucceeded = null)
        viewModelScope.launch {
            val targetGoal = goal ?: if (type == "STEPS_RACE") {
                remoteConfigManager.stepsRaceGoal
            } else {
                remoteConfigManager.activeMinutesStreakGoal
            }

            val today = LocalDate.now()

            val result = challengeRepository.createChallenge(
                coupleId = coupleId,
                type = type,
                goal = targetGoal,
                start = today.toString(),
                end = today.duelEnd(durationDays).toString(),
                creatorUid = myUid
            )

            if (_uiState.value.coupleId == coupleId && auth.currentUser?.uid == myUid) {
                _uiState.value = _uiState.value.copy(isLoading = false, startSucceeded = result.isSuccess)
            }
        }
    }

    fun clearMessage() {
        _uiState.value = _uiState.value.copy(startSucceeded = null)
    }
}
