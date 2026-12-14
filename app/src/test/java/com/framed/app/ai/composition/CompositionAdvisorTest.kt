package com.framed.app.ai.composition

import com.framed.app.ai.detection.DetectedSubject
import com.framed.app.ai.detection.NormBox
import com.framed.app.ai.detection.SubjectKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompositionAdvisorTest {
    private fun obj(l: Float, t: Float, r: Float, b: Float) =
        DetectedSubject(SubjectKind.OBJECT, 1, NormBox(l, t, r, b))

    private fun face(l: Float, t: Float, r: Float, b: Float) =
        DetectedSubject(SubjectKind.FACE, 1, NormBox(l, t, r, b))

    private fun kind(s: DetectedSubject) = CompositionAdvisor.advise(s).kind

    @Test
    fun objectOnLeftThirdIsGood() {
        // centre x = 1/3
        assertEquals(HintKind.GOOD, kind(obj(0.23f, 0.35f, 0.43f, 0.65f)))
    }

    @Test
    fun centredObjectIsGood() {
        assertEquals(HintKind.GOOD, kind(obj(0.4f, 0.35f, 0.6f, 0.65f)))
    }

    @Test
    fun subjectTooFarRightOfThirdMovesCameraRight() {
        // centre x = 0.80, nearest target 2/3: subject is right of it, so the camera moves right.
        assertEquals(HintKind.MOVE_RIGHT, kind(obj(0.70f, 0.35f, 0.90f, 0.65f)))
    }

    @Test
    fun subjectTooFarLeftOfThirdMovesCameraLeft() {
        // centre x = 0.20, nearest target 1/3: subject is left of it, so the camera moves left.
        assertEquals(HintKind.MOVE_LEFT, kind(obj(0.10f, 0.35f, 0.30f, 0.65f)))
    }

    @Test
    fun cutOffOnLeft() {
        assertEquals(HintKind.CUT_OFF_LEFT, kind(obj(-0.1f, 0.3f, 0.3f, 0.6f)))
    }

    @Test
    fun cutOffOnRight() {
        assertEquals(HintKind.CUT_OFF_RIGHT, kind(obj(0.7f, 0.3f, 1.1f, 0.6f)))
    }

    @Test
    fun cutOffOnTopAndBottom() {
        assertEquals(HintKind.CUT_OFF_TOP, kind(obj(0.4f, -0.1f, 0.6f, 0.3f)))
        assertEquals(HintKind.CUT_OFF_BOTTOM, kind(obj(0.4f, 0.7f, 0.6f, 1.1f)))
    }

    @Test
    fun wideSubjectCutOnBothSidesAsksForWiderShot() {
        val hint = CompositionAdvisor.advise(obj(-0.1f, 0.2f, 1.1f, 0.8f))
        assertEquals(HintKind.TOO_CLOSE, hint.kind)
        assertEquals("Try a wider composition.", hint.message)
    }

    @Test
    fun subjectCutAtTopAndBottomAsksForWiderShot() {
        assertEquals(HintKind.TOO_CLOSE, kind(obj(0.3f, -0.1f, 0.7f, 1.1f)))
        assertEquals(HintKind.TOO_CLOSE, kind(face(0.3f, 0.0f, 0.7f, 1.0f)))
    }

    @Test
    fun largeObjectIsTooClose() {
        assertEquals(HintKind.TOO_CLOSE, kind(obj(0.05f, 0.05f, 0.95f, 0.95f)))
    }

    @Test
    fun tinyObjectIsTooFar() {
        assertEquals(HintKind.TOO_FAR, kind(obj(0.45f, 0.45f, 0.5f, 0.5f)))
    }

    @Test
    fun faceNearBottomIsNotCutOff() {
        // Face touching the bottom edge is a normal portrait crop, so it is judged on other rules.
        val hint = kind(face(0.4f, 0.5f, 0.6f, 1.0f))
        assertTrue(hint != HintKind.CUT_OFF_BOTTOM)
    }

    @Test
    fun faceTooHighNeedsHeadroom() {
        assertEquals(HintKind.HEADROOM_LOW, kind(face(0.4f, 0.03f, 0.6f, 0.30f)))
    }

    @Test
    fun faceTooLowHasTooMuchSpaceAbove() {
        assertEquals(HintKind.HEADROOM_HIGH, kind(face(0.4f, 0.55f, 0.6f, 0.8f)))
    }

    @Test
    fun goodPortraitFace() {
        assertEquals(HintKind.GOOD, kind(face(0.4f, 0.15f, 0.6f, 0.40f)))
    }

    @Test
    fun mainSubjectPrefersTrackedThenLargestFaceThenLargestObject() {
        val smallFace = face(0.1f, 0.1f, 0.2f, 0.2f)
        val bigFace = face(0.4f, 0.4f, 0.7f, 0.7f)
        val bigObject = obj(0.0f, 0.0f, 0.9f, 0.9f)
        val tracked = obj(0.3f, 0.3f, 0.4f, 0.4f)

        assertEquals(tracked, CompositionAdvisor.mainSubject(listOf(smallFace, bigFace, bigObject), tracked))
        assertEquals(bigFace, CompositionAdvisor.mainSubject(listOf(smallFace, bigFace, bigObject), null))
        assertEquals(bigObject, CompositionAdvisor.mainSubject(listOf(bigObject, tracked), null))
        assertNull(CompositionAdvisor.mainSubject(emptyList(), null))
    }
}
