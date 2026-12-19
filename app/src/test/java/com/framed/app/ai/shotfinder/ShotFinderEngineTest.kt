package com.framed.app.ai.shotfinder

import com.framed.app.ai.detection.DetectedSubject
import com.framed.app.ai.detection.NormBox
import com.framed.app.ai.detection.SubjectKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShotFinderEngineTest {
    private fun face(cx: Float, cy: Float, side: Float = 0.2f) =
        DetectedSubject(SubjectKind.FACE, null, NormBox(cx - side / 2, cy - side / 2, cx + side / 2, cy + side / 2))

    @Test fun startsWithNoSubject() {
        assertEquals(ShotStatus.NO_SUBJECT, ShotFinderEngine().update(null, 0L).status)
    }

    @Test fun firstSubjectIsShownAtOnce() {
        val engine = ShotFinderEngine()
        val state = engine.update(face(0.2f, 0.38f), 1_000L)
        assertEquals(ShotStatus.GUIDING, state.status)
        assertEquals(MoveKind.MOVE_LEFT, state.move)
        assertNotNull(state.target)
    }

    @Test fun aNewInstructionMustHoldBeforeItReplacesTheOldOne() {
        val engine = ShotFinderEngine(confirmMs = 450L)
        assertEquals(MoveKind.MOVE_LEFT, engine.update(face(0.2f, 0.38f), 1_000L).move)
        // The subject now sits on the target (left third).
        for (t in 1_100L..1_400L step 100L) {
            assertEquals("t=$t", MoveKind.MOVE_LEFT, engine.update(face(1f / 3f, 0.38f), t).move)
        }
        assertEquals(ShotStatus.READY, engine.update(face(1f / 3f, 0.38f), 1_600L).status)
    }

    @Test fun aGlitchOfOneFrameDoesNotChangeTheInstruction() {
        val engine = ShotFinderEngine(confirmMs = 450L)
        engine.update(face(0.2f, 0.38f), 1_000L)
        engine.update(face(1f / 3f, 0.38f), 1_100L) // one frame on target
        assertEquals(MoveKind.MOVE_LEFT, engine.update(face(0.2f, 0.38f), 1_200L).move)
    }

    @Test fun leavingReadyAlsoNeedsAHold() {
        val engine = ShotFinderEngine(confirmMs = 450L)
        engine.update(face(1f / 3f, 0.38f), 1_000L)
        assertEquals(ShotStatus.READY, engine.update(face(1f / 3f, 0.38f), 1_050L).status)
        assertEquals(ShotStatus.READY, engine.update(face(0.15f, 0.38f), 1_100L).status)
        assertEquals(ShotStatus.GUIDING, engine.update(face(0.15f, 0.38f), 1_600L).status)
    }

    @Test fun guidanceStaysBrieflyAfterTheSubjectDisappears() {
        val engine = ShotFinderEngine(clearMs = 800L)
        engine.update(face(0.2f, 0.38f), 1_000L)
        assertEquals(ShotStatus.GUIDING, engine.update(null, 1_300L).status)
        assertEquals(ShotStatus.NO_SUBJECT, engine.update(null, 1_900L).status)
        assertEquals(null, engine.update(null, 2_000L).target)
    }

    @Test fun tinySubjectGivesAnHonestFallback() {
        val state = ShotFinderEngine().update(face(0.5f, 0.5f, side = 0.05f), 1_000L)
        assertEquals(ShotStatus.TOO_SMALL, state.status)
        assertEquals(null, state.target)
    }

    @Test fun scoreStaysInRangeAndRisesAsTheSubjectApproachesTheTarget() {
        val engine = ShotFinderEngine()
        val far = engine.update(face(0.1f, 0.38f), 1_000L).score
        var near = far
        for (i in 1..8) near = engine.update(face(0.3f, 0.38f), 1_000L + i * 100L).score
        assertTrue(far in 0f..1f && near in 0f..1f)
        assertTrue(near > far)
    }

    @Test fun resetForgetsEverything() {
        val engine = ShotFinderEngine()
        engine.update(face(0.2f, 0.38f), 1_000L)
        engine.reset()
        assertEquals(ShotStatus.NO_SUBJECT, engine.update(null, 1_100L).status)
    }
}
