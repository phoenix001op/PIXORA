package com.framed.app.ai.composition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HintStabilizerTest {
    private val left = CompositionHint(HintKind.MOVE_LEFT, "Move slightly to the left.")
    private val good = CompositionHint(HintKind.GOOD, "Good composition.")

    @Test
    fun firstHintAppearsOnlyAfterConfirmTime() {
        val s = HintStabilizer(confirmMs = 400L, clearMs = 700L)
        assertNull(s.update(left, 0L))
        assertNull(s.update(left, 300L))
        assertEquals(left, s.update(left, 450L))
    }

    @Test
    fun briefDifferentHintDoesNotReplaceShownOne() {
        val s = HintStabilizer(confirmMs = 400L, clearMs = 700L)
        s.update(left, 0L)
        s.update(left, 500L)
        assertEquals(left, s.update(good, 600L))
        assertEquals(left, s.update(left, 700L))
        assertEquals(left, s.update(good, 750L))
    }

    @Test
    fun sustainedNewHintReplacesShownOne() {
        val s = HintStabilizer(confirmMs = 400L, clearMs = 700L)
        s.update(left, 0L)
        s.update(left, 500L)
        s.update(good, 600L)
        assertEquals(good, s.update(good, 1100L))
    }

    @Test
    fun clearsOnlyAfterSubjectMissingLongEnough() {
        val s = HintStabilizer(confirmMs = 100L, clearMs = 700L)
        s.update(left, 0L)
        s.update(left, 200L)
        assertEquals(left, s.update(null, 600L))
        assertNull(s.update(null, 1000L))
    }

    @Test
    fun resetClearsEverything() {
        val s = HintStabilizer(confirmMs = 0L)
        s.update(left, 0L)
        s.reset()
        assertNull(s.update(null, 10L))
    }
}
