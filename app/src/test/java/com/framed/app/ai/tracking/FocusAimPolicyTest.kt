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
    fun tapThatSelectedTheSubjectIsNotRepeated() {
        val p = FocusAimPolicy()
        p.aimedAt(0.5f, 0.5f, 0L)
        assertFalse(p.shouldAim(0.5f, 0.5f, 100L))
        assertTrue(p.release())
    }

    @Test
    fun tapElsewherePausesFollowingThenResumes() {
        val p = FocusAimPolicy()
        p.shouldAim(0.5f, 0.5f, 0L)
        p.yieldToTap(1000L, holdOffMs = 3000L)
        assertFalse(p.shouldAim(0.9f, 0.5f, 3900L))
        assertTrue(p.shouldAim(0.9f, 0.5f, 4000L))
    }

    @Test
    fun releaseReportsAHeldRegionOnlyOnce() {
        val p = FocusAimPolicy()
        assertFalse(p.release())
        p.shouldAim(0.5f, 0.5f, 0L)
        assertTrue(p.release())
        assertFalse(p.release())
    }

    @Test
    fun resetAllowsImmediateAim() {
        val p = FocusAimPolicy()
        p.shouldAim(0.5f, 0.5f, 0L)
        p.reset()
        assertTrue(p.shouldAim(0.5f, 0.5f, 10L))
    }
}
