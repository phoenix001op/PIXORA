package com.framed.app.data.camera

import android.content.ContentValues
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Range
import android.util.Rational
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

data class CameraCapabilities(
    val hasFlash: Boolean,
    val minZoom: Float,
    val maxZoom: Float,
    val exposureMin: Int,
    val exposureMax: Int,
    val exposureStep: Float,
    val supportsManualSensor: Boolean,
    val minIso: Int = 0,
    val maxIso: Int = 0,
    val minExposureNanos: Long = 0L,
    val maxExposureNanos: Long = 0L,
    val minFocusDistance: Float = 0f,
)

data class ManualCameraSettings(
    val enabled: Boolean = false,
    val iso: Int = 100,
    val exposureTimeNanos: Long = 10_000_000L,
    val focusDistance: Float = 0f,
)

/** Owns CameraX use cases and applies only capabilities reported by the active camera. */
class CameraController(context: Context) {
    private val appContext = context.applicationContext
    private val mainExecutor: Executor = ContextCompat.getMainExecutor(appContext)
    private var provider: ProcessCameraProvider? = null
    private var imageCapture: ImageCapture? = null
    private var camera: Camera? = null
    private var bindGeneration = 0

    fun bind(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lensFacing: Int,
        aspectRatio: Rational,
        manualSettings: ManualCameraSettings,
        onReady: (CameraCapabilities) -> Unit,
        onError: (String) -> Unit,
    ) {
        val generation = ++bindGeneration
        val future = ProcessCameraProvider.getInstance(appContext)
        future.addListener({
            if (generation != bindGeneration) return@addListener
            try {
                val cameraProvider = future.get()
                val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
                if (!cameraProvider.hasCamera(selector)) {
                    onError(if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                        "Front camera is not available on this device."
                    } else "Rear camera is not available on this device.")
                    return@addListener
                }

                val previewBuilder = Preview.Builder()
                val captureBuilder = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                captureBuilder.setCropAspectRatio(aspectRatio)

                if (manualSettings.enabled) {
                    val options = buildManualOptions(selector, cameraProvider, manualSettings)
                    options.forEach { (key, value) ->
                        Camera2Interop.Extender(previewBuilder).setCaptureRequestOption(key, value)
                        Camera2Interop.Extender(captureBuilder).setCaptureRequestOption(key, value)
                    }
                }

                val preview = previewBuilder.build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val capture = captureBuilder.build()
                cameraProvider.unbindAll()
                val boundCamera = cameraProvider.bindToLifecycle(
                    lifecycleOwner, selector, preview, capture,
                )
                provider = cameraProvider
                camera = boundCamera
                imageCapture = capture

                val info = Camera2CameraInfo.from(boundCamera.cameraInfo)
                val isoRange = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
                val exposureRange = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
                val focusDistance = info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
                val capabilities = CameraCapabilities(
                    hasFlash = boundCamera.cameraInfo.hasFlashUnit(),
                    minZoom = boundCamera.cameraInfo.zoomState.value?.minZoomRatio ?: 1f,
                    maxZoom = boundCamera.cameraInfo.zoomState.value?.maxZoomRatio ?: 1f,
                    exposureMin = boundCamera.cameraInfo.exposureState.exposureCompensationRange.lower,
                    exposureMax = boundCamera.cameraInfo.exposureState.exposureCompensationRange.upper,
                    exposureStep = boundCamera.cameraInfo.exposureState.exposureCompensationStep.toFloat(),
                    supportsManualSensor = isoRange != null && exposureRange != null &&
                        focusDistance != null && focusDistance > 0f &&
                        info.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                            ?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) == true,
                    minIso = isoRange?.lower ?: 0,
                    maxIso = isoRange?.upper ?: 0,
                    minExposureNanos = exposureRange?.lower ?: 0L,
                    maxExposureNanos = exposureRange?.upper ?: 0L,
                    minFocusDistance = focusDistance ?: 0f,
                )
                onReady(capabilities)
            } catch (exception: Exception) {
                onError(exception.localizedMessage ?: "Unable to start the camera.")
            }
        }, mainExecutor)
    }

    private fun buildManualOptions(
        selector: CameraSelector,
        cameraProvider: ProcessCameraProvider,
        settings: ManualCameraSettings,
    ): List<Pair<CaptureRequest.Key<*>, Any>> {
        // Capability checks are repeated at bind time; unsupported manual requests are never sent.
        val active = cameraProvider.availableCameraInfos.firstOrNull { info ->
            try { selector.filter(listOf(info)).isNotEmpty() } catch (_: Exception) { false }
        } ?: return emptyList()
        val info = Camera2CameraInfo.from(active)
        val iso = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
            ?: return emptyList()
        val exposure = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
            ?: return emptyList()
        val minFocus = info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
            ?: return emptyList()
        val manual = info.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            ?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) == true
        if (!manual || minFocus <= 0f) return emptyList()
        val safeIso = settings.iso.coerceIn(iso.lower, iso.upper)
        val safeExposure = settings.exposureTimeNanos.coerceIn(exposure.lower, exposure.upper)
        val safeFocus = settings.focusDistance.coerceIn(0f, minFocus)
        return listOf(
            CaptureRequest.CONTROL_AE_MODE to CaptureRequest.CONTROL_AE_MODE_OFF,
            CaptureRequest.CONTROL_AF_MODE to CaptureRequest.CONTROL_AF_MODE_OFF,
            CaptureRequest.SENSOR_SENSITIVITY to safeIso,
            CaptureRequest.SENSOR_EXPOSURE_TIME to safeExposure,
            CaptureRequest.LENS_FOCUS_DISTANCE to safeFocus,
        )
    }

    fun unbind() {
        bindGeneration++
        provider?.unbindAll()
        provider = null
        imageCapture = null
        camera = null
    }

    fun setFlashMode(mode: Int) {
        imageCapture?.flashMode = mode
    }

    fun setZoom(ratio: Float, onFailure: (String) -> Unit = {}) {
        val active = camera ?: return
        active.cameraControl.setZoomRatio(ratio).addListener({
            // CameraX reports rejected/unsupported values through the returned future.
        }, mainExecutor)
    }

    fun setExposure(index: Int, onFailure: (String) -> Unit = {}) {
        val active = camera ?: return
        active.cameraControl.setExposureCompensationIndex(index).addListener({
            // The range is read from the active camera before this call.
        }, mainExecutor)
    }

    fun focus(previewView: PreviewView, x: Float, y: Float, onFailure: (String) -> Unit = {}) {
        val active = camera ?: return
        try {
            val point = previewView.meteringPointFactory.createPoint(x, y)
            val action = FocusMeteringAction.Builder(point)
                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                .build()
            active.cameraControl.startFocusAndMetering(action).addListener({
                // A focus request can be unsupported on some devices; the UI remains usable.
            }, mainExecutor)
        } catch (exception: Exception) {
            onFailure(exception.localizedMessage ?: "Tap to focus is unavailable.")
        }
    }

    fun takePhoto(onSaved: (Uri) -> Unit, onFailure: (String) -> Unit) {
        val capture = imageCapture
        if (capture == null) {
            onFailure("Camera is not ready yet.")
            return
        }
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "PIXORA_$timestamp.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PIXORA")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = appContext.contentResolver
        val output = ImageCapture.OutputFileOptions.Builder(
            resolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values,
        ).build()
        capture.takePicture(output, mainExecutor, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                val uri = result.savedUri
                if (uri == null) {
                    onFailure("The camera finished but did not return a photo location.")
                    return
                }
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val completed = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                        resolver.update(uri, completed, null, null)
                    }
                    onSaved(uri)
                } catch (exception: Exception) {
                    resolver.delete(uri, null, null)
                    onFailure(exception.localizedMessage ?: "Could not finish saving the photo.")
                }
            }
            override fun onError(exception: ImageCaptureException) {
                onFailure(exception.localizedMessage ?: "Photo capture failed. Please try again.")
            }
        })
    }
}
