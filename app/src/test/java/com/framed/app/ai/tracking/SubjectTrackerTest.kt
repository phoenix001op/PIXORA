package com.framed.app.ai.tracking

import com.framed.app.ai.detection.DetectedSubject
import com.framed.app.ai.detection.NormBox
import com.framed.app.ai.detection.SubjectKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubjectTrackerTest {
    private fun obj(id: Int?, l: Float, t: Float, r: Float, b: Float) =
        DetectedSubject(SubjectKind.OBJECT, id, NormBox(l, t, r, b))

    private fun face(id: Int?, l: Float, t: Float, r: Float, b: Float) =
        DetectedSubject(SubjectKind.FACE, id, NormBox(l, t, r, b))

    @Test
    fun tapSelectsSmallestBoxUnderPoint() {
        val tracker = SubjectTracker()
        val big = obj(1, 0.1f, 0.1f, 0.9f, 0.9f)
        val small = obj(2, 0.4f, 0.4f, 0.6f, 0.6f)
        val picked = tracker.selectAt(0.5f, 0.5f, listOf(big, small), 0L)
        assertEquals(2, picked?.id)
    }

    @Test
    fun tapOutsideEverythingSelectsNothing() {
        val tracker = SubjectTracker()
        assertNull(tracker.selectAt(0.95f, 0.95f, listOf(obj(1, 0.1f, 0.1f, 0.4f, 0.4f)), 0L))
        assertEquals(TrackState.Idle, tracker.update(emptyList(), 10L))
    }

    @Test
    fun followsSubjectById() {
        val tracker = SubjectTracker(smoothing = 1f)
        tracker.select(obj(7, 0.1f, 0.1f, 0.3f, 0.3f), 0L)
        val state = tracker.update(
            listOf(obj(9, 0.6f, 0.6f, 0.8f, 0.8f), obj(7, 0.15f, 0.12f, 0.35f, 0.32f)), 100L,
        )
        state as TrackState.Tracking
        assertFalse(state.stale)
        assertEquals(7, state.subject.id)
        assertEquals(0.15f, state.subject.box.left, 1e-4f)
    }

    @Test
    fun smoothingMovesPartWayTowardsNewPosition() {
        val tracker = SubjectTracker(smoothing = 0.5f)
        tracker.select(obj(1, 0.0f, 0.0f, 0.2f, 0.2f), 0L)
        val state = tracker.update(listOf(obj(1, 0.2f, 0.0f, 0.4f, 0.2f)), 50L) as TrackState.Tracking
        assertEquals(0.1f, state.subject.box.left, 1e-4f)
    }

    @Test
    fun fallsBackToOverlapWhenIdChanges() {
        val tracker = SubjectTracker(smoothing = 1f)
        tracker.select(obj(7, 0.2f, 0.2f, 0.4f, 0.4f), 0L)
        val state = tracker.update(listOf(obj(42, 0.22f, 0.21f, 0.42f, 0.41f)), 100L) as TrackState.Tracking
        assertFalse(state.stale)
        assertEquals(42, state.subject.id)
    }

    @Test
    fun doesNotJumpToFarAwaySubject() {
        val tracker = SubjectTracker()
        tracker.select(obj(7, 0.1f, 0.1f, 0.2f, 0.2f), 0L)
        val state = tracker.update(listOf(obj(8, 0.7f, 0.7f, 0.9f, 0.9f)), 100L) as TrackState.Tracking
        assertTrue(state.stale)
        assertEquals(7, state.subject.id)
    }

    @Test
    fun doesNotMatchDifferentKind() {
        val tracker = SubjectTracker()
        tracker.select(obj(1, 0.2f, 0.2f, 0.4f, 0.4f), 0L)
        val state = tracker.update(listOf(face(1, 0.2f, 0.2f, 0.4f, 0.4f)), 100L) as TrackState.Tracking
        assertTrue(state.stale)
    }

    @Test
    fun staleThenLostThenIdle() {
        val tracker = SubjectTracker(lostAfterMs = 1000L)
        tracker.select(obj(1, 0.2f, 0.2f, 0.4f, 0.4f), 0L)
        val stale = tracker.update(emptyList(), 500L) as TrackState.Tracking
        assertTrue(stale.stale)
        assertEquals(TrackState.Lost(SubjectKind.OBJECT), tracker.update(emptyList(), 1200L))
        assertEquals(TrackState.Idle, tracker.update(emptyList(), 1300L))
        assertNull(tracker.current)
    }

    @Test
    fun reappearingWithinGraceResumesTracking() {
        val tracker = SubjectTracker(lostAfterMs = 1000L, smoothing = 1f)
        tracker.select(obj(1, 0.2f, 0.2f, 0.4f, 0.4f), 0L)
        tracker.update(emptyList(), 600L)
        val state = tracker.update(listOf(obj(1, 0.25f, 0.2f, 0.45f, 0.4f)), 800L) as TrackState.Tracking
        assertFalse(state.stale)
        assertNotNull(tracker.current)
    }

    @Test
    fun clearStopsTracking() {
        val tracker = SubjectTracker()
        tracker.select(obj(1, 0.2f, 0.2f, 0.4f, 0.4f), 0L)
        tracker.clear()
        assertEquals(TrackState.Idle, tracker.update(listOf(obj(1, 0.2f, 0.2f, 0.4f, 0.4f)), 50L))
    }
}
