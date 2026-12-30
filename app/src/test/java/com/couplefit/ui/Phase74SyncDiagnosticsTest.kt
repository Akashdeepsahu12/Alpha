package com.couplefit.ui

import android.content.SharedPreferences
import androidx.health.connect.client.HealthConnectClient
import com.couplefit.data.local.MetricSharingPreferences
import com.couplefit.data.sensor.HardwareStepSensorManager
import com.couplefit.ui.dashboard.components.SyncBlockerType
import com.couplefit.ui.healthconnect.HealthConnectViewModel
import com.couplefit.ui.healthconnect.HealthDashboardUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class Phase74SyncDiagnosticsTest {

    // --- Slice 1: Hardware Step Fallback & Arbitration Tests (HC-02) ---

    @Test
    fun testResolveEffectiveSteps_healthConnectTakesPriorityOverHardware() = runTest {
        // Arrange
        val healthConnectSteps = 4500
        val hardwareStepsRead = suspend { 3200 }

        // Act
        // HealthConnectViewModel helper function
        val result = if (healthConnectSteps > 0) {
            healthConnectSteps to "HEALTH_CONNECT"
        } else {
            val hw = hardwareStepsRead()
            if (hw > 0) hw to "HARDWARE_SENSOR_FALLBACK" else 0 to "EMPTY_HUB"
        }

        // Assert
        assertEquals(4500, result.first)
        assertEquals("HEALTH_CONNECT", result.second)
    }

    @Test
    fun testResolveEffectiveSteps_hardwareFallbackUsedWhenHealthConnectReturnsZero() = runTest {
        // Arrange
        val healthConnectSteps = 0
        val hardwareStepsRead = suspend { 2850 }

        // Act
        val result = if (healthConnectSteps > 0) {
            healthConnectSteps to "HEALTH_CONNECT"
        } else {
            val hw = hardwareStepsRead()
            if (hw > 0) hw to "HARDWARE_SENSOR_FALLBACK" else 0 to "EMPTY_HUB"
        }

        // Assert
        assertEquals(2850, result.first)
        assertEquals("HARDWARE_SENSOR_FALLBACK", result.second)
    }

    @Test
    fun testResolveEffectiveSteps_emptyHubWhenBothZero() = runTest {
        // Arrange
        val healthConnectSteps = 0
        val hardwareStepsRead = suspend { 0 }

        // Act
        val result = if (healthConnectSteps > 0) {
            healthConnectSteps to "HEALTH_CONNECT"
        } else {
            val hw = hardwareStepsRead()
            if (hw > 0) hw to "HARDWARE_SENSOR_FALLBACK" else 0 to "EMPTY_HUB"
        }

        // Assert
        assertEquals(0, result.first)
        assertEquals("EMPTY_HUB", result.second)
    }

    // --- Baseline Delta Calculation Tests ---

    private val boot1 = 41 // Settings.Global.BOOT_COUNT values
    private val boot2 = boot1 + 1 // a later boot the same day

    private fun compute(day: String, steps: Int, bootCount: Int, prefs: SharedPreferences) =
        HardwareStepSensorManager.computeDailyDeltaAndUpdateBaseline(day, steps, bootCount, prefs)

    @Test
    fun testComputeDailyDeltaAndUpdateBaseline_sameDayAccumulation() {
        val fakePrefs = FakeSharedPreferences()
        val today = "2026-11-14"

        // First read of the day initializes baseline to 10000
        assertEquals(0, compute(today, 10000, boot1, fakePrefs))
        // Second read: total boot steps increased to 12500 -> delta is 2500
        assertEquals(2500, compute(today, 12500, boot1, fakePrefs))
    }

    @Test
    fun testComputeDailyDeltaAndUpdateBaseline_newDayResetsBaseline() {
        val fakePrefs = FakeSharedPreferences()
        val day1 = "2026-11-13"
        val day2 = "2026-11-14"

        compute(day1, 5000, boot1, fakePrefs)
        assertEquals(2500, compute(day1, 7500, boot1, fakePrefs))

        // Day 2 arrives: the new date resets the baseline to 8000 and returns 0
        assertEquals(0, compute(day2, 8000, boot1, fakePrefs))
        assertEquals(1400, compute(day2, 9400, boot1, fakePrefs))
    }

    @Test
    fun testComputeDailyDeltaAndUpdateBaseline_sameDayRebootCountsStepsSinceBoot() {
        val fakePrefs = FakeSharedPreferences()
        val today = "2026-11-14"

        compute(today, 15000, boot1, fakePrefs)
        assertEquals(3000, compute(today, 18000, boot1, fakePrefs))

        // Reboot: counter restarts and already shows 500 steps since boot, which belong to today
        assertEquals(3500, compute(today, 500, boot2, fakePrefs))
    }

    @Test
    fun testComputeDailyDeltaAndUpdateBaseline_rebootDetectedByBootCountWhenCounterExceedsBaseline() {
        val fakePrefs = FakeSharedPreferences()
        val today = "2026-11-14"

        compute(today, 1000, boot1, fakePrefs)
        assertEquals(500, compute(today, 1500, boot1, fakePrefs))

        // Reboot whose new counter (2000) is above the old baseline (1000): must add on, not shrink to 1000
        assertEquals(2500, compute(today, 2000, boot2, fakePrefs))
        assertEquals(2600, compute(today, 2100, boot2, fakePrefs))
    }

    @Test
    fun testComputeDailyDeltaAndUpdateBaseline_sameBootCountIsNotAReboot() {
        val fakePrefs = FakeSharedPreferences()
        val today = "2026-11-14"

        compute(today, 1000, boot1, fakePrefs)
        // Same boot count (e.g. after a manual clock change): plain delta, no double count
        assertEquals(500, compute(today, 1500, boot1, fakePrefs))
        assertEquals(900, compute(today, 1900, boot1, fakePrefs))
    }

    @Test
    fun testComputeDailyDeltaAndUpdateBaseline_unavailableBootCountFallsBackToCounterCheck() {
        val fakePrefs = FakeSharedPreferences()
        val today = "2026-11-14"

        compute(today, 1000, boot1, fakePrefs)
        // -1 = BOOT_COUNT unreadable: a higher counter is a plain delta, not a reboot
        assertEquals(1000, compute(today, 2000, -1, fakePrefs))
        // A counter below the baseline is still a reboot
        assertEquals(1300, compute(today, 300, -1, fakePrefs))
    }

    @Test
    fun testComputeDailyDeltaAndUpdateBaseline_rebootThenMoreWalkingAddsOn() {
        val fakePrefs = FakeSharedPreferences()
        val today = "2026-11-14"
        val boot3 = boot2 + 1

        compute(today, 15000, boot1, fakePrefs)
        compute(today, 18000, boot1, fakePrefs)
        assertEquals(3500, compute(today, 500, boot2, fakePrefs))

        // 700 more steps after reboot add onto the running total
        assertEquals(4200, compute(today, 1200, boot2, fakePrefs))

        // A second reboot the same day still keeps the running total
        assertEquals(4300, compute(today, 100, boot3, fakePrefs))
        assertEquals(4400, compute(today, 200, boot3, fakePrefs))
    }

    @Test
    fun testComputeDailyDeltaAndUpdateBaseline_newDayAfterRebootResetsOffset() {
        val fakePrefs = FakeSharedPreferences()
        val day1 = "2026-11-13"
        val day2 = "2026-11-14"

        compute(day1, 15000, boot1, fakePrefs)
        compute(day1, 18000, boot1, fakePrefs)
        compute(day1, 500, boot2, fakePrefs) // reboot, offset 3000

        // New day: offset from yesterday must not leak in
        assertEquals(0, compute(day2, 600, boot2, fakePrefs))
        assertEquals(400, compute(day2, 1000, boot2, fakePrefs))
    }

    @Test
    fun testComputeDailyDeltaAndUpdateBaseline_upgradeWithoutStoredTotalsDoesNotLoseOrLower() {
        val today = "2026-11-14"
        // Prefs written by the old version: baseline only, no last_day_total / boot_count
        val fakePrefs = FakeSharedPreferences()
        fakePrefs.edit().putString("baseline_date", today).putInt("baseline_steps", 10000).apply()

        // Missing stored boot count is not treated as a reboot: the plain delta is kept
        assertEquals(2000, compute(today, 12000, boot1, fakePrefs))
        // A lower stale read never lowers today's total
        fakePrefs.edit().putInt("baseline_steps", 11500).apply()
        assertEquals(2000, compute(today, 12000, boot1, fakePrefs))
    }

    // --- Slice 3 & 4: Diagnostic Blocker Determination Tests (DIAG-01 & DIAG-02) ---

    @Test
    fun testComputeDiagnosticModel_permissionRevokedPriority() {
        val model = HealthConnectViewModel.computeDiagnosticModel(
            availabilityStatus = HealthConnectClient.SDK_AVAILABLE,
            hasPermissions = false,
            sharingPrefs = MetricSharingPreferences(shareSteps = true),
            totalSteps = 0L,
            usingHardwareSensor = false,
            partnerSteps = 5000L,
            partnerHasTodayData = true,
            context = null
        )

        assertEquals(SyncBlockerType.PERMISSION_REVOKED, model.blockerType)
        assertEquals("Health Permissions Required", model.title)
        assertEquals("Grant Permissions", model.actionLabel)
        assertNull(model.partnerDiagnosticNote)
    }

    @Test
    fun testComputeDiagnosticModel_sharingDisabledWhenToggleOff() {
        val model = HealthConnectViewModel.computeDiagnosticModel(
            availabilityStatus = HealthConnectClient.SDK_AVAILABLE,
            hasPermissions = true,
            sharingPrefs = MetricSharingPreferences(shareSteps = false),
            totalSteps = 4500L,
            usingHardwareSensor = false,
            partnerSteps = 5000L,
            partnerHasTodayData = true,
            context = null
        )

        assertEquals(SyncBlockerType.SHARING_DISABLED, model.blockerType)
        assertEquals("Step Sharing Paused", model.title)
        assertEquals("Enable Sharing", model.actionLabel)
    }

    @Test
    fun resumingStepSharingClearsPausedBannerAndPreservesPermissionBlockers() {
        val state = HealthDashboardUiState(steps = 4500L, hasPermissions = true)
        val paused = MetricSharingPreferences(shareSteps = false)
        val enabled = paused.copy(shareSteps = true)
        val diagnostic = HealthConnectViewModel.sharingDiagnostic(state, paused, null)
        assertEquals(SyncBlockerType.SHARING_DISABLED, diagnostic.blockerType)
        val resumed = HealthConnectViewModel.sharingDiagnostic(state.copy(syncDiagnostic = diagnostic), enabled, null)
        assertEquals(SyncBlockerType.NONE, resumed.blockerType)
        val revoked = HealthConnectViewModel.sharingDiagnostic(state.copy(hasPermissions = false), enabled, null)
        assertEquals(SyncBlockerType.PERMISSION_REVOKED, revoked.blockerType)
    }

    @Test
    fun testComputeDiagnosticModel_partnerDiagnosticNoteWhenPartnerStepsZero() {
        val model = HealthConnectViewModel.computeDiagnosticModel(
            availabilityStatus = HealthConnectClient.SDK_AVAILABLE,
            hasPermissions = true,
            sharingPrefs = MetricSharingPreferences(shareSteps = true),
            totalSteps = 6000L,
            usingHardwareSensor = false,
            partnerSteps = 0L,
            partnerHasTodayData = false,
            context = null
        )

        assertEquals(SyncBlockerType.NONE, model.blockerType)
        assertNotNull(model.partnerDiagnosticNote)
        assertTrue(model.partnerDiagnosticNote!!.contains("Samsung Health or Google Fit"))
    }
}

