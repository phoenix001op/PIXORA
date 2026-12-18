package com.framed.app.data.camera

import androidx.camera.core.CameraControl
import java.util.concurrent.CancellationException

/**
 * True when [error] only means "a newer request replaced this one". CameraX cancels the older future of
 * setExposureCompensationIndex / setZoomRatio / startFocusAndMetering when a newer value arrives (for example
 * while the exposure dial is being dragged). It reports that as a [CameraControl.OperationCanceledException]
 * wrapped in an ExecutionException, with the message "Cancelled by another setExposureCompensationIndex()".
 * That is expected and must not be shown to the user as a camera error.
 */
internal fun isSupersededRequest(error: Throwable): Boolean {
    var current: Throwable? = error
    var depth = 0
    while (current != null && depth < 8) {
        if (current is CancellationException || current is CameraControl.OperationCanceledException) return true
        current = current.cause
        depth++
    }
    return false
}
