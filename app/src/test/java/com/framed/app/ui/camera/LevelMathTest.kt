package com.framed.app.ui.camera

import org.junit.Assert.assertEquals
import org.junit.Test

class LevelMathTest {
    @Test
    fun uprightDegreesUsesNearestPortraitOrLandscapeOrientation() {
        assertEquals(0f, LevelMath.uprightDegrees(0f, 9.8f), 0.001f)
        assertEquals(0f, LevelMath.uprightDegrees(9.8f, 0f), 0.001f)
        assertEquals(0f, LevelMath.uprightDegrees(0f, -9.8f), 0.001f)
    }

    @Test
    fun deltaWrapsAcrossUprightBoundary() {
        assertEquals(2f, LevelMath.delta(-44f, 44f), 0.001f)
        assertEquals(-2f, LevelMath.delta(44f, -44f), 0.001f)
    }

    @Test
    fun calibrationReferenceProducesZeroTilt() {
        val calibration = 12.5f
        assertEquals(0f, LevelMath.delta(calibration, calibration), 0.001f)
        assertEquals(1.5f, LevelMath.delta(14f, calibration), 0.001f)
    }

    @Test
    fun smoothingUsesShortestPeriodicDifference() {
        assertEquals(44.44f, LevelMath.smooth(44f, -44f, 0.22f), 0.01f)
        assertEquals(10f, LevelMath.smooth(null, 10f), 0.001f)
    }
}
