package com.framed.app.ai.shotfinder

import com.framed.app.ai.detection.DetectedSubject
import com.framed.app.ai.detection.NormBox
import com.framed.app.ai.detection.SubjectKind
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** What the Shot Finder is telling the user right now. */
enum class ShotStatus { NO_SUBJECT, TOO_SMALL, GUIDING, READY }

/** One movement of the phone. Directions are for the photographer, as in [com.framed.app.ai.composition.CompositionAdvisor]. */
enum class MoveKind(val message: String) {
    MOVE_LEFT("Move slightly to the left."),
    MOVE_RIGHT("Move slightly to the right."),
    TILT_UP("Tilt up slightly."),
    TILT_DOWN("Tilt down slightly."),
    MOVE_CLOSER("Subject is small. Move closer or zoom in."),
    WIDEN("Try a wider composition."),
    STRAIGHTEN("Straighten the phone."),
}

/**
 * Everything the overlay needs. [target] is where the subject's box should sit, in preview-frame coordinates
 * (the same system as detections). [score] is 0..1 and comes from the measured difference between the subject
 * and [target]; it is 0 when there is no target.
 */
data class ShotState(
    val status: ShotStatus,
    val message: String,
    val target: NormBox? = null,
    val score: Float = 0f,
    val move: MoveKind? = null,
    /** The subject's box on this frame, used to work out a zoom suggestion. */
    val subjectBox: NormBox? = null,
    val subjectKind: SubjectKind? = null,
    /** Suggested exposure change in stops (positive: brighter), or null when the light looks fine. */
    val lightStops: Float? = null,
) {
    val isReady: Boolean get() = status == ShotStatus.READY

    companion object {
        val NO_SUBJECT = ShotState(
            ShotStatus.NO_SUBJECT,
            "No subject found yet. Point the camera at a person or a clear object.",
        )
        val TOO_SMALL = ShotState(
            ShotStatus.TOO_SMALL,
            "The subject is too small to guide. Move closer or zoom in.",
        )
    }
}

/** Difference between where a subject is and where the shot finder wants it. All values are measured. */
data class ShotMeasure(
    /** Target centre minus current centre, in frame widths. Positive: the subject should sit further right. */
    val dx: Float,
    /** Same, in frame heights. Positive: the subject should sit lower. */
    val dy: Float,
    /** ln of (current width / target width): positive means the subject is too big, negative too small. */
    val sizeLn: Float,
    val score: Float,
)

/**
 * Pure shot-recommendation maths. It works only from the box of a real detection: the target keeps the
 * subject's own shape and moves it to a rule-of-thirds line (and, for faces, near the upper third so there is
 * headroom), and changes its size only when the subject is far too large or far too small.
 *
 * Limits: one subject at a time; the object detector does not name objects, so objects are treated by size and
 * position only; nothing here knows about scene content such as horizons or backgrounds.
 */
object ShotFinder {
    /** Visible area (share of the frame) below which a subject is too small to give guidance on. */
    const val MIN_AREA = 0.004f

    /** How close the centre must be to the target, as a share of the frame side, to count as aligned. */
    const val POSITION_TOLERANCE = 0.04f

    /** How far the size may differ from the target (ratio 1.25) to count as aligned. */
    val SIZE_TOLERANCE: Float = ln(1.25f)

    /** How far the subject centre must cross the middle before the target switches to the other third. */
    const val COLUMN_HYSTERESIS = 0.08f

    private const val FRAME_FIT = 0.9f
    private const val SAFE_MARGIN = 0.02f
    private const val FACE_CENTRE_Y = 0.38f
    private const val OBJECT_CENTRE_Y = 0.5f
    private const val POSITION_SPAN = 0.3f

    /** Comfortable area range of the subject box, as a share of the frame. */
    fun areaRange(kind: SubjectKind): ClosedFloatingPointRange<Float> =
        if (kind == SubjectKind.FACE) 0.03f..0.25f else 0.06f..0.45f

    /** True for the right-hand third. Keeps [previous] until the subject clearly crosses the middle. */
    fun rightColumn(centreX: Float, previous: Boolean?): Boolean = when (previous) {
        null -> centreX >= 0.5f
        true -> centreX >= 0.5f - COLUMN_HYSTERESIS
        false -> centreX > 0.5f + COLUMN_HYSTERESIS
    }

