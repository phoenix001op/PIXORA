package com.framed.app.image.processing

/** The looks PIXORA offers. Names and values are original; none copies a commercial film stock. */
object FilmLooks {
    val ORIGINAL = FilmLook("original", "Original", "No change.")

    val all: List<FilmLook> = listOf(
        ORIGINAL,
        FilmLook(
            "golden", "Golden Hour", "Warm light, soft highlights.",
            exposure = 0.1f, contrast = 0.12f, saturation = 0.12f, warmth = 0.45f, tint = 0.05f, fade = 0.08f,
            shadowTone = 0x6B4A2F, highlightTone = 0xFFD9A0, toneStrength = 0.3f, grain = 0.1f, vignette = 0.2f,
        ),
        FilmLook(
            "matte", "Soft Matte", "Low contrast, lifted blacks.",
            contrast = -0.2f, saturation = -0.1f, warmth = 0.1f, fade = 0.45f,
            shadowTone = 0x4A5A6A, toneStrength = 0.2f, grain = 0.12f, vignette = 0.1f,
        ),
        FilmLook(
            "noir", "Noir", "Deep black and white with heavy grain.",
            exposure = -0.05f, contrast = 0.45f, saturation = -1f, fade = 0.05f, grain = 0.45f, vignette = 0.35f,
        ),
        FilmLook(
            "silver", "Silver", "Soft black and white with a cool shadow.",
            contrast = 0.2f, saturation = -1f, fade = 0.25f,
            shadowTone = 0x30343A, highlightTone = 0xF0EFE8, toneStrength = 0.5f, grain = 0.2f,
        ),
        FilmLook(
            "faded90", "Faded 90s", "Green-tinged, washed out, grainy.",
            contrast = -0.05f, saturation = -0.2f, warmth = 0.2f, tint = -0.15f, fade = 0.35f,
            shadowTone = 0x0F4A4A, highlightTone = 0xF3DCA0, toneStrength = 0.35f, grain = 0.3f, vignette = 0.25f,
        ),
        FilmLook(
            "teal", "Cine Teal", "Teal shadows, orange highlights.",
            contrast = 0.25f, saturation = 0.05f,
            shadowTone = 0x0E5560, highlightTone = 0xF2A65A, toneStrength = 0.6f, grain = 0.08f, vignette = 0.3f,
        ),
        FilmLook(
            "vivid", "Vivid Slide", "Rich colour and strong contrast.",
            exposure = 0.05f, contrast = 0.3f, saturation = 0.45f, warmth = 0.05f, vignette = 0.15f,
        ),
        FilmLook(
            "dawn", "Cool Dawn", "Cool, airy morning light.",
            exposure = 0.05f, contrast = 0.1f, saturation = -0.05f, warmth = -0.4f, tint = 0.08f, fade = 0.1f,
            highlightTone = 0xBCD8FF, toneStrength = 0.25f,
        ),
        FilmLook(
            "sepia", "Sepia", "Old brown print.",
            contrast = 0.1f, saturation = -1f, fade = 0.2f,
            shadowTone = 0x3B2A1C, highlightTone = 0xE8D2A8, toneStrength = 1f, grain = 0.2f, vignette = 0.3f,
        ),
        FilmLook(
            "pastel", "Pastel Haze", "Bright, dreamy, slightly pink.",
            exposure = 0.2f, contrast = -0.25f, saturation = -0.15f, warmth = 0.1f, tint = 0.15f, fade = 0.3f,
            highlightTone = 0xFFD6E8, toneStrength = 0.3f,
        ),
        FilmLook(
            "grit", "Street Grit", "Dark, desaturated and grainy.",
            exposure = -0.05f, contrast = 0.4f, saturation = -0.35f,
            shadowTone = 0x1A2430, toneStrength = 0.25f, grain = 0.5f, vignette = 0.25f,
        ),
    )
}
