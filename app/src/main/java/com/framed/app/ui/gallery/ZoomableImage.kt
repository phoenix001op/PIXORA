package com.framed.app.ui.gallery

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import com.framed.app.image.gallery.ZoomMath

/**
 * A fitted photo with pinch zoom, drag to pan and double-tap. One-finger drags are left alone while the
 * photo is not zoomed, so the surrounding pager can swipe.
 */
@Composable
internal fun ZoomableImage(
    bitmap: ImageBitmap,
    description: String,
    active: Boolean,
    onZoomedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }

    fun moveTo(newScale: Float, newOffset: Offset, width: Float, height: Float) {
        val maxX = ZoomMath.maxPan(width, height, bitmap.width.toFloat(), bitmap.height.toFloat(), newScale)
        val maxY = ZoomMath.maxPan(height, width, bitmap.height.toFloat(), bitmap.width.toFloat(), newScale)
        scale = newScale
        offset = Offset(newOffset.x.coerceIn(-maxX, maxX), newOffset.y.coerceIn(-maxY, maxY))
        onZoomedChange(newScale > 1f)
    }

    // A photo swiped away starts unzoomed when it is shown again.
    LaunchedEffect(active) {
        if (!active) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    Box(
        modifier
            .clipToBounds()
            .pointerInput(bitmap) {
                detectTapGestures(onDoubleTap = {
                    val next = if (scale > 1f) 1f else 2.5f
                    moveTo(next, Offset.Zero, size.width.toFloat(), size.height.toFloat())
                })
            }
            .pointerInput(bitmap) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        if (fingers >= 2 || scale > 1f) {
                            val next = ZoomMath.scale(scale, event.calculateZoom())
                            moveTo(next, offset + event.calculatePan(), size.width.toFloat(), size.height.toFloat())
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        Image(
            bitmap = bitmap,
            contentDescription = description,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
        )
    }
}
