package com.framed.app.data.camera

import android.util.Rational

/**
 * Composition ratios offered by the camera.
 *
 * The ratio is applied through one CameraX `ViewPort` shared by Preview and ImageCapture, and the preview
 * container on screen uses the same ratio, so the saved JPEG is cropped to exactly what the preview shows.
 *
 * Labels follow phone-camera convention (long side first). In portrait the frame is taller than wide, so
 * "4:3" is 3 wide by 4 tall on screen. [wideStream] picks the sensor stream CameraX should prefer before the
 * viewport crop: 16:9 uses a 16:9 stream, 4:3 and 1:1 use a 4:3 stream (1:1 is cropped from it).
 */
enum class CameraAspect(
    val label: String,
    private val longSide: Int,
    private val shortSide: Int,
    val wideStream: Boolean,
) {
    RATIO_4_3("4:3", 4, 3, false),
    RATIO_16_9("16:9", 16, 9, true),
    RATIO_1_1("1:1", 1, 1, false);

    /** Width divided by height of the frame as it appears on screen. */
    fun widthOverHeight(portrait: Boolean): Float =
        if (portrait) shortSide.toFloat() / longSide else longSide.toFloat() / shortSide

    /** Same ratio as a CameraX [Rational] (width : height as displayed). */
    fun toRational(portrait: Boolean): Rational =
        if (portrait) Rational(shortSide, longSide) else Rational(longSide, shortSide)
}
