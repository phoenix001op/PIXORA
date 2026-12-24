package com.framed.app.ai.shotfinder

import com.framed.app.ai.detection.DetectedSubject
import com.framed.app.ai.detection.FrameGeometry
import com.framed.app.ai.detection.LumaGrid
import com.framed.app.ai.detection.NormBox
import com.framed.app.ai.detection.PixelRect
import com.framed.app.ai.detection.SubjectKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShotAssistTest {
    private val box = NormBox(0.4f, 0.4f, 0.6f, 0.6f)
    private val face = DetectedSubject(SubjectKind.FACE, null, box)

    @Test fun zoomMatchesTheTargetSize() {
        val twice = NormBox(0.3f, 0.3f, 0.7f, 0.7f)
        assertEquals(2f, ShotFinder.suggestedZoom(box, twice, 1f, 1f, 8f)!!, 1e-3f)
        assertEquals(1f, ShotFinder.suggestedZoom(twice, box, 2f, 1f, 8f)!!, 1e-3f)
    }

    @Test fun zoomStaysInRangeAndIsNotSuggestedForSmallChanges() {
        val twice = NormBox(0.3f, 0.3f, 0.7f, 0.7f)
        assertEquals(1.5f, ShotFinder.suggestedZoom(box, twice, 1f, 1f, 1.5f)!!, 1e-3f)
        assertNull(ShotFinder.suggestedZoom(twice, box, 1f, 1f, 8f)) // already at the widest
        assertNull(ShotFinder.suggestedZoom(box, box, 1f, 1f, 8f))
    }

    @Test fun drawnFrameIsOrderedClampedAndNotTiny() {
        assertEquals(NormBox(0f, 0.2f, 0.5f, 0.8f), ShotFinder.customFrame(0.5f, 0.8f, -0.2f, 0.2f))
        assertNull(ShotFinder.customFrame(0.5f, 0.5f, 0.55f, 0.9f))
    }

    @Test fun drawnFrameBecomesTheTarget() {
        val mine = NormBox(0.05f, 0.05f, 0.25f, 0.25f)
        val state = ShotFinderEngine().update(face, 1_000L, custom = mine)
        assertEquals(mine, state.target)
        assertEquals(ShotStatus.GUIDING, state.status)
    }

    @Test fun tiltBlocksReadyOnlyOnceFramed() {
        val level = ShotFinderEngine().update(face, 1_000L, custom = box, rollDegrees = 1f)
        assertEquals(ShotStatus.READY, level.status)
        val tilted = ShotFinderEngine().update(face, 1_000L, custom = box, rollDegrees = -8f)
        assertEquals(MoveKind.STRAIGHTEN, tilted.move)
        val elsewhere = NormBox(0.05f, 0.4f, 0.25f, 0.6f)
        val moving = ShotFinderEngine().update(face, 1_000L, custom = elsewhere, rollDegrees = -8f)
        assertTrue(moving.move != MoveKind.STRAIGHTEN)
    }

    @Test fun exposureIsOnlySuggestedWhenTooDarkOrTooBright() {
        assertNull(ExposureAdvisor.stops(118f))
        assertEquals(1f, ExposureAdvisor.stops(30f)!!, 1e-3f)
        assertTrue(ExposureAdvisor.stops(230f)!! < 0f)
    }

    @Test fun exposureIndexRespectsStepAndRange() {
        assertEquals(3, ExposureAdvisor.index(1f, 0, 1f / 3f, -12, 12))
        assertEquals(12, ExposureAdvisor.index(1f, 11, 1f / 3f, -12, 12))
        assertNull(ExposureAdvisor.index(1f, 12, 1f / 3f, -12, 12))
        assertNull(ExposureAdvisor.index(1f, 0, 0f, 0, 0))
    }

    @Test fun lightGridFollowsRotationAndMirroring() {
        // A 100 x 100 buffer whose left half is dark. Rotated 90 degrees, the dark half is on top.
        val crop = PixelRect(0f, 0f, 100f, 100f)
        fun grid(rotation: Int, mirror: Boolean) = LumaGrid.sample(
            FrameGeometry(100, 100, rotation, crop), crop, mirror,
        ) { x, _ -> if (x < 50) 20 else 200 }
        val left = NormBox(0f, 0f, 0.5f, 1f)
        val top = NormBox(0f, 0f, 1f, 0.5f)
        assertEquals(20f, grid(0, false).mean(left)!!, 1e-3f)
        assertEquals(200f, grid(0, true).mean(left)!!, 1e-3f)
        assertEquals(20f, grid(90, false).mean(top)!!, 1e-3f)
        assertNotNull(grid(270, false).mean(top))
        assertEquals(200f, grid(270, false).mean(top)!!, 1e-3f)
    }
}
