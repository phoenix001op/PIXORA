package com.framed.app.ai.detection

import com.framed.app.ai.composition.CompositionAdvisor
import com.framed.app.ai.composition.CompositionHint
import com.framed.app.ai.composition.HintStabilizer
import com.framed.app.ai.shotfinder.ExposureAdvisor
import com.framed.app.ai.shotfinder.ShotFinderEngine
import com.framed.app.ai.shotfinder.ShotState
import com.framed.app.ai.tracking.SubjectTracker
import com.framed.app.ai.tracking.TrackState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Everything the camera overlay needs from the latest analysed frame. */
data class DetectionSnapshot(
    val subjects: List<DetectedSubject> = emptyList(),
    /** The subject the user selected, smoothed. Null when nothing is selected or it was lost. */
    val tracked: DetectedSubject? = null,
    /** True while the tracked subject is missing from the latest frame (its box is the last known one). */
    val trackedStale: Boolean = false,
    /** True for a short time after a tracked subject was lost, so the UI can say so. */
    val lost: Boolean = false,
    val hint: CompositionHint? = null,
    /** Shot Finder guidance, or null while the Shot Finder is off. */
    val shot: ShotState? = null,
)

/**
 * Glue between the analysis thread and the UI: runs the tracker and the composition advisor on every
 * detection frame and publishes one [DetectionSnapshot]. State lives here, not in the big camera composable,
 * so a new detection frame only redraws the overlay.
 */
class DetectionHub {
    private val tracker = SubjectTracker()
    private val stabilizer = HintStabilizer()
    private val shotEngine = ShotFinderEngine()
    private val mutableState = MutableStateFlow(DetectionSnapshot())
    val state: StateFlow<DetectionSnapshot> = mutableState.asStateFlow()

    /** Composition hints are computed and shown only while this is true. */
    @Volatile var hintsEnabled: Boolean = false

    /** AI Shot Finder guidance is computed only while this is true. It reuses the detections of the same frame. */
    @Volatile var shotFinderEnabled: Boolean = false

    /** A target frame the user drew for the Shot Finder, or null for the automatic one. */
    @Volatile var customFrame: NormBox? = null

    /** How far the phone is from upright, in degrees, while the Shot Finder runs; null when unknown. */
    @Volatile var rollDegrees: Float? = null

    private var smoothLuma: Float? = null

    private var latest: List<DetectedSubject> = emptyList()
    private var lostUntilMs = 0L

    @Synchronized
    fun onFrame(subjects: List<DetectedSubject>, nowMs: Long, light: LumaGrid? = null) {
        latest = subjects
        var tracked: DetectedSubject? = null
        var stale = false
        when (val track = tracker.update(subjects, nowMs)) {
            is TrackState.Tracking -> {
                tracked = track.subject
                stale = track.stale
            }
            is TrackState.Lost -> lostUntilMs = nowMs + LOST_NOTICE_MS
            TrackState.Idle -> Unit
        }
        val hint = if (hintsEnabled) {
            // A stale (missing) subject is never advised on: the hint must match what is on screen.
            val raw = if (stale) null
            else CompositionAdvisor.mainSubject(subjects, tracked)?.let(CompositionAdvisor::advise)
            stabilizer.update(raw, nowMs)
        } else {
            stabilizer.reset()
            null
        }
        val shot = if (shotFinderEnabled) {
            // Same subject choice as the hints; a missing (stale) subject is never guided on.
            val subject = if (stale) null else CompositionAdvisor.mainSubject(subjects, tracked)
            val custom = customFrame
            val state = shotEngine.update(subject, nowMs, custom, rollDegrees)
            val luma = subject?.let { light?.mean(it.box) }
            smoothLuma = luma?.let { new -> smoothLuma?.let { it * 0.7f + new * 0.3f } ?: new }
            state.copy(
                // The drawn frame stays on screen even while no subject is found.
                target = custom ?: state.target,
                subjectBox = subject?.box,
                subjectKind = subject?.kind,
                lightStops = smoothLuma?.let(ExposureAdvisor::stops),
            )
        } else {
            shotEngine.reset()
            smoothLuma = null
            null
        }
        mutableState.value = DetectionSnapshot(subjects, tracked, stale, nowMs < lostUntilMs, hint, shot)
    }

    /** Selects the detection under a tap ([x], [y] in frame coordinates). Returns it, or null if none was hit. */
    @Synchronized
    fun selectAt(x: Float, y: Float, nowMs: Long): DetectedSubject? {
        val picked = tracker.selectAt(x, y, latest, nowMs) ?: return null
        mutableState.value = mutableState.value.copy(tracked = picked, trackedStale = false, lost = false)
        return picked
    }

    @Synchronized
    fun clearSelection() {
        tracker.clear()
        mutableState.value = mutableState.value.copy(tracked = null, trackedStale = false, lost = false)
    }

    /** Drops all state. Called when every detection feature is switched off. */
    @Synchronized
    fun reset() {
        tracker.clear()
        stabilizer.reset()
        shotEngine.reset()
        smoothLuma = null
        latest = emptyList()
        lostUntilMs = 0L
        mutableState.value = DetectionSnapshot()
    }

    private companion object {
        const val LOST_NOTICE_MS = 2000L
    }
}