    /** The box the subject should end up in, or null when it is too small to guide on. */
    fun target(subject: DetectedSubject, right: Boolean): NormBox? {
        val box = subject.box
        val w = box.width
        val h = box.height
        if (w <= 0f || h <= 0f || box.visibleArea < MIN_AREA) return null
        val area = w * h
        val range = areaRange(subject.kind)
        var scale = when {
            area > range.endInclusive -> sqrt(range.endInclusive / area)
            area < range.start -> sqrt(range.start / area)
            else -> 1f
        }
        scale = min(scale, min(FRAME_FIT / w, FRAME_FIT / h))
        val tw = w * scale
        val th = h * scale
        val cx = if (right) 2f / 3f else 1f / 3f
        val cy = if (subject.kind == SubjectKind.FACE) FACE_CENTRE_Y else OBJECT_CENTRE_Y
        val left = (cx - tw / 2f).coerceIn(SAFE_MARGIN, 1f - SAFE_MARGIN - tw)
        val top = (cy - th / 2f).coerceIn(SAFE_MARGIN, 1f - SAFE_MARGIN - th)
        return NormBox(left, top, left + tw, top + th)
    }

    fun measure(current: NormBox, target: NormBox): ShotMeasure {
        val dx = target.centerX - current.centerX
        val dy = target.centerY - current.centerY
        val currentArea = max(current.width * current.height, 1e-6f)
        val targetArea = max(target.width * target.height, 1e-6f)
        val sizeLn = 0.5f * ln(currentArea / targetArea)
        val positionScore = 1f - min(1f, hypot(dx, dy) / POSITION_SPAN)
        val sizeScore = 1f - min(1f, abs(sizeLn) / LN2)
        return ShotMeasure(dx, dy, sizeLn, 0.7f * positionScore + 0.3f * sizeScore)
    }

    /** The one move that fixes the biggest error, or null when everything is within tolerance (ready). */
    fun nextMove(measure: ShotMeasure): MoveKind? {
        val errors = listOf(
            abs(measure.dx) / POSITION_TOLERANCE to (if (measure.dx > 0f) MoveKind.MOVE_LEFT else MoveKind.MOVE_RIGHT),
            abs(measure.dy) / POSITION_TOLERANCE to (if (measure.dy > 0f) MoveKind.TILT_UP else MoveKind.TILT_DOWN),
            abs(measure.sizeLn) / SIZE_TOLERANCE to (if (measure.sizeLn > 0f) MoveKind.WIDEN else MoveKind.MOVE_CLOSER),
        )
        val worst = errors.maxByOrNull { it.first } ?: return null
        return if (worst.first <= 1f) null else worst.second
    }

    /** Smallest side of a frame the user draws, as a share of the preview side. */
    const val MIN_CUSTOM_SIDE = 0.1f

    /** The frame a user dragged from one corner to the other, or null when it is too small to be meant. */
    fun customFrame(x1: Float, y1: Float, x2: Float, y2: Float): NormBox? {
        val box = NormBox(
            min(x1, x2).coerceIn(0f, 1f), min(y1, y2).coerceIn(0f, 1f),
            max(x1, x2).coerceIn(0f, 1f), max(y1, y2).coerceIn(0f, 1f),
        )
        return if (box.width < MIN_CUSTOM_SIDE || box.height < MIN_CUSTOM_SIDE) null else box
    }

    /** Roll (degrees either way) beyond which the phone counts as tilted. */
    const val ROLL_TOLERANCE = 3f

    /** A zoom change smaller than this ratio is not worth suggesting. */
    private const val MIN_ZOOM_CHANGE = 1.15f