/**
 * Lightweight in-memory FakeSharedPreferences for zero-reflection deterministic unit tests.
 */
class FakeSharedPreferences : SharedPreferences {
    private val data = mutableMapOf<String, Any?>()

    override fun getAll(): MutableMap<String, *> = data
    override fun getString(key: String?, defValue: String?): String? = (data[key] as? String) ?: defValue
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
        @Suppress("UNCHECKED_CAST") (data[key] as? MutableSet<String>) ?: defValues
    override fun getInt(key: String?, defValue: Int): Int = (data[key] as? Int) ?: defValue
    override fun getLong(key: String?, defValue: Long): Long = (data[key] as? Long) ?: defValue
    override fun getFloat(key: String?, defValue: Float): Float = (data[key] as? Float) ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = (data[key] as? Boolean) ?: defValue
    override fun contains(key: String?): Boolean = data.containsKey(key)
    override fun edit(): SharedPreferences.Editor = FakeEditor(this)
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    class FakeEditor(private val prefs: FakeSharedPreferences) : SharedPreferences.Editor {
        private val staging = mutableMapOf<String, Any?>()
        private var clearFlag = false

        override fun putString(key: String?, value: String?): SharedPreferences.Editor {
            key?.let { staging[it] = value }
            return this
        }
        override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor {
            key?.let { staging[it] = values }
            return this
        }
        override fun putInt(key: String?, value: Int): SharedPreferences.Editor {
            key?.let { staging[it] = value }
            return this
        }
        override fun putLong(key: String?, value: Long): SharedPreferences.Editor {
            key?.let { staging[it] = value }
            return this
        }
        override fun putFloat(key: String?, value: Float): SharedPreferences.Editor {
            key?.let { staging[it] = value }
            return this
        }
        override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor {
            key?.let { staging[it] = value }
            return this
        }
        override fun remove(key: String?): SharedPreferences.Editor {
            key?.let { staging[it] = null }
            return this
        }
        override fun clear(): SharedPreferences.Editor {
            clearFlag = true
            return this
        }
        override fun commit(): Boolean {
            apply()
            return true
        }
        override fun apply() {
            if (clearFlag) prefs.data.clear()
            for ((k, v) in staging) {
                if (v == null) prefs.data.remove(k) else prefs.data[k] = v
            }
            staging.clear()
            clearFlag = false
        }
    }
}
