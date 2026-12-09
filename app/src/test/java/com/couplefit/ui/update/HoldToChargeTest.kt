package com.couplefit.ui.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The hold-to-charge rhythm and copy: ticks, the accelerating fill, whole percents, and each state's words. */
class HoldToChargeTest {

    @Test
    fun `ticks come every 12 percent, then every 6 percent from 70`() {
        val gaps = HoldToCharge.TICKS.toList().zipWithNext { a, b -> b - a }
        gaps.take(4).forEach { assertEquals(0.12f, it, 1e-4f) }
        gaps.drop(5).forEach { assertEquals(0.06f, it, 1e-4f) }
        assertEquals(0, HoldToCharge.ticksCrossed(0.11f))
        assertEquals(5, HoldToCharge.ticksCrossed(0.65f))
        assertEquals(HoldToCharge.TICKS.size, HoldToCharge.ticksCrossed(1f))
    }

    @Test
    fun `the charge accelerates, so the last fifth of the hold fills the most`() {
        assertEquals(0f, HoldToCharge.charge(0f), 0f)
        assertEquals(1f, HoldToCharge.charge(1f), 1e-4f)
        val firstFifth = HoldToCharge.charge(0.2f)
        val lastFifth = 1f - HoldToCharge.charge(0.8f)
        assertTrue("last fifth fills $lastFifth", lastFifth > 0.25f)
        assertTrue(lastFifth > firstFifth * 3)
        var previous = 0f
        for (i in 1..100) {
            val c = HoldToCharge.charge(i / 100f)
            assertTrue(c >= previous)
            previous = c
        }
    }

    @Test
    fun `percent rounds down and is immune to float noise`() {
        assertEquals(57, HoldToCharge.percent(0.57f))
        assertEquals(99, HoldToCharge.percent(0.996f))
        assertEquals(100, HoldToCharge.percent(1f))
        assertEquals(0, HoldToCharge.percent(-0.2f))
    }

    @Test
    fun `only idle, error and charging take a hold`() {
        assertTrue(HoldToCharge.isChargeable(UpdateUiState.Idle))
        assertTrue(HoldToCharge.isChargeable(UpdateUiState.Error("x")))
        assertTrue(HoldToCharge.isChargeable(UpdateUiState.Charging(0.3f)))
        assertFalse(HoldToCharge.isChargeable(UpdateUiState.Charged))
        assertFalse(HoldToCharge.isChargeable(UpdateUiState.Downloading(0.3f)))
        assertFalse(HoldToCharge.isChargeable(UpdateUiState.ReadyToInstall))
    }

    @Test
    fun `copy follows each state`() {
        assertEquals("Press & hold the badge to install", HoldToCharge.subtitle(UpdateUiState.Idle))
        assertEquals(
            "Press & hold to charge and install • 42% Charged",
            HoldToCharge.subtitle(UpdateUiState.Charging(0.42f))
        )
        assertEquals("Downloading update…", HoldToCharge.subtitle(UpdateUiState.Downloading(0.3f)))
        assertEquals("Tap the badge to install", HoldToCharge.subtitle(UpdateUiState.ReadyToInstall))
        assertEquals("The download stopped.", HoldToCharge.subtitle(UpdateUiState.Error("The download stopped.")))

        assertEquals("Hold to power up v2.0.4", HoldToCharge.headline("v2.0.4", UpdateUiState.Idle))
        assertEquals("Hold to power up v2.0.4", HoldToCharge.headline("v2.0.4", UpdateUiState.Charging(0.5f)))
        assertEquals("Powering up v2.0.4", HoldToCharge.headline("v2.0.4", UpdateUiState.Downloading(0.1f)))
        assertEquals("v2.0.4 is ready", HoldToCharge.headline("v2.0.4", UpdateUiState.ReadyToInstall))
    }
}
