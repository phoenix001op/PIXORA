package com.framed.app.ai.shotfinder

import com.framed.app.ai.detection.DetectedSubject
import com.framed.app.ai.detection.NormBox
import com.framed.app.ai.detection.SubjectKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShotFinderTest {
    private fun face(l: Float, t: Float, r: Float, b: Float) = DetectedSubject(SubjectKind.FACE, null, NormBox(l, t, r, b))
    private fun item(l: Float, t: Float, r: Float, b: Float) = DetectedSubject(SubjectKind.OBJECT, null, NormBox(l, t, r, b))

    private fun assertBox(l: Float, t: Float, r: Float, b: Float, actual: NormBox?) {
        assertNotNull(actual)
        assertEquals("left", l, actual!!.left, 1e-3f)
        assertEquals("top", t, actual.top, 1e-3f)
        assertEquals("right", r, actual.right, 1e-3f)
        assertEquals("bottom", b, actual.bottom, 1e-3f)
    }

    @Test fun columnStartsFromTheSideOfTheMiddle() {
        assertTrue(ShotFinder.rightColumn(0.7f, null))
        assertTrue(!ShotFinder.rightColumn(0.3f, null))
    }

    @Test fun columnDoesNotFlipNearTheMiddle() {
        assertTrue(ShotFinder.rightColumn(0.47f, true))
        assertTrue(!ShotFinder.rightColumn(0.53f, false))
        assertTrue(!ShotFinder.rightColumn(0.40f, true))
        assertTrue(ShotFinder.rightColumn(0.60f, false))
    }

    @Test fun faceOfGoodSizeMovesToTheThirdWithHeadroom() {
        // 0.2 x 0.2 face, area 0.04 is inside the comfortable range, so only the position changes.
        val target = ShotFinder.target(face(0.4f, 0.3f, 0.6f, 0.5f), right = true)
        assertBox(0.5667f, 0.28f, 0.7667f, 0.48f, target)
    }

    @Test fun objectIsCentredVertically() {
        val target = ShotFinder.target(item(0.1f, 0.1f, 0.4f, 0.4f), right = false)
        assertEquals(0.5f, target!!.centerY, 1e-3f)
        assertEquals(1f / 3f, target.centerX, 1e-3f)
    }

    @Test fun tooLargeSubjectGetsASmallerTarget() {
        val target = ShotFinder.target(face(0.05f, 0.05f, 0.95f, 0.95f), right = true)!!
        assertEquals(0.5f, target.width, 0.01f)
        val move = ShotFinder.nextMove(ShotFinder.measure(NormBox(0.05f, 0.05f, 0.95f, 0.95f), target))
        assertTrue(move == MoveKind.WIDEN || move == MoveKind.MOVE_LEFT || move == MoveKind.TILT_UP)
    }

    @Test fun tooSmallObjectGetsALargerTargetAndMoveCloser() {
        val box = NormBox(0.4f, 0.4f, 0.5f, 0.5f)
        val target = ShotFinder.target(item(0.4f, 0.4f, 0.5f, 0.5f), right = false)!!
        assertEquals(0.245f, target.width, 0.002f)
        assertEquals(MoveKind.MOVE_CLOSER, ShotFinder.nextMove(ShotFinder.measure(box, target)))
    }

    @Test fun subjectBelowTheMinimumAreaGivesNoTarget() {
        assertNull(ShotFinder.target(item(0.45f, 0.45f, 0.5f, 0.5f), right = true))
    }

    @Test fun targetNeverLeavesTheFrame() {
        val kinds = listOf(SubjectKind.FACE, SubjectKind.OBJECT)
        for (kind in kinds) for (l in listOf(-0.3f, 0f, 0.2f, 0.7f, 0.95f)) for (size in listOf(0.08f, 0.3f, 0.8f, 1.2f)) {
            for (right in listOf(true, false)) {
                val s = DetectedSubject(kind, null, NormBox(l, l, l + size, l + size))
                val t = ShotFinder.target(s, right) ?: continue
                assertTrue("$kind $l $size", t.left >= 0f && t.top >= 0f && t.right <= 1f && t.bottom <= 1f)
            }
        }
    }

    @Test fun subjectLeftOfTargetSaysMoveLeft() {
        // Centre (0.2, 0.38); the target centre is (1/3, 0.38): the subject should move right, so the camera goes left.
        val s = face(0.1f, 0.28f, 0.3f, 0.48f)
        val target = ShotFinder.target(s, right = false)!!
        assertEquals(MoveKind.MOVE_LEFT, ShotFinder.nextMove(ShotFinder.measure(s.box, target)))
    }

    @Test fun subjectTooLowSaysTiltDown() {
        val s = face(0.2333f, 0.5f, 0.4333f, 0.7f)
        val target = ShotFinder.target(s, right = false)!!
        assertEquals(MoveKind.TILT_DOWN, ShotFinder.nextMove(ShotFinder.measure(s.box, target)))
    }

    @Test fun subjectTooHighSaysTiltUp() {
        val s = face(0.2333f, 0.02f, 0.4333f, 0.22f)
        val target = ShotFinder.target(s, right = false)!!
        assertEquals(MoveKind.TILT_UP, ShotFinder.nextMove(ShotFinder.measure(s.box, target)))
    }

    @Test fun subjectRightOfTargetSaysMoveRight() {
        val s = face(0.35f, 0.28f, 0.55f, 0.48f) // centre 0.45, left column
        val target = ShotFinder.target(s, right = false)!!
        assertEquals(MoveKind.MOVE_RIGHT, ShotFinder.nextMove(ShotFinder.measure(s.box, target)))
    }

    @Test fun sittingOnTheTargetIsReadyWithFullScore() {
        val s = face(0.2333f, 0.28f, 0.4333f, 0.48f)
        val target = ShotFinder.target(s, right = false)!!
        val m = ShotFinder.measure(s.box, target)
        assertNull(ShotFinder.nextMove(m))
        assertTrue(m.score > 0.98f)
    }

    @Test fun toleranceEdge() {
        val target = NormBox(0.2f, 0.2f, 0.4f, 0.4f)
        fun move(shift: Float) = ShotFinder.nextMove(ShotFinder.measure(NormBox(0.2f - shift, 0.2f, 0.4f - shift, 0.4f), target))
        assertNull(move(0.039f))
        assertEquals(MoveKind.MOVE_LEFT, move(0.05f))
    }

    @Test fun scoreFallsAsTheSubjectMovesAway() {
        val target = NormBox(0.2f, 0.2f, 0.4f, 0.4f)
        var previous = 2f
        for (shift in listOf(0f, 0.05f, 0.1f, 0.2f, 0.4f)) {
            val score = ShotFinder.measure(NormBox(0.2f + shift, 0.2f, 0.4f + shift, 0.4f), target).score
            assertTrue("shift $shift", score < previous)
            assertTrue(score in 0f..1f)
            previous = score
        }
    }

    @Test fun sizeMismatchLowersTheScore() {
        val target = NormBox(0.2f, 0.2f, 0.4f, 0.4f)
        val same = ShotFinder.measure(target, target).score
        val bigger = ShotFinder.measure(NormBox(0.15f, 0.15f, 0.45f, 0.45f), target).score
        assertTrue(bigger < same)
    }
}
