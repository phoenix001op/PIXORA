package com.framed.app.image.processing

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Applies a [FilmLook] to ARGB pixels. Pure Kotlin (no Android types) so it is unit-tested on the JVM.
 *
 * Per pixel, in this order: exposure, white balance and contrast curve and fade (one lookup table per colour
 * channel), saturation, split toning, vignette, grain. The result is then blended with the original by
 * `intensity`, so 0 is the untouched photo and 1 the full look.
 *
 * Big images are processed in horizontal bands: pass the rows of one band as [pixels] with [firstRow] as the
 * band's first row in the whole image and [totalHeight] as the full height, so the vignette and grain are
 * identical to processing the image in one piece.
 */
object FilmProcessor {
    /** Processes [rows] rows of [width] pixels in place. Alpha is kept. */
    fun apply(
        pixels: IntArray,
        width: Int,
        rows: Int,
        firstRow: Int,
        totalHeight: Int,
        look: FilmLook,
        intensity: Float,
        seed: Int = 1,
    ) {
        val strength = intensity.coerceIn(0f, 1f)
        if (look.isIdentity || strength <= 0f || width <= 0 || rows <= 0) return
        require(pixels.size >= width * rows) { "pixels is smaller than width * rows" }

        val exposureGain = 2f.pow(look.exposure)
        val lutR = lut(exposureGain * (1f + 0.12f * look.warmth) * (1f + 0.03f * look.tint), look)
        val lutG = lut(exposureGain * (1f - 0.10f * look.tint), look)
        val lutB = lut(exposureGain * (1f - 0.15f * look.warmth) * (1f + 0.03f * look.tint), look)

        val sat = 1f + look.saturation
        val hasTone = look.toneStrength > 0f && (look.shadowTone != null || look.highlightTone != null)
        val toneK = if (hasTone) look.toneStrength * 0.5f else 0f
        val shadow = look.shadowTone ?: NEUTRAL
        val light = look.highlightTone ?: NEUTRAL
        val shR = ((shadow shr 16) and 0xFF) - 128f
        val shG = ((shadow shr 8) and 0xFF) - 128f
        val shB = (shadow and 0xFF) - 128f
        val hiR = ((light shr 16) and 0xFF) - 128f
        val hiG = ((light shr 8) and 0xFF) - 128f
        val hiB = (light and 0xFF) - 128f

        val cx = (width - 1) / 2f
        val cy = (totalHeight - 1) / 2f
        val maxDistance = max(1f, sqrt(cx * cx + cy * cy))
        val dx2 = FloatArray(width) { val d = it - cx; d * d }
        // Keeps the grain the same visual size on a small preview and on a large photo.
        val cell = max(1, max(width, totalHeight) / GRAIN_CELL_DIVISOR)

        for (row in 0 until rows) {
            val y = firstRow + row
            val dy = y - cy
            val dy2 = dy * dy
            for (x in 0 until width) {
                val index = row * width + x
                val p = pixels[index]
                val sr = (p shr 16) and 0xFF
                val sg = (p shr 8) and 0xFF
                val sb = p and 0xFF

                var r = lutR[sr]
                var g = lutG[sg]
                var b = lutB[sb]
                val luma = 0.299f * r + 0.587f * g + 0.114f * b

                if (sat != 1f) {
                    r = luma + (r - luma) * sat
                    g = luma + (g - luma) * sat
                    b = luma + (b - luma) * sat
                }
                if (toneK > 0f) {
                    val l = (luma / 255f).coerceIn(0f, 1f)
                    val sw = (1f - l) * (1f - l)
                    val hw = l * l
                    r += (shR * sw + hiR * hw) * toneK
                    g += (shG * sw + hiG * hw) * toneK
                    b += (shB * sw + hiB * hw) * toneK
                }
                if (look.vignette > 0f) {
                    val distance = sqrt(dx2[x] + dy2) / maxDistance
                    val t = ((distance - 0.3f) / 0.7f).coerceIn(0f, 1f)
                    val factor = 1f - look.vignette * 0.75f * t * t
                    r *= factor
                    g *= factor
                    b *= factor
                }
                if (look.grain > 0f) {
                    val l = ((0.299f * r + 0.587f * g + 0.114f * b) / 255f).coerceIn(0f, 1f)
                    val midtones = 1f - abs(l * 2f - 1f) * 0.6f
                    val n = noise(x / cell, y / cell, seed) * look.grain * 30f * midtones
                    r += n
                    g += n
                    b += n
                }

                val nr = (sr + (r.coerceIn(0f, 255f) - sr) * strength).roundToInt()
                val ng = (sg + (g.coerceIn(0f, 255f) - sg) * strength).roundToInt()
                val nb = (sb + (b.coerceIn(0f, 255f) - sb) * strength).roundToInt()
                pixels[index] = (p and ALPHA_MASK) or (nr shl 16) or (ng shl 8) or nb
            }
        }
    }

    /** Per-channel curve: gain (exposure and white balance), contrast S-curve, then fade. Output 0..255. */
    private fun lut(gain: Float, look: FilmLook): FloatArray = FloatArray(256) { v ->
        var x = (v / 255f * gain).coerceIn(0f, 1f)
        val c = look.contrast
        x = if (c >= 0f) x + c * (x * x * (3f - 2f * x) - x) else 0.5f + (x - 0.5f) * (1f + c)
        if (look.fade > 0f) {
            val lift = look.fade * 0.15f
            x = lift + x * (1f - lift - look.fade * 0.05f)
        }
        x.coerceIn(0f, 1f) * 255f
    }

    /** Repeatable noise in -1..1 for a grain cell; the same position and seed always give the same value. */
    private fun noise(x: Int, y: Int, seed: Int): Float {
        var h = x * 374761393 + y * 668265263 + seed * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFFFF) / 32767.5f - 1f
    }

    private const val NEUTRAL = 0x808080
    private const val ALPHA_MASK = 0xFF shl 24
    private const val GRAIN_CELL_DIVISOR = 1400
}
