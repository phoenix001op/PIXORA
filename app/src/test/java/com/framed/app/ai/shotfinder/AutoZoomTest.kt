package com.framed.app.ai.shotfinder

import com.framed.app.ai.detection.NormBox
import com.framed.app.ai.detection.SubjectKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AutoZoomTest {
    private val small = NormBox(0.45f, 0.45f, 0.55f, 0.55f)

    private fun AutoZoom.at(box: NormBox?, t: Long) = update(box, box?.let { SubjectKind.FACE }, 1f, 1f, 8f, t)

    @Test fun zoomsInOnASmallCentredFace() {
        assertEquals(3f, AutoZoom.zoomFor(small, SubjectKind.FACE, 1f, 1f, 8f)!!, 1e-3f)
    }

    @Test fun offCentreSubjectStaysInsideTheFrame() {
        val side = NormBox(0.1f, 0.45f, 0.2f, 0.55f)
        // The left edge is 0.4 from the middle and may reach 0.47, so the zoom stops at 1.175.
        assertEquals(1.175f, AutoZoom.zoomFor(side, SubjectKind.FACE, 1f, 1f, 8f)!!, 1e-3f)
    }

    @Test fun leavesAGoodSizeAlone() {
        assertNull(AutoZoom.zoomFor(NormBox(0.35f, 0.35f, 0.65f, 0.65f), SubjectKind.FACE, 1f, 1f, 8f))
    }

    @Test fun waitsForTheSubjectToHoldStillAndZoomsOnce() {
        val zoom = AutoZoom()
        assertNull(zoom.at(small, 0L))
        assertNull(zoom.at(small, 500L))
        assertNotNull(zoom.at(small, 800L))
        assertNull(zoom.at(small, 2_000L))
    }

    @Test fun readyAgainAfterTheSubjectHasGone() {
        val zoom = AutoZoom()
        zoom.at(small, 0L)
        assertNotNull(zoom.at(small, 800L))
        zoom.at(null, 3_000L)
        assertNull(zoom.at(small, 3_100L))
        assertNotNull(zoom.at(small, 3_900L))
    }
}
