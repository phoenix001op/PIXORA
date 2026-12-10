package com.framed.app.ai.tracking

import com.framed.app.ai.detection.DetectedSubject
import com.framed.app.ai.detection.SubjectKind
import kotlin.math.hypot

sealed interface TrackState {
    /** Nothing selected. */
    data object Idle : TrackState

    /** Following a subject. [stale] means it was not seen in the latest frame, so the box is the last known one. */
    data class Tracking(val subject: DetectedSubject, val stale: Boolean) : TrackState

    /** Returned once, on the frame where a selected subject has been missing too long and was dropped. */
    data class Lost(val kind: SubjectKind) : TrackState
}

/**
 * Follows one user-selected subject across detection frames.
 *
 * Matching prefers ML Kit's tracking id and falls back to overlap / proximity with the last known box, so a
 * subject keeps being followed if ML Kit re-issues its id. The box is smoothed to avoid jitter. When the subject
 * disappears the last box is reported as [TrackState.Tracking] with `stale = true` (drawn dimmed), and after
 * [lostAfterMs] it is dropped and [TrackState.Lost] is reported once. A lost subject is never kept alive.
 */
class SubjectTracker(
    private val lostAfterMs: Long = 1500L,
    private val smoothing: Float = 0.5f,
) {
    private var selected: DetectedSubject? = null
    private var lastSeenMs = 0L

    val current: DetectedSubject? get() = selected

    fun select(subject: DetectedSubject, nowMs: Long) {
        selected = subject
        lastSeenMs = nowMs
    }

    /** Selects the smallest detection under the tap point ([x], [y] in frame coordinates). Null when none is hit. */
    fun selectAt(x: Float, y: Float, subjects: List<DetectedSubject>, nowMs: Long): DetectedSubject? {
        val hit = subjects.filter { it.box.contains(x, y, TAP_PADDING) }
            .minByOrNull { it.box.visibleArea } ?: return null
        select(hit, nowMs)
        return hit
    }

    fun clear() {
        selected = null
    }

    fun update(subjects: List<DetectedSubject>, nowMs: Long): TrackState {
        val last = selected ?: return TrackState.Idle
        val match = findMatch(last, subjects)
        if (match != null) {
            val smoothed = match.copy(box = last.box.lerpTo(match.box, smoothing))
            selected = smoothed
            lastSeenMs = nowMs
            return TrackState.Tracking(smoothed, stale = false)
        }
        if (nowMs - lastSeenMs > lostAfterMs) {
            selected = null
            return TrackState.Lost(last.kind)
        }
        return TrackState.Tracking(last, stale = true)
    }

    private fun findMatch(last: DetectedSubject, subjects: List<DetectedSubject>): DetectedSubject? {
        val sameKind = subjects.filter { it.kind == last.kind }
        if (last.id != null) sameKind.firstOrNull { it.id == last.id }?.let { return it }
        return sameKind
            .filter { it.box.iou(last.box) >= MIN_IOU || centerDistance(it, last) <= MAX_CENTER_DISTANCE }
            .minByOrNull { centerDistance(it, last) }
    }

    private fun centerDistance(a: DetectedSubject, b: DetectedSubject): Float =
        hypot(a.box.centerX - b.box.centerX, a.box.centerY - b.box.centerY)

    private companion object {
        const val TAP_PADDING = 0.02f
        const val MIN_IOU = 0.15f
        const val MAX_CENTER_DISTANCE = 0.2f
    }
}
