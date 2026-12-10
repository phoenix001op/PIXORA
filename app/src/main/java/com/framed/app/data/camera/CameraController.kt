package com.framed.app.data.camera

import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.view.Surface
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.LifecycleOwner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.CancellationException

/** Longest manual shutter offered; longer exposures make the live preview unusably slow. */
private const val MAX_MANUAL_SHUTTER_NS = 250_000_000L

/** "1/60 s" for sub-second shutter speeds, "0.5 s" otherwise. */
fun formatShutterNanos(nanos: Long): String {
    if (nanos <= 0L) return "-"
    val seconds = nanos / 1_000_000_000.0
    return if (seconds >= 0.95) String.format(Locale.US, "%.1f s", seconds)
    else "1/${Math.round(1.0 / seconds)} s"
}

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

/** Lifecycle-bound CameraX controller. All image writes remain on-device. */
class CameraController(context: Context) {
    private val appContext = context.applicationContext
    private val mainExecutor = ContextCompat.getMainExecutor(appContext)
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var generation = 0

    fun bind(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lensFacing: Int,
        aspect: CameraAspect,
        portrait: Boolean,
        manualSettings: ManualCameraSettings,
        onReady: (CameraCapabilities) -> Unit,
        onError: (String) -> Unit,
        onLenses: (hasBack: Boolean, hasFront: Boolean) -> Unit = { _, _ -> },
    ) {
        val requestGeneration = ++generation
        if (!appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
            onError("This device does not have a camera.")
            return
        }
        val future = ProcessCameraProvider.getInstance(appContext)
        future.addListener({
            if (requestGeneration != generation) return@addListener
            try {
                val cameraProvider = future.get()
                val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
                onLenses(
                    cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA),
                    cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA),
                )
                if (!cameraProvider.hasCamera(selector)) {
                    onError(if (lensFacing == CameraSelector.LENS_FACING_FRONT)
                        "Front camera is unavailable." else "Rear camera is unavailable.")
                    return@addListener
                }

                // Both use cases request the same sensor stream ratio; the ViewPort below then crops
                // Preview and ImageCapture identically (see CameraAspect).
                val resolutionSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(
                        if (aspect.wideStream) AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
                        else AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                    )
                    .build()
                val previewBuilder = Preview.Builder().setResolutionSelector(resolutionSelector)
                val captureBuilder = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setResolutionSelector(resolutionSelector)

                val activeInfo = selector.filter(cameraProvider.availableCameraInfos).firstOrNull()
                    ?: throw IllegalStateException("No compatible camera was found.")
                val camera2Info = Camera2CameraInfo.from(activeInfo)
                val manualSupported = supportsManual(camera2Info)
                if (manualSettings.enabled && manualSupported) {
                    applyManualOptions(previewBuilder, captureBuilder, manualSettings, camera2Info)
                }
                // Automatic mode intentionally uses fresh builders with no manual Camera2 overrides.
                // CameraX can therefore restore its normal auto-exposure and autofocus behavior.

                val preview = previewBuilder.build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val capture = captureBuilder.build()

                // One shared ViewPort: the saved photo is cropped to exactly what the preview shows.
                val viewPort = ViewPort.Builder(
                    aspect.toRational(portrait),
                    previewView.display?.rotation ?: Surface.ROTATION_0,
                ).setScaleType(ViewPort.FILL_CENTER).build()
                val useCases = UseCaseGroup.Builder()
                    .setViewPort(viewPort)
                    .addUseCase(preview)
                    .addUseCase(capture)
                    .build()

                cameraProvider.unbindAll()
                val bound = cameraProvider.bindToLifecycle(lifecycleOwner, selector, useCases)
                provider = cameraProvider
                camera = bound
                imageCapture = capture

                val zoom = bound.cameraInfo.zoomState.value
                val exposureState = bound.cameraInfo.exposureState
                val iso = camera2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
                val exposure = camera2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
                val minFocus = manualFocusLimit(camera2Info)
                onReady(CameraCapabilities(
                    hasFlash = bound.cameraInfo.hasFlashUnit(),
                    minZoom = zoom?.minZoomRatio ?: 1f,
                    maxZoom = zoom?.maxZoomRatio ?: 1f,
                    exposureMin = exposureState.exposureCompensationRange.lower,
                    exposureMax = exposureState.exposureCompensationRange.upper,
                    exposureStep = exposureState.exposureCompensationStep.toFloat(),
                    supportsManualSensor = manualSupported,
                    minIso = iso?.lower ?: 0,
                    maxIso = iso?.upper ?: 0,
                    minExposureNanos = exposure?.lower ?: 0L,
                    maxExposureNanos = minOf(exposure?.upper ?: 0L, MAX_MANUAL_SHUTTER_NS),
                    minFocusDistance = minFocus,
                ))
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Unable to start the camera.")
            }
        }, mainExecutor)
    }

    private fun supportsManual(info: Camera2CameraInfo): Boolean {
        val capabilities = info.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
        val aeOffAvailable = info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES)
            ?.contains(CaptureRequest.CONTROL_AE_MODE_OFF) == true
        return capabilities?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) == true &&
            aeOffAvailable &&
            info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE) != null &&
            info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE) != null
    }

    /**
     * Closest manual focus distance in diopters, or 0 when manual focus must not be offered
     * (fixed-focus lens, or the camera cannot switch autofocus off).
     */
    private fun manualFocusLimit(info: Camera2CameraInfo): Float {
        val minFocus = info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
        val afOffAvailable = info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
            ?.contains(CaptureRequest.CONTROL_AF_MODE_OFF) == true
        return if (afOffAvailable) minFocus else 0f
    }

    private fun applyManualOptions(
        preview: Preview.Builder,
        capture: ImageCapture.Builder,
        settings: ManualCameraSettings,
        info: Camera2CameraInfo,
    ) {
        val isoRange = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE) ?: return
        val timeRange = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE) ?: return
        val minFocus = manualFocusLimit(info)

        val iso = settings.iso.coerceIn(isoRange.lower, isoRange.upper)
        val exposure = settings.exposureTimeNanos.coerceIn(timeRange.lower, timeRange.upper)
        val focus = settings.focusDistance.coerceIn(0f, minFocus)

        Camera2Interop.Extender(preview)
            .setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            .setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, iso)
            .setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, exposure)
        Camera2Interop.Extender(capture)
            .setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            .setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, iso)
            .setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, exposure)
        if (minFocus > 0f) {
            // Disable autofocus only when the device exposes a usable manual focus-distance range.
            Camera2Interop.Extender(preview)
                .setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                .setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, focus)
            Camera2Interop.Extender(capture)
                .setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                .setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, focus)
        }
    }

    fun unbind() {
        generation++
        provider?.unbindAll()
        provider = null
        camera = null
        imageCapture = null
    }

    fun setFlashMode(mode: Int) { imageCapture?.flashMode = mode }

    fun setZoom(ratio: Float, onFailure: (String) -> Unit = {}) {
        val active = camera ?: return
        val future = active.cameraControl.setZoomRatio(ratio)
        future.addListener({
            try { future.get() }
            catch (e: Exception) { onFailure(e.cause?.localizedMessage ?: "Zoom could not be applied.") }
        }, mainExecutor)
    }

    fun setExposure(index: Int, onFailure: (String) -> Unit = {}) {
        val active = camera ?: return
        val future = active.cameraControl.setExposureCompensationIndex(index)
        future.addListener({
            try {
                future.get()
            } catch (e: Exception) {
                // CameraX cancels an older exposure future when a newer slider value
                // arrives. That is an expected superseded request, not a camera error.
                if (e !is CancellationException && e.cause !is CancellationException) {
                    onFailure(e.cause?.localizedMessage ?: "Exposure could not be applied.")
                }
            }
        }, mainExecutor)
    }

    fun focus(
        previewView: PreviewView,
        x: Float,
        y: Float,
        onComplete: (focused: Boolean) -> Unit = {},
        onFailure: (String) -> Unit = {},
    ) {
        val active = camera ?: return
        try {
            val point = previewView.meteringPointFactory.createPoint(x, y)
            val action = FocusMeteringAction.Builder(point).setAutoCancelDuration(3, TimeUnit.SECONDS).build()
            if (!active.cameraInfo.isFocusMeteringSupported(action)) {
                onFailure("Tap to focus is not supported by this camera.")
                return
            }
            val future = active.cameraControl.startFocusAndMetering(action)
            future.addListener({
                try {
                    onComplete(future.get().isFocusSuccessful)
                } catch (e: Exception) {
                    onFailure(e.cause?.localizedMessage ?: "Tap to focus is unavailable.")
                }
            }, mainExecutor)
        } catch (e: Exception) {
            onFailure(e.localizedMessage ?: "Tap to focus is unavailable.")
        }
    }

    /** Reads ISO and shutter speed back from the saved JPEG so manual exposure can be checked on real output. */
    private fun describeExif(uri: Uri): String? = try {
        appContext.contentResolver.openInputStream(uri)?.use { stream ->
            val exif = ExifInterface(stream)
            val iso = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
            val seconds = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.toDoubleOrNull()
            val parts = buildList {
                if (iso != null) add("ISO $iso")
                if (seconds != null && seconds > 0) add(formatShutterNanos((seconds * 1_000_000_000.0).toLong()))
            }
            if (parts.isEmpty()) null else "file EXIF " + parts.joinToString(" · ")
        }
    } catch (e: Exception) {
        null
    }

    /**
     * Captures a photo. When [verifyManual] is true the saved file's EXIF ISO/shutter are read back and
     * passed to [onSaved] so manual exposure can be checked against the real output.
     */
    fun takePhoto(verifyManual: Boolean, onSaved: (Uri, String?) -> Unit, onFailure: (String) -> Unit) {
        val capture = imageCapture ?: return onFailure("Camera is not ready yet.")
        val name = "PIXORA_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PIXORA")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = appContext.contentResolver
        val output = ImageCapture.OutputFileOptions.Builder(
            resolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
        ).build()
        capture.takePicture(output, mainExecutor, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                val uri = result.savedUri ?: return onFailure("Photo saved without a returned gallery URI.")
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        resolver.update(uri, ContentValues().apply {
                            put(MediaStore.Images.Media.IS_PENDING, 0)
                        }, null, null)
                    }
                    if (verifyManual) {
                        ioExecutor.execute {
                            val note = describeExif(uri)
                            mainExecutor.execute { onSaved(uri, note) }
                        }
                    } else {
                        onSaved(uri, null)
                    }
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                    onFailure(e.localizedMessage ?: "Could not finalize the saved photo.")
                }
            }
            override fun onError(exception: ImageCaptureException) {
                onFailure(exception.localizedMessage ?: "Photo capture failed.")
            }
        })
    }
}
