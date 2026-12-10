package com.framed.app.ai.tracking

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusAimPolicyTest {
    @Test
    fun firstAimIsImmediate() {
        assertTrue(FocusAimPolicy().shouldAim(0.5f, 0.5f, 0L))
    }

    @Test
    fun smallMovementDoesNotReaim() {
        val p = FocusAimPolicy(minIntervalMs = 1000L, minMove = 0.1f)
        p.shouldAim(0.5f, 0.5f, 0L)
        assertFalse(p.shouldAim(0.52f, 0.5f, 5000L))
    }

    @Test
    fun largeMovementTooSoonDoesNotReaim() {
        val p = FocusAimPolicy(minIntervalMs = 1000L, minMove = 0.1f)
        p.shouldAim(0.5f, 0.5f, 0L)
        assertFalse(p.shouldAim(0.8f, 0.5f, 500L))
    }

    @Test
    fun largeMovementAfterIntervalReaims() {
        val p = FocusAimPolicy(minIntervalMs = 1000L, minMove = 0.1f)
        p.shouldAim(0.5f, 0.5f, 0L)
        assertTrue(p.shouldAim(0.8f, 0.5f, 1500L))
    }

    @Test
    fun resetAllowsImmediateAim() {
        val p = FocusAimPolicy()
        p.shouldAim(0.5f, 0.5f, 0L)
        p.reset()
        assertTrue(p.shouldAim(0.5f, 0.5f, 10L))
    }
}
