package com.couplefit.data.sensor

import android.content.Context
import android.content.SharedPreferences
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class HardwareStepSensorManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val sensorManager: SensorManager? =
        context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val stepSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    private val prefs: SharedPreferences =
        context.getSharedPreferences("couplefit_hw_step_baseline", Context.MODE_PRIVATE)

    val isHardwareSensorAvailable: Boolean
        get() = stepSensor != null

    /**
     * Reads cumulative boot steps from Sensor.TYPE_STEP_COUNTER and computes today's delta.
     * Used as a zero-friction fallback when Health Connect returns 0 steps ("Empty Hub").
     * Strictly read-only: never writes back to Health Connect (ADR-002).
     */
    suspend fun readTodayHardwareSteps(): Int {
        val manager = sensorManager ?: return 0
        val sensor = stepSensor ?: return 0

        val totalBootSteps = withTimeoutOrNull(1500L) {
            suspendCancellableCoroutine<Int?> { continuation ->
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent?) {
                        val value = event?.values?.firstOrNull()?.toInt()
                        manager.unregisterListener(this)
                        if (continuation.isActive) continuation.resume(value)
                    }

                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                }

                val registered = manager.registerListener(
                    listener,
                    sensor,
                    SensorManager.SENSOR_DELAY_UI
                )
                if (!registered && continuation.isActive) {
                    continuation.resume(null)
                }
                continuation.invokeOnCancellation {
                    manager.unregisterListener(listener)
                }
            }
        } ?: return 0

        return computeDailyDeltaAndUpdateBaseline(
            todayKey = LocalDate.now().toString(),
            totalBootSteps = totalBootSteps,
            bootCount = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1),
            prefs = prefs
        )
    }

    companion object {
        /** [bootCount] is Settings.Global.BOOT_COUNT, or -1 when it can't be read. */
        @Synchronized // overlapping syncs read and write the same baseline
        internal fun computeDailyDeltaAndUpdateBaseline(
            todayKey: String,
            totalBootSteps: Int,
            bootCount: Int,
            prefs: SharedPreferences
        ): Int {
            val savedDate = prefs.getString("baseline_date", null)
            val savedBaseline = prefs.getInt("baseline_steps", -1)
            val savedBootCount = prefs.getInt("boot_count", -1)
            val lastDayTotal = prefs.getInt("last_day_total", 0)

            // New calendar day (or first ever read): start the day from zero.
            if (savedDate != todayKey || savedBaseline < 0) {
                prefs.edit()
                    .putString("baseline_date", todayKey)
                    .putInt("baseline_steps", totalBootSteps)
                    .putInt("day_offset_steps", 0)
                    .putInt("last_day_total", 0)
                    .putInt("boot_count", bootCount)
                    .apply()
                return 0
            }

            // The counter check alone misses a reboot whose new counter already exceeds the old baseline,
            // so a changed boot count also counts; unlike wall-clock boot time it ignores manual clock
            // changes. No stored or readable count (upgrade, -1) falls back to the counter check.
            val rebooted = totalBootSteps < savedBaseline ||
                (savedBootCount >= 0 && bootCount >= 0 && bootCount != savedBootCount)

            // Same-day reboot: the counter restarted at boot, so every step since boot belongs to today
            // and adds onto the total recorded before the reboot.
            if (rebooted) {
                val dayTotal = lastDayTotal + totalBootSteps
                prefs.edit()
                    .putInt("baseline_steps", 0)
                    .putInt("day_offset_steps", lastDayTotal)
                    .putInt("last_day_total", dayTotal)
                    .putInt("boot_count", bootCount)
                    .apply()
                return dayTotal
            }

            // Today's total never goes down, even if a stored offset or baseline is stale.
            val dayTotal = maxOf(lastDayTotal, prefs.getInt("day_offset_steps", 0) + (totalBootSteps - savedBaseline))
            prefs.edit()
                .putInt("last_day_total", dayTotal)
                .putInt("boot_count", bootCount)
                .apply()
            return dayTotal
        }
    }
}
