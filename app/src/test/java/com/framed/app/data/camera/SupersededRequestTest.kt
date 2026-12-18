package com.framed.app.data.camera

import androidx.camera.core.CameraControl
import java.io.IOException
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SupersededRequestTest {

    @Test
    fun cameraXCancelledByNewerExposureRequestIsSuperseded() {
        // This is exactly what future.get() throws when the exposure dial moves again (seen on a device as the
        // toast "Cancelled by another setExposureCompensationIndex()").
        val error = ExecutionException(
            CameraControl.OperationCanceledException("Cancelled by another setExposureCompensationIndex()"),
        )
        assertTrue(isSupersededRequest(error))
    }

    @Test
    fun plainCancellationIsSuperseded() {
        assertTrue(isSupersededRequest(CancellationException("cancelled")))
        assertTrue(isSupersededRequest(ExecutionException(CancellationException("cancelled"))))
    }

    @Test
    fun deeplyWrappedCancellationIsSuperseded() {
        val inner = CameraControl.OperationCanceledException("Cancelled by another setZoomRatio()")
        assertTrue(isSupersededRequest(RuntimeException(ExecutionException(inner))))
    }

    @Test
    fun realFailuresAreNotSuperseded() {
        assertFalse(isSupersededRequest(ExecutionException(IOException("camera closed"))))
        assertFalse(isSupersededRequest(IllegalStateException("not bound")))
    }

    @Test
    fun errorWithoutCauseIsNotSuperseded() {
        assertFalse(isSupersededRequest(Exception("boom")))
    }
}
