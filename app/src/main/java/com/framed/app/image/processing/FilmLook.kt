package com.framed.app.image.processing

/**
 * A film look: a set of adjustments applied together. All values are plain numbers so the look can be
 * unit-tested and reused by the editor later. Ranges are in the comments; [FilmProcessor] clamps nothing
 * itself, so keep looks inside them.
 *
 * Tones are 0xRRGGBB colours pushed into the shadows or highlights ("split toning"); [toneStrength] says how
 * strongly (0 = off, 1 = full).
 */
data class FilmLook(
    val id: String,
    val name: String,
    val description: String,
    /** Brightness in stops, -1..1. */
    val exposure: Float = 0f,
    /** -1 flat .. 1 punchy. */
    val contrast: Float = 0f,
    /** -1 black and white .. 1 double colour. */
    val saturation: Float = 0f,
    /** -1 cool (blue) .. 1 warm (orange). */
    val warmth: Float = 0f,
    /** -1 green .. 1 magenta. */
    val tint: Float = 0f,
    /** 0..1: lifts the blacks to a milky grey, like faded film. */
    val fade: Float = 0f,
    val shadowTone: Int? = null,
    val highlightTone: Int? = null,
    val toneStrength: Float = 0f,
    /** 0..1: film grain. */
    val grain: Float = 0f,
    /** 0..1: darkened corners. */
    val vignette: Float = 0f,
) {
    /** True when applying this look would change nothing. */
    val isIdentity: Boolean
        get() = exposure == 0f && contrast == 0f && saturation == 0f && warmth == 0f && tint == 0f &&
            fade == 0f && grain == 0f && vignette == 0f &&
            (toneStrength == 0f || (shadowTone == null && highlightTone == null))
}
