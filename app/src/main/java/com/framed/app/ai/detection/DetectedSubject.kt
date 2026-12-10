package com.framed.app.ai.detection

import kotlin.math.max
import kotlin.math.min

/**
 * A box in preview-frame coordinates: (0,0) is the top-left of the exact-ratio frame the user sees and
 * (1,1) its bottom-right. Values are NOT clamped, so a subject that extends past the frame has a negative
 * left/top or a right/bottom above 1. Composition hints rely on that to detect "cut off" subjects.
 */
data class NormBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f

    /** Visible area as a fraction of the frame (the part inside 0..1). */
    val visibleArea: Float
        get() {
            val c = clamped()
            return max(0f, c.width) * max(0f, c.height)
        }

    fun clamped(): NormBox = NormBox(
        left.coerceIn(0f, 1f), top.coerceIn(0f, 1f), right.coerceIn(0f, 1f), bottom.coerceIn(0f, 1f),
    )

    fun contains(x: Float, y: Float, pad: Float = 0f): Boolean =
        x >= left - pad && x <= right + pad && y >= top - pad && y <= bottom + pad

    /** Moves this box towards [other]; [t] = 0 keeps this box, 1 jumps to [other]. */
    fun lerpTo(other: NormBox, t: Float): NormBox = NormBox(
        left + (other.left - left) * t,
        top + (other.top - top) * t,
        right + (other.right - right) * t,
        bottom + (other.bottom - bottom) * t,
    )

    /** Intersection over union with [other], 0 when they do not overlap. */
    fun iou(other: NormBox): Float {
        val iw = min(right, other.right) - max(left, other.left)
        val ih = min(bottom, other.bottom) - max(top, other.top)
        if (iw <= 0f || ih <= 0f) return 0f
        val inter = iw * ih
        val union = width * height + other.width * other.height - inter
        return if (union <= 0f) 0f else inter / union
    }
}

enum class SubjectKind { FACE, OBJECT }

/**
 * One detection from ML Kit, already mapped into preview-frame coordinates.
 * [id] is ML Kit's tracking id when it provided one. Ids are only meaningful within one [kind].
 */
data class DetectedSubject(
    val kind: SubjectKind,
    val id: Int?,
    val box: NormBox,
    val label: String? = null,
)
