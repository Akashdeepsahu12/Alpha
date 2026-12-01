package com.couplefit.ui.healthconnect

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.couplefit.data.healthconnect.AggregatedHealthData
import com.couplefit.data.healthconnect.HealthConnectManager
import com.couplefit.data.local.HealthDao
import com.couplefit.data.sensor.HardwareStepSensorManager
import com.couplefit.domain.model.PLACEHOLDER_COUPLE_ID
import com.couplefit.domain.model.PLACEHOLDER_PARTNER_ID
import com.couplefit.ui.components.ChartDataPoint
import com.couplefit.ui.dashboard.components.SyncBlockerType
import com.couplefit.ui.dashboard.components.SyncDiagnosticUiModel
import com.couplefit.util.HealthSyncIntentHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import javax.inject.Inject

data class HealthDashboardUiState(
    val steps: Long = 0L,
    val stepsGoal: Long = 10000L,
    val stepsProgress: Float = 0f,
    val activeMinutes: Long = 0L,
    val exerciseProgress: Float = 0f,
    val caloriesBurned: Long = 0L,
    val averageHeartRate: Double = 0.0,
    val heartRatePoints: List<ChartDataPoint> = emptyList(),
    val oxygenSaturationPoints: List<ChartDataPoint> = emptyList(),
    val isSyncing: Boolean = false,
    val isHealthConnectAvailable: Boolean = true,
    val healthConnectAvailabilityStatus: Int = HealthConnectClient.SDK_AVAILABLE,
    val hasPermissions: Boolean = false,
    val hasAllPermissions: Boolean = false,
    val lastSyncedAt: Instant? = null,
    val hasTodayData: Boolean = false,
    // Connected Couple Profile Names (CPX-06)
    val userName: String = "You",
    // Partner Health Telemetry (Single Source of Truth: Room partnerDaily table)
    val partnerId: String = PLACEHOLDER_PARTNER_ID,
    val partnerName: String = "Partner",
    val isPartnerLinked: Boolean = true,
    val partnerSteps: Long = 0L,
    val partnerStepsGoal: Long = 10000L,
    val partnerStepsProgress: Float = 0f,
    val partnerActiveMinutes: Long = 0L,
    val partnerExerciseProgress: Float = 0f,
    val partnerCaloriesBurned: Long = 0L,
    val partnerAverageHeartRate: Double = 0.0,
    val partnerAverageOxygenSaturation: Double = 0.0,
    val partnerHasTodayData: Boolean = false,
    /** Shown on the partner tile in place of a count while they have no data for today; null once they do. */
    val partnerSyncNote: String? = null,
    val partnerLastUpdated: Long? = null,
    val partnerLastUpdatedLabel: String = "Awaiting sync",
    val yesterdaySteps: Long = 0L,
    val yesterdayPartnerSteps: Long = 0L,
    val coupleId: String = PLACEHOLDER_COUPLE_ID,
    val myUid: String = "me",
    val nudgeSentMessage: String? = null,
    val syncDiagnostic: SyncDiagnosticUiModel = SyncDiagnosticUiModel(),
    val isUsingHardwareSensorFallback: Boolean = false,
    val hardwareSensorSteps: Int = 0
)

sealed class HealthConnectUiState {
    object Loading : HealthConnectUiState()
    object Empty : HealthConnectUiState()
    data class Success(val data: AggregatedHealthData, val lastSyncedAt: Instant) : HealthConnectUiState()
    object PermissionRevoked : HealthConnectUiState()
    object NotAvailable : HealthConnectUiState()
}

