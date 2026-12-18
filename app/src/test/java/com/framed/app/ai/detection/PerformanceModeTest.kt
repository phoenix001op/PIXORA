package com.framed.app.ai.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceModeTest {
    @Test fun idsAreUniqueAndRoundTrip() {
        assertEquals(PerformanceMode.entries.size, PerformanceMode.entries.map { it.id }.toSet().size)
        for (mode in PerformanceMode.entries) assertEquals(mode, PerformanceMode.fromId(mode.id))
    }

    @Test fun unknownOrMissingFallsBackToStandard() {
        assertEquals(PerformanceMode.STANDARD, PerformanceMode.fromId(null))
        assertEquals(PerformanceMode.STANDARD, PerformanceMode.fromId("turbo"))
    }

    @Test fun saverIsSlowerThanStandard() {
        assertTrue(PerformanceMode.BATTERY_SAVER.analysisIntervalMs > PerformanceMode.STANDARD.analysisIntervalMs)
    }

    @Test fun standardKeepsTheStage4Interval() {
        assertEquals(120L, PerformanceMode.STANDARD.analysisIntervalMs)
    }
}
