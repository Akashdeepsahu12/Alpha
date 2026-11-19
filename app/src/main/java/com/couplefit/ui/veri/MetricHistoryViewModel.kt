package com.couplefit.ui.veri

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.couplefit.data.local.HealthDao
import com.couplefit.data.remote.FirebaseAuthManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

/** The metrics a full-screen view can chart, each with how to read it from a day. */
enum class VeriMetric(val title: String, val unit: String) {
    Steps("Steps", "steps"),
    Together("Together", "steps"),
    HeartRate("Heart rate", "bpm"),
    ActiveMinutes("Active minutes", "min");

    /** Value for one person on one day; null means "no data" (drawn as a gap, not a zero). */
    fun valueOf(side: VeriDaySide): Long? = when (this) {
        Steps, Together -> side.steps
        HeartRate -> side.heartRate.takeIf { it > 0 }
        ActiveMinutes -> side.activeMinutes
    }
}

data class VeriDaySide(val steps: Long, val activeMinutes: Long, val heartRate: Long)

data class VeriDay(val date: LocalDate, val me: VeriDaySide, val partner: VeriDaySide)

/**
 * Last seven days for both partners from Room, the same tables the sync pipeline fills from
 * Health Connect (mine) and couples/{id}/daily (my partner's). Days without a row are zeros.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MetricHistoryViewModel @Inject constructor(
    healthDao: HealthDao,
    authManager: FirebaseAuthManager
) : ViewModel() {

    val week: StateFlow<List<VeriDay>> = authManager.observeUserSession()
        .map { it?.partnerId.orEmpty() }
        .distinctUntilChanged()
        .flatMapLatest { partnerId ->
            val today = LocalDate.now()
            val start = today.minusDays(6)
            combine(
                healthDao.getDailyAggregatesBetweenFlow(start.toString(), today.toString()),
                healthDao.getPartnerDailyBetweenFlow(partnerId, start.toString(), today.toString())
            ) { mine, theirs ->
                val myByDate = mine.associateBy { it.dateStr }
                val theirByDate = theirs.associateBy { it.dateStr }
                (0..6).map { offset ->
                    val date = start.plusDays(offset.toLong())
                    val key = date.toString()
                    val m = myByDate[key]
                    val p = theirByDate[key]
                    VeriDay(
                        date = date,
                        me = VeriDaySide(m?.totalSteps ?: 0L, m?.totalActiveMinutes ?: 0L, m?.averageHeartRate?.toLong() ?: 0L),
                        partner = VeriDaySide(p?.steps ?: 0L, p?.activeMinutes ?: 0L, p?.avgHr?.toLong() ?: 0L)
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}