@HiltViewModel
class HealthConnectViewModel @Inject constructor(
    private val healthConnectManager: HealthConnectManager,
    private val hardwareStepSensorManager: HardwareStepSensorManager,
    private val healthDao: HealthDao,
    private val healthRepository: com.couplefit.domain.repository.HealthRepository,
    private val partnerRepository: com.couplefit.domain.repository.PartnerRepository,
    private val syncRepository: com.couplefit.domain.repository.SyncRepository,
    private val preferencesDataStore: com.couplefit.data.local.CoupleFitPreferencesDataStore,
    private val authManager: com.couplefit.data.remote.FirebaseAuthManager,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow<HealthConnectUiState>(HealthConnectUiState.Loading)
    val uiState: StateFlow<HealthConnectUiState> = _uiState.asStateFlow()

    private val _dashboardState = MutableStateFlow(HealthDashboardUiState())
    val dashboardState: StateFlow<HealthDashboardUiState> = _dashboardState.asStateFlow()

    val permissions = healthConnectManager.permissions
    val sharingPreferences = preferencesDataStore.sharingPreferencesFlow

    private var dbObservationJob: Job? = null
    // Heart-rate and SpO2 chart collectors; replaced (not stacked) on every observation restart.
    private var vitalsObservationJob: Job? = null
    @Volatile private var observedDate: String = ""
    private var partnerListeningJob: Job? = null
    private var sessionObservationJob: Job? = null
    
    init {
        // Pre-initialize session from synchronous cache to avoid starting with dummy couple_1/me
        val initialSession = authManager.getCurrentSession()
        if (initialSession != null) {
            val cId = initialSession.coupleId ?: PLACEHOLDER_COUPLE_ID
            val pId = initialSession.partnerId ?: PLACEHOLDER_PARTNER_ID
            val uid = initialSession.uid
            val isLinked = initialSession.isLinked
            _dashboardState.value = _dashboardState.value.copy(
                coupleId = cId,
                partnerId = pId,
                myUid = uid,
                isPartnerLinked = isLinked
            )
        }
        startObservingLocalDb(_dashboardState.value.partnerId)
        observeProfileNames()
        observeUserSessionAndPartnerSync()
        checkStatusAndFetchData(force = false)
    }

    private fun observeUserSessionAndPartnerSync() {
        sessionObservationJob?.cancel()
        sessionObservationJob = viewModelScope.launch {
            authManager.observeUserSession().collect { session ->
                if (session != null) {
                    val coupleId = session.coupleId ?: _dashboardState.value.coupleId
                    val partnerId = session.partnerId ?: _dashboardState.value.partnerId
                    val myUid = session.uid
                    val isLinked = session.isLinked

                    _dashboardState.value = _dashboardState.value.copy(
                        coupleId = coupleId,
                        partnerId = partnerId,
                        myUid = myUid,
                        isPartnerLinked = isLinked
                    )

                    // If linked with a real partner, purge any stale mock/dummy partner_1 row
                    if (isLinked && partnerId != PLACEHOLDER_PARTNER_ID) {
                        try {
                            healthDao.deletePartnerDailyData(PLACEHOLDER_PARTNER_ID)
                        } catch (e: Exception) {
                            Log.w("HealthConnectVM", "Error cleaning dummy partner data: ${e.message}")
                        }
                    }

                    // Reconnect Room flow and remote Firestore listener for the verified partner
                    startObservingLocalDb(partnerId)
                    startListeningToPartner(coupleId, partnerId)

                    // Trigger immediate bi-directional sync if linked
                    if (coupleId.isNotBlank() && coupleId != PLACEHOLDER_COUPLE_ID) {
                        val dateStr = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
                        syncRepository.uploadMyDailyAggregate(coupleId, myUid, dateStr, force = true)
                        if (partnerId.isNotBlank() && partnerId != PLACEHOLDER_PARTNER_ID) {
                            partnerRepository.syncPartnerDailyFromRemote(coupleId, partnerId, dateStr)
                        }
                    }
                }
            }
        }
    }

    private var nudgeListeningJob: Job? = null

    /**
     * Delivers nudges from the partner while the app is open: heartbeat haptic, the in-app
     * toast and a system notification. This is the only delivery path on the Spark plan.
     */
    private fun startListeningForNudges(coupleId: String, myUid: String) {
        nudgeListeningJob?.cancel()
        if (coupleId.isBlank() || coupleId == PLACEHOLDER_COUPLE_ID || myUid.isBlank() || myUid == "me") return
        nudgeListeningJob = viewModelScope.launch {
            partnerRepository.observeIncomingNudges(coupleId, myUid).collect { nudge ->
                com.couplefit.ui.theme.CoupleFitHaptics.performHeartbeat(context)
                context?.let {
                    runCatching {
                        com.couplefit.util.NotificationHelper.showNudgeNotification(
                            it, "${nudge.senderName} nudged you", nudge.message, nudge.id
                        )
                    }
                }
                _dashboardState.value = _dashboardState.value.copy(nudgeSentMessage = "${nudge.senderName}: ${nudge.message}")
                delay(3500)
                _dashboardState.value = _dashboardState.value.copy(nudgeSentMessage = null)
            }
        }
    }

    private fun startListeningToPartner(coupleId: String, partnerId: String) {
        if (coupleId.isBlank() || partnerId.isBlank()) return
        startListeningForNudges(coupleId, _dashboardState.value.myUid)
        partnerListeningJob?.cancel()
        partnerListeningJob = viewModelScope.launch {
            // The listener is bound to one day's document. Timers pause while the device sleeps, so
            // check the date every minute (no Firestore reads) and re-subscribe when the day changes.
            while (true) {
                val today = LocalDate.now()
                val dateStr = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
                // Seed initial realistic partner daily data into Room if empty (PTR-01)
                partnerRepository.seedDemoPartnerDaily(partnerId, dateStr)
                val listener = launch {
                    partnerRepository.listenToPartnerDaily(coupleId, partnerId, dateStr).collect {
                        // PartnerRepository writes incoming snapshots into Room partnerDaily table
                    }
                }
                while (listener.isActive && LocalDate.now() == today) delay(60_000L)
                if (!listener.isActive) break // the flow ended on its own: nothing left to follow
                listener.cancel()
            }
        }
    }

    private fun observeProfileNames() {
        viewModelScope.launch {
            combine(
                preferencesDataStore.userNameFlow,
                preferencesDataStore.partnerNameFlow
            ) { user, partner ->
                val resolvedPartner = partner?.takeIf { it.isNotBlank() && it != com.couplefit.domain.model.PARTNER_FALLBACK_NAME }
                    ?: com.couplefit.domain.model.PARTNER_FALLBACK_NAME
                Pair(user?.ifBlank { "You" } ?: "You", resolvedPartner)
            }.collect { (user, partner) ->
                _dashboardState.value = _dashboardState.value.copy(
                    userName = user,
                    partnerName = partner
                )
            }
        }
    }

    private fun formatLastUpdated(timestamp: Long?): String {
        if (timestamp == null || timestamp == 0L) return "Awaiting sync"
        val diff = System.currentTimeMillis() - timestamp
        val seconds = (diff / 1000).coerceAtLeast(0)
        val minutes = seconds / 60
        val hours = minutes / 60
        val days = hours / 24

        return when {
            minutes < 1 -> "Last updated just now"
            minutes < 60 -> "Last updated ${minutes}m ago"
            hours < 24 -> "Last updated ${hours}h ago"
            else -> "Last updated ${days}d ago"
        }
    }

    private fun startObservingLocalDb(partnerId: String = _dashboardState.value.partnerId) {
        dbObservationJob?.cancel()
        // The day this observation treats as "today"; onDashboardResumed restarts it after midnight.
        val dateStr = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        observedDate = dateStr
        dbObservationJob = viewModelScope.launch {

            // Expose combine(myFlow, partnerFlow) from Room repository
            partnerRepository.getCombinedDashboardFlow(partnerId, dateStr).collectLatest { combined ->
                val myAggregate = combined.myDaily
                val partnerDaily = combined.partnerDaily

                val steps = myAggregate?.totalSteps ?: 0L
                val goal = 10000L
                val progress = (steps.toFloat() / goal.toFloat()).coerceIn(0f, 1f)
                val activeMins = myAggregate?.totalActiveMinutes ?: 0L
                val exProgress = (activeMins.toFloat() / 60f).coerceIn(0f, 1f)
                val calories = myAggregate?.totalCalories ?: 0L
                val hasData = steps > 0L || (myAggregate?.averageHeartRate ?: 0.0) > 0.0

                // Only today's partner record counts as today (UI-STALE-01). The newest older record
                // only says when they last synced; PTR-03 used to add it to today's totals.
                val effectivePartnerDaily = partnerDaily ?: partnerRepository.getLatestPartnerDaily(partnerId)
                val partnerNow = partnerToday(partnerDaily, effectivePartnerDaily, dateStr)

                val pSteps = partnerNow.steps
                val pProgress = (pSteps.toFloat() / goal.toFloat()).coerceIn(0f, 1f)
                val pActiveMins = partnerNow.activeMinutes
                val pExProgress = (pActiveMins.toFloat() / 60f).coerceIn(0f, 1f)
                val pCalories = partnerNow.calories
                val pAvgHr = partnerNow.avgHeartRate
                val pAvgSpo2 = partnerNow.avgSpo2
                val pHasData = partnerNow.hasTodayData
                val pSyncNote = if (pHasData) null else partnerSyncNote(partnerNow.lastSyncedDate, dateStr)
                val pLastUpdated = effectivePartnerDaily?.lastUpdated
                val pLastUpdatedLabel = if (effectivePartnerDaily != null && effectivePartnerDaily.dateStr != dateStr) {
                    val daysAgo = try {
                        java.time.temporal.ChronoUnit.DAYS.between(
                            LocalDate.parse(effectivePartnerDaily.dateStr),
                            LocalDate.now()
                        )
                    } catch (e: Exception) {
                        1L
                    }
                    when (daysAgo) {
                        1L -> "Yesterday • ${formatLastUpdated(pLastUpdated)}"
                        else -> "${effectivePartnerDaily.dateStr} • ${formatLastUpdated(pLastUpdated)}"
                    }
                } else {
                    formatLastUpdated(pLastUpdated)
                }

                val yesterdayStr = LocalDate.now().minusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
                val yesterdayMy = healthDao.getDailyAggregate(yesterdayStr)?.totalSteps ?: 0L
                val yesterdayPartner = healthDao.getPartnerDaily(partnerId, yesterdayStr)?.steps ?: 0L

                val currentDiag = _dashboardState.value.syncDiagnostic
                val updatedPartnerNote = if (pSteps > 0L || pHasData) {
                    null
                } else {
                    currentDiag.partnerDiagnosticNote ?: PARTNER_NO_STEPS_NOTE
                }

                _dashboardState.value = _dashboardState.value.copy(
                    steps = steps,
                    stepsProgress = progress,
                    activeMinutes = activeMins,
                    exerciseProgress = exProgress,
                    caloriesBurned = calories,
                    averageHeartRate = myAggregate?.averageHeartRate ?: 0.0,
                    hasTodayData = hasData,
                    partnerSteps = pSteps,
                    partnerStepsProgress = pProgress,
                    partnerActiveMinutes = pActiveMins,
                    partnerExerciseProgress = pExProgress,
                    partnerCaloriesBurned = pCalories,
                    partnerAverageHeartRate = pAvgHr,
                    partnerAverageOxygenSaturation = pAvgSpo2,
                    partnerHasTodayData = pHasData,
                    partnerSyncNote = pSyncNote,
                    partnerLastUpdated = pLastUpdated,
                    partnerLastUpdatedLabel = pLastUpdatedLabel,
                    yesterdaySteps = yesterdayMy,
                    yesterdayPartnerSteps = yesterdayPartner,
                    syncDiagnostic = currentDiag.copy(partnerDiagnosticNote = updatedPartnerNote)
                )
            }
        }

        // Listen to partner's Firestore document and stream to Room (PTR-01)
        startListeningToPartner(_dashboardState.value.coupleId, partnerId)

        // One parent job: these two used to be launched afresh on every restart and never cancelled,
        // so collectors with stale 24 h windows piled up and kept writing the charts.
        vitalsObservationJob?.cancel()
        vitalsObservationJob = viewModelScope.launch {
            launch {
                val now = Instant.now()
                val start = now.minus(24, ChronoUnit.HOURS).toEpochMilli()
                val end = now.toEpochMilli()
                healthDao.getMetricsFlow("HEART_RATE", start, end).collectLatest { metrics ->
                    val formatter = DateTimeFormatter.ofPattern("h a").withZone(ZoneId.systemDefault())
                    val points = metrics.map {
                        ChartDataPoint(formatter.format(Instant.ofEpochMilli(it.sourceTimestamp)), it.normalizedValue.toFloat())
                    }
                    _dashboardState.value = _dashboardState.value.copy(heartRatePoints = points)
                }
            }
            launch {
                val now = Instant.now()
                val start = now.minus(24, ChronoUnit.HOURS).toEpochMilli()
                val end = now.toEpochMilli()
                healthDao.getMetricsFlow("OXYGEN_SATURATION", start, end).collectLatest { metrics ->
                    val formatter = DateTimeFormatter.ofPattern("h a").withZone(ZoneId.systemDefault())
                    val points = metrics.map {
                        ChartDataPoint(formatter.format(Instant.ofEpochMilli(it.sourceTimestamp)), it.normalizedValue.toFloat())
                    }
                    _dashboardState.value = _dashboardState.value.copy(oxygenSaturationPoints = points)
                }
            }
        }
    }


    private var lastForegroundAutoSyncMs: Long = 0L

    fun onDashboardResumed() {
        // Past midnight the observation still keys on yesterday, which would show yesterday as "today".
        if (observedDate.isNotEmpty() && observedDate != LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)) {
            startObservingLocalDb()
        }
        val now = System.currentTimeMillis()
        if (now - lastForegroundAutoSyncMs > 60_000L) {
            lastForegroundAutoSyncMs = now
            checkStatusAndFetchData(force = true)
        }
    }

    fun enableAllTelemetrySharing() {
        viewModelScope.launch {
            preferencesDataStore.enableAllTelemetrySharing(_dashboardState.value.myUid)
            checkStatusAndFetchData(force = true)
        }
    }

    internal suspend fun resolveEffectiveSteps(
        healthConnectSteps: Int,
        readHardwareSteps: suspend () -> Int
    ): Pair<Int, String> {
        if (healthConnectSteps > 0) {
            return healthConnectSteps to "HEALTH_CONNECT"
        }
        val hwSteps = readHardwareSteps()
        return if (hwSteps > 0) {
            hwSteps to "HARDWARE_SENSOR_FALLBACK"
        } else {
            0 to "EMPTY_HUB"
        }
    }

    companion object {
        /** The partner tile shows "—" (not 0) until they sync today, so the hint speaks to that. */
        internal const val PARTNER_NO_STEPS_NOTE =
            "No steps from your partner yet today. Make sure their Samsung Health or Google Fit has Health Connect sync turned ON."

        internal fun computeDiagnosticModel(
            availabilityStatus: Int,
            hasPermissions: Boolean,
            sharingPrefs: com.couplefit.data.local.MetricSharingPreferences?,
            totalSteps: Long,
            usingHardwareSensor: Boolean,
            partnerSteps: Long,
            partnerHasTodayData: Boolean,
            context: Context?
        ): SyncDiagnosticUiModel {
            val isIgnoringBattery = context?.let { HealthSyncIntentHelper.isIgnoringBatteryOptimizations(it) } ?: true
            val feederApp = context?.let { HealthSyncIntentHelper.detectInstalledFeederAppName(it) }

            val blockerType = when {
                availabilityStatus == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED ||
                availabilityStatus == HealthConnectClient.SDK_UNAVAILABLE -> SyncBlockerType.SDK_UPDATE_REQUIRED

                !hasPermissions -> SyncBlockerType.PERMISSION_REVOKED

                sharingPrefs != null && !sharingPrefs.shareSteps -> SyncBlockerType.SHARING_DISABLED

                totalSteps == 0L && !usingHardwareSensor && feederApp != null -> SyncBlockerType.EMPTY_HUB_FEEDER_UNLINKED

                !isIgnoringBattery -> SyncBlockerType.BATTERY_OPTIMIZED

                else -> SyncBlockerType.NONE
            }

            val (title, description, actionLabel) = when (blockerType) {
                SyncBlockerType.SDK_UPDATE_REQUIRED -> Triple(
                    "Health Connect Update Needed",
                    "Health Connect needs to be installed or updated from Google Play Store.",
                    "Install / Update"
                )
                SyncBlockerType.PERMISSION_REVOKED -> Triple(
                    "Health Permissions Required",
                    "Alpha needs read permission to access your daily step count.",
                    "Grant Permissions"
                )
                SyncBlockerType.SHARING_DISABLED -> Triple(
                    "Step Sharing Paused",
                    "Step sharing is disabled in your settings.",
                    "Enable Sharing"
                )
                SyncBlockerType.EMPTY_HUB_FEEDER_UNLINKED -> Triple(
                    "$feederApp Not Syncing to Health Connect",
                    "Health Connect is empty. Open $feederApp -> Settings -> Health Connect to enable step sync.",
                    "Open $feederApp"
                )
                SyncBlockerType.BATTERY_OPTIMIZED -> Triple(
                    "Background Sync Restricted",
                    "Battery optimization may delay step updates when the app is closed.",
                    "Allow Background"
                )
                SyncBlockerType.NONE -> Triple("", "", "")
            }

            val partnerNote = if (partnerSteps == 0L && !partnerHasTodayData) PARTNER_NO_STEPS_NOTE else null

            return SyncDiagnosticUiModel(
                blockerType = blockerType,
                title = title,
                description = description,
                actionLabel = actionLabel,
                usingHardwareSensorFallback = usingHardwareSensor,
                partnerDiagnosticNote = partnerNote
            )
        }
    }

    fun checkStatusAndFetchData(force: Boolean = true) {
        if (force && context != null) {
            com.couplefit.service.SyncWorker.enqueueImmediateSync(context)
        }
        viewModelScope.launch {
            _dashboardState.value = _dashboardState.value.copy(isSyncing = true)
            _uiState.value = HealthConnectUiState.Loading
            
            val status = healthConnectManager.checkAvailability()
            val isSupported = (status == HealthConnectClient.SDK_AVAILABLE)
            _dashboardState.value = _dashboardState.value.copy(
                isHealthConnectAvailable = isSupported,
                healthConnectAvailabilityStatus = status
            )

            if (!isSupported) {
                val diag = computeDiagnosticModel(
                    availabilityStatus = status,
                    hasPermissions = false,
                    sharingPrefs = null,
                    totalSteps = 0L,
                    usingHardwareSensor = false,
                    partnerSteps = _dashboardState.value.partnerSteps,
                    partnerHasTodayData = _dashboardState.value.partnerHasTodayData,
                    context = context
                )
                _uiState.value = HealthConnectUiState.NotAvailable
                _dashboardState.value = _dashboardState.value.copy(
                    isSyncing = false,
                    hasPermissions = false,
                    syncDiagnostic = diag
                )
                return@launch
            }

            val hasAnyPerms = healthConnectManager.hasAnyPermissions()
            val hasAllPerms = healthConnectManager.hasAllPermissions()
            _dashboardState.value = _dashboardState.value.copy(
                hasPermissions = hasAnyPerms,
                hasAllPermissions = hasAllPerms
            )

            if (!hasAnyPerms) {
                val diag = computeDiagnosticModel(
                    availabilityStatus = status,
                    hasPermissions = false,
                    sharingPrefs = null,
                    totalSteps = 0L,
                    usingHardwareSensor = false,
                    partnerSteps = _dashboardState.value.partnerSteps,
                    partnerHasTodayData = _dashboardState.value.partnerHasTodayData,
                    context = context
                )
                _uiState.value = HealthConnectUiState.PermissionRevoked
                _dashboardState.value = _dashboardState.value.copy(
                    isSyncing = false,
                    syncDiagnostic = diag
                )
                return@launch
            }

            syncFromHealthConnectToRoom(force = force)
        }
    }

    private suspend fun syncFromHealthConnectToRoom(force: Boolean = true) {
        try {
            val now = Instant.now()
            val startOfDay = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant()
            val dateStr = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            
            Log.d("Sync", "Starting Sync Cycle: Fetching from SDK. $startOfDay to $now")
            
            val granted = healthConnectManager.getGrantedPermissions()
            val hasStepsRead = granted.contains(HealthPermission.getReadPermission(StepsRecord::class))
            val hasHeartRateRead = granted.contains(HealthPermission.getReadPermission(HeartRateRecord::class))
            val hasO2Read = granted.contains(HealthPermission.getReadPermission(OxygenSaturationRecord::class))

            // 1. Changes API sync: handles token expiry with full resync fallback and deduplicates steps via aggregate queries
            val changesSyncResult = healthConnectManager.syncViaChangesApi(preferencesDataStore, healthDao)
            val aggregatedData = if (changesSyncResult.isSuccess) {
                changesSyncResult.getOrNull() ?: AggregatedHealthData(0L, 0.0, 0L)
            } else {
                Log.w("Sync", "Changes API fallback to direct aggregate: ${changesSyncResult.exceptionOrNull()?.message}")
                if (hasStepsRead || hasHeartRateRead) {
                    healthConnectManager.getAggregatedData(startOfDay, now)
                } else {
                    AggregatedHealthData(0L, 0.0, 0L)
                }
            }

            // Phase 74: Hardware Step Sensor Fallback (HC-02)
            var effectiveSteps = aggregatedData.totalSteps
            var usedHwFallback = false
            var hwStepsValue = 0

            if (effectiveSteps == 0L && hardwareStepSensorManager.isHardwareSensorAvailable) {
                try {
                    val hw = hardwareStepSensorManager.readTodayHardwareSteps()
                    hwStepsValue = hw
                    if (hw > 0) {
                        usedHwFallback = true
                        val existing = healthDao.getDailyAggregate(dateStr)
                        // A hardware read must never lower today's stored (and uploaded) total.
                        effectiveSteps = maxOf(existing?.totalSteps ?: 0L, hw.toLong())
                        val updated = (existing ?: com.couplefit.data.local.HealthDailyAggregateEntity(
                            dateStr = dateStr,
                            lastUpdatedTimestamp = now.toEpochMilli()
                        )).copy(
                            totalSteps = effectiveSteps,
                            lastUpdatedTimestamp = now.toEpochMilli()
                        )
                        healthDao.insertAggregate(updated)
                        Log.d("Sync", "Applied hardware step sensor fallback: $effectiveSteps steps")
                    }
                } catch (e: Exception) {
                    Log.w("Sync", "Failed to read hardware step sensor", e)
                }
            }
            val finalAggregatedData = aggregatedData.copy(totalSteps = effectiveSteps)

            // 2. Upload MY daily aggregate (steps, activeMinutes, calories, avgHr) to couples/{coupleId}/daily/{myUid_date}
            // strictly filtering for metrics enabled in sharing preferences, throttled to 15 minutes unless forced
            val coupleId = _dashboardState.value.coupleId
            val myUid = _dashboardState.value.myUid
            val partnerId = _dashboardState.value.partnerId

            if (coupleId.isNotBlank() && coupleId != PLACEHOLDER_COUPLE_ID) {
                val uploadResult = syncRepository.uploadMyDailyAggregate(coupleId, myUid, dateStr, force = force)
                if (uploadResult is com.couplefit.domain.repository.SyncResult.Failure) {
                    Log.w("Sync", "Upload daily aggregate failure: ${uploadResult.error.message}")
                }
            }

            // 3. Actively sync PARTNER daily aggregate from Firestore into Room (with auto-convergence across candidate rooms)
            if (partnerId.isNotBlank() && partnerId != PLACEHOLDER_PARTNER_ID) {
                try {
                    val partnerResult = partnerRepository.syncPartnerDailyFromRemote(coupleId, partnerId, dateStr)
                    partnerResult.onSuccess { partnerDaily ->
                        if (partnerDaily != null) {
                            Log.d("Sync", "Successfully synced partner daily: ${partnerDaily.steps} steps, ${partnerDaily.calories} kcal")
                        }
                    }.onFailure { e ->
                        Log.w("Sync", "Explicit partner remote sync failed: ${e.message}")
                    }
                } catch (e: Exception) {
                    Log.w("Sync", "Explicit partner remote sync exception: ${e.message}")
                }
            }

            val currentSharing = preferencesDataStore.getSharingPreferences()
            val diag = computeDiagnosticModel(
                availabilityStatus = _dashboardState.value.healthConnectAvailabilityStatus,
                hasPermissions = _dashboardState.value.hasPermissions,
                sharingPrefs = currentSharing,
                totalSteps = effectiveSteps,
                usingHardwareSensor = usedHwFallback,
                partnerSteps = _dashboardState.value.partnerSteps,
                partnerHasTodayData = _dashboardState.value.partnerHasTodayData,
                context = context
            )

            _dashboardState.value = _dashboardState.value.copy(
                lastSyncedAt = now,
                syncDiagnostic = diag,
                isUsingHardwareSensorFallback = usedHwFallback,
                hardwareSensorSteps = hwStepsValue
            )
            
            _uiState.value = HealthConnectUiState.Success(data = finalAggregatedData, lastSyncedAt = now)

            // Mirror diagnostic telemetry to Firestore (DIAG-02)
            val diagPayload = mapOf(
                "hcStatus" to _dashboardState.value.healthConnectAvailabilityStatus,
                "hasPermissions" to _dashboardState.value.hasPermissions,
                "sharingEnabled" to currentSharing.shareSteps,
                "stepSource" to if (usedHwFallback) "HARDWARE_SENSOR_FALLBACK" else if (effectiveSteps > 0) "HEALTH_CONNECT" else "EMPTY_HUB",
                "effectiveSteps" to effectiveSteps,
                "batteryUnrestricted" to (context?.let { HealthSyncIntentHelper.isIgnoringBatteryOptimizations(it) } ?: true)
            )
            preferencesDataStore.mirrorSyncDiagnosticsToFirestore(
                uid = myUid,
                coupleId = coupleId,
                diagnostics = diagPayload
            )
            
        } catch (e: Exception) {
            Log.e("Sync", "Partial/failed sync", e)
            _uiState.value = HealthConnectUiState.Empty
        } finally {
            _dashboardState.value = _dashboardState.value.copy(isSyncing = false)
        }
    }

    /**
     * Called on app foreground:
     * Triggers syncOnAppForeground to upload MY aggregate and refresh Health Connect and partner data
     */
    fun onAppForeground() {
        viewModelScope.launch {
            val dateStr = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            val coupleId = _dashboardState.value.coupleId
            val myUid = _dashboardState.value.myUid
            val partnerId = _dashboardState.value.partnerId
            if (coupleId.isNotBlank() && coupleId != PLACEHOLDER_COUPLE_ID) {
                syncRepository.syncOnAppForeground(coupleId, myUid, dateStr)
                if (partnerId.isNotBlank() && partnerId != PLACEHOLDER_PARTNER_ID) {
                    partnerRepository.syncPartnerDailyFromRemote(coupleId, partnerId, dateStr)
                }
            }
            checkStatusAndFetchData(force = false)
        }
    }

    fun sendNudgeToPartner(message: String = "Time to get active and close your rings!") {
        viewModelScope.launch {
            val state = _dashboardState.value
            val coupleId = state.coupleId
            val partnerUid = state.partnerId
            val myUid = state.myUid

            if (coupleId.isBlank() || partnerUid.isBlank()) {
                _dashboardState.value = _dashboardState.value.copy(
                    nudgeSentMessage = "Please link with your partner first!"
                )
                delay(2500)
                _dashboardState.value = _dashboardState.value.copy(nudgeSentMessage = null)
                return@launch
            }

            val result = partnerRepository.sendNudge(
                coupleId = coupleId,
                senderUid = myUid,
                // The partner reads this; "You" would render as "You sent you a nudge".
                senderName = state.userName.takeIf { it.isNotBlank() && it != "You" },
                recipientUid = partnerUid,
                message = message
            )

            if (result.isSuccess) {
                _dashboardState.value = _dashboardState.value.copy(
                    nudgeSentMessage = "Sent a cheer to ${state.partnerName}!"
                )
            } else {
                _dashboardState.value = _dashboardState.value.copy(
                    nudgeSentMessage = "Could not deliver nudge right now."
                )
            }
            delay(2500)
            _dashboardState.value = _dashboardState.value.copy(nudgeSentMessage = null)
        }
    }


    fun writeMockData(count: Long = 1000L) {
        viewModelScope.launch {
            val now = Instant.now()
            val dateStr = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)

            // 1. Read existing local Room aggregate or initialize
            val existing = healthDao.getDailyAggregate(dateStr)
            val updatedSteps = (existing?.totalSteps ?: 0L) + count
            val updatedActiveMinutes = (updatedSteps / 100).coerceAtMost(180)
            val updatedCalories = (existing?.totalCalories ?: 0L) + (count * 0.04).toLong()
            val avgHr = if ((existing?.averageHeartRate ?: 0.0) > 0.0) existing!!.averageHeartRate else 72.0
            val avgO2 = if ((existing?.averageOxygenSaturation ?: 0.0) > 0.0) existing!!.averageOxygenSaturation else 98.0

            val aggregateEntity = com.couplefit.data.local.HealthDailyAggregateEntity(
                dateStr = dateStr,
                totalSteps = updatedSteps,
                totalActiveMinutes = updatedActiveMinutes,
                totalCalories = updatedCalories,
                averageHeartRate = avgHr,
                averageOxygenSaturation = avgO2,
                lastUpdatedTimestamp = now.toEpochMilli()
            )
            healthDao.insertAggregate(aggregateEntity)

            // 2. Also insert a HealthMetricEntity for step records
            val metricEntity = com.couplefit.data.local.HealthMetricEntity(
                id = "STEPS_${now.toEpochMilli()}",
                metricType = "STEPS",
                sourceTimestamp = now.toEpochMilli(),
                rawValue = count.toDouble(),
                normalizedValue = count.toDouble(),
                syncedToRemote = false
            )
            healthDao.insertMetrics(listOf(metricEntity))

            // 3. Immediately reflect in UI State so user sees instant feedback
            val goal = _dashboardState.value.stepsGoal.coerceAtLeast(1L)
            _dashboardState.value = _dashboardState.value.copy(
                steps = updatedSteps,
                stepsProgress = (updatedSteps.toFloat() / goal.toFloat()).coerceIn(0f, 1f),
                activeMinutes = updatedActiveMinutes,
                exerciseProgress = (updatedActiveMinutes.toFloat() / 60f).coerceIn(0f, 1f),
                caloriesBurned = updatedCalories,
                averageHeartRate = avgHr,
                hasTodayData = true,
                lastSyncedAt = now
            )
            _uiState.value = HealthConnectUiState.Success(
                data = AggregatedHealthData(
                    totalSteps = updatedSteps,
                    averageHeartRate = avgHr,
                    totalCalories = updatedCalories
                ),
                lastSyncedAt = now
            )

            // 4. Try to write to Health Connect SDK if available & permitted (non-blocking)
            try {
                healthConnectManager.writeSampleSteps(count)
            } catch (e: Exception) {
                Log.w("HealthConnectVM", "Health Connect SDK write skipped or failed: ${e.message}")
            }

            // 5. Upload to remote partner sync so partner can see the mock steps too
            try {
                val coupleId = _dashboardState.value.coupleId
                val myUid = _dashboardState.value.myUid
                syncRepository.uploadMyDailyAggregate(coupleId, myUid, dateStr, force = true)
            } catch (e: Exception) {
                Log.w("HealthConnectVM", "Remote aggregate sync skipped: ${e.message}")
            }
        }
    }

    /**
     * Increments/simulates partner test steps in Room SSOT (PTR-01).
     * Immediately updates bilateral gauges and charts, enabling full couple verification.
     */
    fun addSamplePartnerSteps(count: Long = 1000L) {
        viewModelScope.launch {
            val dateStr = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            val partnerId = _dashboardState.value.partnerId
            partnerRepository.addPartnerSteps(partnerId, dateStr, count)
        }
    }

    fun openHealthConnect(context: Context) {
        healthConnectManager.openHealthConnect(context)
    }

    fun openHealthConnectSettings(context: Context) {
        healthConnectManager.openSettings(context)
    }

    // Per-metric sharing toggles. Each returns the fields to remove from past days; calories stay
    // shared while workouts are, mirroring the upload payload.
    fun updateShareSteps(enabled: Boolean) = applySharingToggle { myUid ->
        preferencesDataStore.setShareSteps(enabled, myUid)
        if (enabled) emptyList() else listOf("steps")
    }

    fun updateShareWorkouts(enabled: Boolean) = applySharingToggle { myUid ->
        preferencesDataStore.setShareWorkouts(enabled, myUid)
        when {
            enabled -> emptyList()
            preferencesDataStore.getSharingPreferences().shareCalories -> listOf("activeMinutes")
            else -> listOf("activeMinutes", "calories")
        }
    }

    fun updateShareCalories(enabled: Boolean) = applySharingToggle { myUid ->
        preferencesDataStore.setShareCalories(enabled, myUid)
        if (enabled || preferencesDataStore.getSharingPreferences().shareWorkouts) emptyList() else listOf("calories")
    }

    fun updateShareHr(enabled: Boolean) = applySharingToggle { myUid ->
        preferencesDataStore.setShareHr(enabled, myUid)
        if (enabled) emptyList() else listOf("avgHr")
    }

    fun updateShareSpo2(enabled: Boolean) = applySharingToggle { myUid ->
        preferencesDataStore.setShareSpo2(enabled, myUid)
        if (enabled) emptyList() else listOf("avgSpo2")
    }

    /**
     * Saves a sharing toggle, removes newly unshared fields from past days, then force-uploads today
     * so its doc matches the current prefs now instead of after the 15-minute throttle (and replaces
     * any older upload still in flight). NonCancellable: leaving Settings clears viewModelScope, which
     * must not abort the revoke halfway. Best effort: failures are logged, never surfaced.
     */
    private fun applySharingToggle(persist: suspend (myUid: String) -> List<String>) {
        viewModelScope.launch {
            withContext(NonCancellable) {
                val state = _dashboardState.value
                val fieldsToRevoke = persist(state.myUid)
                if (state.coupleId.isBlank() || state.coupleId == PLACEHOLDER_COUPLE_ID) return@withContext
                fieldsToRevoke.forEach { field ->
                    try {
                        syncRepository.revokeSharedMetric(state.coupleId, state.myUid, field)
                    } catch (e: Exception) {
                        Log.w("Sync", "Failed to revoke shared $field", e)
                    }
                }
                try {
                    val dateStr = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
                    val result = syncRepository.uploadMyDailyAggregate(state.coupleId, state.myUid, dateStr, force = true)
                    if (result is com.couplefit.domain.repository.SyncResult.Failure) {
                        Log.w("Sync", "Upload after sharing change failed: ${result.error.message}")
                    }
                } catch (e: Exception) {
                    Log.w("Sync", "Upload after sharing change failed", e)
                }
            }
        }
    }
}
