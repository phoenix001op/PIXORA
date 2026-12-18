package com.framed.app.image.frames

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A border around the photo. Sizes are shares of the photo's shorter side, so a frame looks the same on a
 * small preview and on a large photo. [bottomExtra] adds a deeper strip under the photo (instant-film style).
 */
data class FrameStyle(
    val id: String,
    val name: String,
    val description: String,
    val border: Float,
    val bottomExtra: Float = 0f,
    /** 0xRRGGBB */
    val colour: Int,
) {
    val isNone: Boolean get() = border <= 0f && bottomExtra <= 0f
}

object FrameStyles {
    val NONE = FrameStyle("none", "None", "No frame.", 0f, 0f, 0xFFFFFF)

    val all: List<FrameStyle> = listOf(
        NONE,
        FrameStyle("thin_white", "Thin White", "A narrow white border.", 0.025f, 0f, 0xFFFFFF),
        FrameStyle("wide_white", "Gallery White", "A wide white mat.", 0.07f, 0f, 0xFFFFFF),
        FrameStyle("black", "Black", "A solid black border.", 0.04f, 0f, 0x000000),
        FrameStyle("instant", "Instant", "White border with a deeper bottom strip.", 0.05f, 0.14f, 0xF8F6F0),
    )
}

/** Size of the framed picture and where the photo sits inside it, in pixels. */
data class FrameLayout(val width: Int, val height: Int, val photoX: Int, val photoY: Int) {
    companion object {
        fun of(photoWidth: Int, photoHeight: Int, style: FrameStyle): FrameLayout {
            val side = min(photoWidth, photoHeight)
            val border = (side * style.border).roundToInt().coerceAtLeast(0)
            val extra = (side * style.bottomExtra).roundToInt().coerceAtLeast(0)
            return FrameLayout(photoWidth + 2 * border, photoHeight + 2 * border + extra, border, border)
        }
    }
}

enum class StampCorner(val label: String) {
    BOTTOM_RIGHT("Bottom right"), BOTTOM_LEFT("Bottom left"), TOP_RIGHT("Top right"), TOP_LEFT("Top left"),
}

enum class StampFormat(val label: String, val pattern: String) {
    LONG("18 Dec 2026", "d MMM yyyy"),
    COMPACT("'26 12 18", "''yy MM dd"),
}

enum class StampColour(val label: String, val rgb: Int) {
    AMBER("Amber", 0xFF9B2F), WHITE("White", 0xFFFFFF),
}

/** Options for the date printed on the photo. [dateMs] is the capture time. */
data class DateStamp(
    val dateMs: Long,
    val corner: StampCorner = StampCorner.BOTTOM_RIGHT,
    val format: StampFormat = StampFormat.LONG,
    val colour: StampColour = StampColour.AMBER,
)

object DateStamps {
    /** Text height as a share of the photo's shorter side. */
    const val TEXT_SIZE = 0.035f

    /** Gap from the photo edge as a share of the photo's shorter side. */
    const val MARGIN = 0.03f

    fun text(stamp: DateStamp, zone: ZoneId): String =
        DateTimeFormatter.ofPattern(stamp.format.pattern, Locale.US)
            .format(Instant.ofEpochMilli(stamp.dateMs).atZone(zone))

    /**
     * Left edge and text baseline for a stamp of [textWidth] pixels in a photo whose top-left corner is at
     * ([photoX], [photoY]). The text stays fully inside the photo.
     */
    fun origin(
        corner: StampCorner,
        photoX: Int, photoY: Int, photoWidth: Int, photoHeight: Int,
        textWidth: Float,
    ): Pair<Float, Float> {
        val side = min(photoWidth, photoHeight)
        val margin = side * MARGIN
        val size = side * TEXT_SIZE
        val left = photoX + margin
        val right = photoX + photoWidth - margin - textWidth
        val x = when (corner) {
            StampCorner.BOTTOM_LEFT, StampCorner.TOP_LEFT -> left
            StampCorner.BOTTOM_RIGHT, StampCorner.TOP_RIGHT -> right
        }
        val y = when (corner) {
            StampCorner.TOP_LEFT, StampCorner.TOP_RIGHT -> photoY + margin + size * 0.8f
            StampCorner.BOTTOM_LEFT, StampCorner.BOTTOM_RIGHT -> photoY + photoHeight - margin
        }
        return max(x, photoX.toFloat()) to y
    }
}
