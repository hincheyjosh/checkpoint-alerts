package com.checkpointalerts.app

import com.checkpointalerts.app.ui.backgroundUsageStatusLine
import com.checkpointalerts.app.ui.batteryOptimizationStatusLine
import com.checkpointalerts.app.ui.batteryWarningText
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The battery warning is driven by two separate settings: background
 * usage (the toggle on the app's page) and battery optimization (the
 * Doze exemption). All four combinations are covered here.
 */
class BatteryStatusTest {

    @Test
    fun noWarningWhenBothSettingsFine() {
        assertNull(batteryWarningText(backgroundRestricted = false, batteryOptimizationOn = false))
    }

    @Test
    fun warningNamesBackgroundUsageWhenRestricted() {
        val text = batteryWarningText(backgroundRestricted = true, batteryOptimizationOn = false)
        assertTrue(text!!.contains("Background usage is off"))
        assertTrue(!text.contains("Battery optimization is on"))
    }

    @Test
    fun warningNamesOptimizationWhenNotExempt() {
        val text = batteryWarningText(backgroundRestricted = false, batteryOptimizationOn = true)
        assertTrue(text!!.contains("Battery optimization is on"))
        assertTrue(!text.contains("Background usage is off"))
    }

    @Test
    fun warningNamesBothWhenBothRestricted() {
        val text = batteryWarningText(backgroundRestricted = true, batteryOptimizationOn = true)
        assertTrue(text!!.contains("Background usage is off"))
        assertTrue(text.contains("Battery optimization is on"))
    }

    @Test
    fun backgroundUsageStatusLines() {
        assertTrue(backgroundUsageStatusLine(true).contains("Background usage is off"))
        assertTrue(backgroundUsageStatusLine(false).contains("Background usage is on"))
    }

    @Test
    fun batteryOptimizationStatusLines() {
        assertTrue(batteryOptimizationStatusLine(true).contains("Battery optimization is on"))
        assertTrue(batteryOptimizationStatusLine(false).contains("Battery optimization is off"))
    }
}
