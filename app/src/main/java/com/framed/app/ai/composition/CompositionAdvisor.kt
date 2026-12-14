package com.framed.app.ai.composition

import com.framed.app.ai.detection.DetectedSubject
import com.framed.app.ai.detection.SubjectKind
import kotlin.math.abs

enum class HintKind {
    CUT_OFF_LEFT, CUT_OFF_RIGHT, CUT_OFF_TOP, CUT_OFF_BOTTOM,
    TOO_CLOSE, TOO_FAR, HEADROOM_LOW, HEADROOM_HIGH,
    MOVE_LEFT, MOVE_RIGHT, GOOD,
}

data class CompositionHint(val kind: HintKind, val message: String) {
    val isGood: Boolean get() = kind == HintKind.GOOD
}

/**
 * Turns real detections into one short framing suggestion. Nothing here is random or canned: every hint is
 * computed from the position and size of a detected subject in the frame, and with no subject there is no hint.
 *
 * Camera directions are from the photographer's point of view ("Move slightly to the left" means pan or step the
 * camera left, which moves the subject towards the right of the frame).
 *
 * Limits: heuristics are tuned for a single main subject; the object detector is coarse and does not know what
 * the object is, so size rules use the box only.
 */
object CompositionAdvisor {
    private const val EDGE = 0.01f

    private const val FACE_TOO_CLOSE = 0.45f
    private const val FACE_TOO_FAR = 0.012f
    private const val OBJECT_TOO_CLOSE = 0.70f
    private const val OBJECT_TOO_FAR = 0.015f

    private const val HEADROOM_MIN = 0.06f
    private const val HEADROOM_MAX = 0.40f

    /** How far the subject centre may be from a third line or the centre before a move is suggested. */
    private const val ALIGN_TOLERANCE = 0.08f
    private val TARGETS = floatArrayOf(1f / 3f, 0.5f, 2f / 3f)

    /** The subject to advise on: the tracked one if any, else the largest face, else the largest object. */
    fun mainSubject(subjects: List<DetectedSubject>, tracked: DetectedSubject?): DetectedSubject? {
        if (tracked != null) return tracked
        return subjects.filter { it.kind == SubjectKind.FACE }.maxByOrNull { it.box.visibleArea }
            ?: subjects.maxByOrNull { it.box.visibleArea }
    }

    fun advise(subject: DetectedSubject): CompositionHint {
        val box = subject.box
        val isFace = subject.kind == SubjectKind.FACE

        val cutLeft = box.left <= EDGE
        val cutRight = box.right >= 1f - EDGE
        val cutTop = box.top <= EDGE
        val cutBottom = box.bottom >= 1f - EDGE && !isFace // a face near the bottom is a normal portrait

        // Filling the frame from top to bottom cannot be fixed by tilting.
        val fillsHeight = cutTop && box.bottom >= 1f - EDGE
        if ((cutLeft && cutRight) || fillsHeight) return hint(HintKind.TOO_CLOSE, "Try a wider composition.")
        if (cutLeft) return hint(HintKind.CUT_OFF_LEFT, "Subject is cut off on the left. Move slightly to the left.")
        if (cutRight) return hint(HintKind.CUT_OFF_RIGHT, "Subject is cut off on the right. Move slightly to the right.")
        if (cutTop) return hint(HintKind.CUT_OFF_TOP, "Subject is cut off at the top. Tilt up slightly.")
        if (cutBottom) return hint(HintKind.CUT_OFF_BOTTOM, "Subject is cut off at the bottom. Tilt down slightly.")

        val area = box.visibleArea
        val tooClose = if (isFace) FACE_TOO_CLOSE else OBJECT_TOO_CLOSE
        val tooFar = if (isFace) FACE_TOO_FAR else OBJECT_TOO_FAR
        if (area > tooClose) return hint(HintKind.TOO_CLOSE, "Try a wider composition.")
        if (area < tooFar) return hint(HintKind.TOO_FAR, "Subject is small. Move closer or zoom in.")

        if (isFace) {
            if (box.top < HEADROOM_MIN) return hint(HintKind.HEADROOM_LOW, "Leave more headroom. Tilt up slightly.")
            if (box.top > HEADROOM_MAX) return hint(HintKind.HEADROOM_HIGH, "Too much space above. Tilt down slightly.")
        }

        val cx = box.centerX
        val nearest = TARGETS.minByOrNull { abs(it - cx) } ?: 0.5f
        val delta = nearest - cx
        if (abs(delta) <= ALIGN_TOLERANCE) return hint(HintKind.GOOD, "Good composition.")
        // delta > 0: the subject should sit further right in the frame, so the camera moves left.
        return if (delta > 0f) hint(HintKind.MOVE_LEFT, "Move slightly to the left.")
        else hint(HintKind.MOVE_RIGHT, "Move slightly to the right.")
    }

    private fun hint(kind: HintKind, message: String) = CompositionHint(kind, message)
}
