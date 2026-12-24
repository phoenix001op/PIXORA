package com.framed.app.ai.detection

/** Plain pixel rectangle (no Android types, so this file is unit-testable on the JVM). */
data class PixelRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/**
 * Maps detector boxes into the preview frame.
 *
 * Preview and analysis share one CameraX ViewPort, so the analysis image's `cropRect` is exactly the region
 * shown in the preview frame. ML Kit receives the whole buffer with `rotationDegrees` and reports boxes in
 * the rotated ("upright") image. The crop rect is in unrotated buffer coordinates, so it is rotated here
 * into the same upright space before boxes are normalised against it.
 *
 * @param imageWidth buffer width before rotation
 * @param imageHeight buffer height before rotation
 * @param rotationDegrees clockwise rotation needed to make the buffer upright (0, 90, 180 or 270)
 * @param crop viewport crop in buffer coordinates, or null / empty to use the whole buffer
 */
class FrameGeometry(
    private val imageWidth: Int,
    private val imageHeight: Int,
    rotationDegrees: Int,
    crop: PixelRect?,
) {
    private val quarterTurns: Int = (((rotationDegrees % 360) + 360) % 360) / 90

    /** Size of the upright image that ML Kit boxes refer to. */
    val uprightWidth: Int = if (quarterTurns % 2 == 0) imageWidth else imageHeight
    val uprightHeight: Int = if (quarterTurns % 2 == 0) imageHeight else imageWidth

    private val uprightCrop: PixelRect = run {
        val usable = crop?.takeIf { it.width > 0f && it.height > 0f }
            ?: PixelRect(0f, 0f, imageWidth.toFloat(), imageHeight.toFloat())
        rotateRect(usable)
    }

    private fun rotatePoint(x: Float, y: Float): Pair<Float, Float> = when (quarterTurns) {
        1 -> (imageHeight - y) to x
        2 -> (imageWidth - x) to (imageHeight - y)
        3 -> y to (imageWidth - x)
        else -> x to y
    }

    private fun rotateRect(r: PixelRect): PixelRect {
        val a = rotatePoint(r.left, r.top)
        val b = rotatePoint(r.right, r.bottom)
        return PixelRect(
            minOf(a.first, b.first), minOf(a.second, b.second),
            maxOf(a.first, b.first), maxOf(a.second, b.second),
        )
    }

    /** Converts one point in unrotated buffer coordinates into preview-frame coordinates. */
    fun pointToFrame(x: Float, y: Float, mirror: Boolean): Pair<Float, Float> {
        val (ux, uy) = rotatePoint(x, y)
        val fx = (ux - uprightCrop.left) / uprightCrop.width
        val fy = (uy - uprightCrop.top) / uprightCrop.height
        return (if (mirror) 1f - fx else fx) to fy
    }

    /**
     * Converts an upright-image box into preview-frame coordinates.
     * @param mirror true for the front camera, whose preview is mirrored while analysis frames are not
     * @return the box (possibly extending past 0..1), or null when it lies completely outside the frame
     */
    fun toFrame(box: PixelRect, mirror: Boolean): NormBox? {
        val c = uprightCrop
        var result = NormBox(
            (box.left - c.left) / c.width,
            (box.top - c.top) / c.height,
            (box.right - c.left) / c.width,
            (box.bottom - c.top) / c.height,
        )
        if (mirror) result = NormBox(1f - result.right, result.top, 1f - result.left, result.bottom)
        val outside = result.right <= 0f || result.left >= 1f || result.bottom <= 0f || result.top >= 1f
        return if (outside) null else result
    }
}