    /**
     * The zoom ratio that would make [subject] about as large as [target], kept inside the camera's range and
     * rounded to one decimal, or null when the current zoom [zoom] is already close enough.
     */
    fun suggestedZoom(subject: NormBox, target: NormBox, zoom: Float, minZoom: Float, maxZoom: Float): Float? {
        val subjectArea = subject.width * subject.height
        val targetArea = target.width * target.height
        if (subjectArea <= 0f || targetArea <= 0f || zoom <= 0f || maxZoom <= minZoom) return null
        val wanted = (zoom * sqrt(targetArea / subjectArea)).coerceIn(minZoom, maxZoom)
        val rounded = (Math.round(wanted * 10f) / 10f).coerceIn(minZoom, maxZoom)
        return if (abs(ln(rounded / zoom)) < ln(MIN_ZOOM_CHANGE)) null else rounded
    }

    private val LN2 = ln(2f)
}

/**
 * Turns the main subject of each analysed frame into a steady [ShotState]. Nothing flickers: a different
 * instruction must hold for [confirmMs] before it replaces the one on screen, and the guidance is cleared only
 * after no subject has been seen for [clearMs]. The score is lightly smoothed. All values still come from real
 * measurements.
 */
class ShotFinderEngine(
    private val confirmMs: Long = 450L,
    private val clearMs: Long = 800L,
) {
    private var shown: ShotState = ShotState.NO_SUBJECT
    private var candidate: ShotState? = null
    private var candidateSinceMs = 0L
    private var lastSubjectMs = 0L
    private var right: Boolean? = null
    private var smoothScore: Float? = null
    private var smoothTarget: NormBox? = null

    /**
     * [subject] is the subject to guide on, or null when there is none (or it is not currently visible).
     * [custom] is a frame the user drew; it replaces the automatic target. [rollDegrees] is how far the phone
     * is from upright, or null when unknown.
     */
    fun update(
        subject: DetectedSubject?,
        nowMs: Long,
        custom: NormBox? = null,
        rollDegrees: Float? = null,
    ): ShotState {
        if (subject == null) {
            candidate = null
            if (shown.status != ShotStatus.NO_SUBJECT && nowMs - lastSubjectMs >= clearMs) reset()
            return shown
        }
        lastSubjectMs = nowMs
        val column = ShotFinder.rightColumn(subject.box.centerX, right)
        right = column
        val target = if (custom == null) ShotFinder.target(subject, column)?.let { wanted ->
            (smoothTarget?.lerpTo(wanted, TARGET_GAIN) ?: wanted).also { smoothTarget = it }
        } else custom.takeIf { subject.box.visibleArea >= ShotFinder.MIN_AREA }
        if (target == null) {
            candidate = null
            smoothScore = null
            shown = ShotState.TOO_SMALL
            return shown
        }
        val measure = ShotFinder.measure(subject.box, target)
        val score = smoothScore?.let { it * 0.6f + measure.score * 0.4f } ?: measure.score
        smoothScore = score
        // Framing first; the tilt is only asked about once the subject is where it should be.
        val tilted = rollDegrees != null && abs(rollDegrees) > ShotFinder.ROLL_TOLERANCE
        val move = ShotFinder.nextMove(measure) ?: MoveKind.STRAIGHTEN.takeIf { tilted }
        val raw = if (move == null) {
            ShotState(ShotStatus.READY, "Ready. Press the shutter when you like it.", target, score, null)
        } else {
            ShotState(ShotStatus.GUIDING, move.message, target, score, move)
        }

        val noGuidanceShown = shown.status == ShotStatus.NO_SUBJECT || shown.status == ShotStatus.TOO_SMALL
        if (noGuidanceShown || raw.sameInstruction(shown)) {
            shown = raw
            candidate = null
            return shown
        }
        if (candidate?.sameInstruction(raw) != true) {
            candidate = raw
            candidateSinceMs = nowMs
        }
        if (nowMs - candidateSinceMs >= confirmMs) {
            shown = raw
            candidate = null
        } else {
            // Keep the instruction on screen, but let the target frame and score follow the live frame.
            shown = shown.copy(target = raw.target, score = raw.score)
        }
        return shown
    }

    fun reset() {
        shown = ShotState.NO_SUBJECT
        candidate = null
        right = null
        smoothScore = null
        smoothTarget = null
        lastSubjectMs = 0L
    }

    private companion object {
        const val TARGET_GAIN = 0.25f
    }

    private fun ShotState.sameInstruction(other: ShotState) = status == other.status && move == other.move
}
