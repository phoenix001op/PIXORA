package com.framed.app.ui.gallery

import androidx.compose.ui.graphics.ImageBitmap

/** A photo that is loading, shown, or could not be read. */
internal data class PhotoLoaderState(val bitmap: ImageBitmap?, val failed: Boolean) {
    companion object {
        val LOADING = PhotoLoaderState(null, failed = false)
    }
}
