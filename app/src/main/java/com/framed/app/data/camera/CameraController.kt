package com.framed.app.data.camera

import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import android.view.Surface
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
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
    /** False when this camera cannot stream preview, photo and analysis together; detection is then unavailable. */
    val supportsAnalysis: Boolean = false,
)

/** What the camera's automatic mode was using on the latest preview frame. Used to seed manual mode. */
data class AutoSnapshot(val iso: Int?, val exposureNanos: Long?, val focusDiopters: Float?)

data class ManualCameraSettings(
    val enabled: Boolean = false,
    val iso: Int = 100,
    val exposureTimeNanos: Long = 10_000_000L,
    val focusDistance: Float = 0f,
)

/** Lifecycle-bound CameraX controller. All image writes remain on-device. */
@androidx.annotation.OptIn(androidx.camera.camera2.interop.ExperimentalCamera2Interop::class)
class CameraController(context: Context) {
    private val appContext = context.applicationContext
    private val mainExecutor = ContextCompat.getMainExecutor(appContext)
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val analysisExecutor = Executors.newSingleThreadExecutor()
    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var generation = 0

    /** Kept across rebinds (ratio / lens / rotation changes) and re-attached to the new analysis use case. */
    @Volatile
    private var analyzer: ImageAnalysis.Analyzer? = null

    @Volatile
    private var autoSnapshot: AutoSnapshot? = null

    private val snapshotCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: android.hardware.camera2.CaptureRequest,
            result: TotalCaptureResult,
        ) {
            autoSnapshot = AutoSnapshot(
                iso = result.get(CaptureResult.SENSOR_SENSITIVITY),
                exposureNanos = result.get(CaptureResult.SENSOR_EXPOSURE_TIME),
                focusDiopters = result.get(CaptureResult.LENS_FOCUS_DISTANCE),
            )
        }
    }

    /** Latest exposure/focus the camera chose on its own, so Manual can start from the same brightness. */
    fun autoSnapshot(): AutoSnapshot? = autoSnapshot

    fun bind(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lensFacing: Int,
        aspect: CameraAspect,
        portrait: Boolean,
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
                Camera2Interop.Extender(previewBuilder).setSessionCaptureCallback(snapshotCallback)
                val captureBuilder = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setResolutionSelector(resolutionSelector)

                val activeInfo = selector.filter(cameraProvider.availableCameraInfos).firstOrNull()
                    ?: throw IllegalStateException("No compatible camera was found.")
                val camera2Info = Camera2CameraInfo.from(activeInfo)
                val manualSupported = supportsManual(camera2Info)
                // Manual settings are NOT baked into the use cases. They are applied at runtime by
                // setManual() through Camera2CameraControl, so toggling manual never rebinds the camera.

                val preview = previewBuilder.build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val capture = captureBuilder.build()

                // One shared ViewPort: the saved photo AND the analysis frames are cropped to exactly what the
                // preview shows, which is what lets detection boxes be mapped onto the preview frame.
                val displayRotation = previewView.display?.rotation ?: Surface.ROTATION_0
                val viewPort = ViewPort.Builder(aspect.toRational(portrait), displayRotation)
                    .setScaleType(ViewPort.FILL_CENTER).build()

                // Small analysis frames (about 640x480) keep detection cheap. Same stream ratio as the preview.
                val analysisSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(
                        if (aspect.wideStream) AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
                        else AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                    )
                    .setResolutionStrategy(
                        ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                    )
                    .build()
                val analysisCandidate = ImageAnalysis.Builder()
                    .setResolutionSelector(analysisSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                    .setTargetRotation(displayRotation)
                    .build()

                fun group(analysis: ImageAnalysis?): UseCaseGroup {
                    val builder = UseCaseGroup.Builder()
                        .setViewPort(viewPort)
                        .addUseCase(preview)
                        .addUseCase(capture)
                    if (analysis != null) builder.addUseCase(analysis)
                    return builder.build()
                }

                cameraProvider.unbindAll()
                var analysisUsed: ImageAnalysis? = analysisCandidate
                val bound = try {
                    cameraProvider.bindToLifecycle(lifecycleOwner, selector, group(analysisCandidate))
                } catch (e: IllegalArgumentException) {
                    // Some devices cannot stream preview + photo + analysis together. Keep the camera working
                    // without detection rather than failing to start.
                    analysisUsed = null
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(lifecycleOwner, selector, group(null))
                }
                provider = cameraProvider
                camera = bound
                imageCapture = capture
                imageAnalysis = analysisUsed
                applyAnalyzer()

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
                    supportsAnalysis = analysisUsed != null,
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

    private fun isSuperseded(e: Exception): Boolean = isSupersededRequest(e)

    /**
     * Applies manual ISO / shutter / focus distance on the running camera through Camera2CameraControl (no
     * rebind, so the preview never restarts), or restores automatic exposure and focus when [settings] is
     * not enabled or the camera has no manual sensor support. Values are clamped to the reported ranges.
     */
    fun setManual(settings: ManualCameraSettings, caps: CameraCapabilities, onFailure: (String) -> Unit = {}) {
        val active = camera ?: return
        val control = Camera2CameraControl.from(active.cameraControl)

        if (!settings.enabled || !caps.supportsManualSensor) {
            val future = control.clearCaptureRequestOptions()
            future.addListener({
                try { future.get() } catch (e: Exception) {
                    if (!isSuperseded(e)) onFailure("Could not return to automatic mode.")
                }
            }, mainExecutor)
            return
        }

        val options = CaptureRequestOptions.Builder()
            .setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            .setCaptureRequestOption(
                CaptureRequest.SENSOR_SENSITIVITY, settings.iso.coerceIn(caps.minIso, caps.maxIso))
            .setCaptureRequestOption(
                CaptureRequest.SENSOR_EXPOSURE_TIME,
                settings.exposureTimeNanos.coerceIn(caps.minExposureNanos, caps.maxExposureNanos))
        if (caps.minFocusDistance > 0f) {
            // Autofocus is switched off only when the device exposes a usable manual focus range.
            options.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            options.setCaptureRequestOption(
                CaptureRequest.LENS_FOCUS_DISTANCE, settings.focusDistance.coerceIn(0f, caps.minFocusDistance))
        }
        val future = control.setCaptureRequestOptions(options.build())
        future.addListener({
            try { future.get() } catch (e: Exception) {
                if (!isSuperseded(e)) onFailure("This camera rejected the manual settings.")
            }
        }, mainExecutor)
    }

    fun unbind() {
        generation++
        autoSnapshot = null
        imageAnalysis?.clearAnalyzer()
        provider?.unbindAll()
        provider = null
        camera = null
        imageCapture = null
        imageAnalysis = null
    }

    /**
     * Frees the background executors. Call once when the camera screen is left for good (after [unbind]);
     * the controller must not be used afterwards.
     */
    fun release() {
        unbind()
        analysisExecutor.shutdown()
        ioExecutor.shutdown()
    }

    /**
     * Starts ([analyzer] non-null) or stops (null) frame analysis. With no analyzer CameraX delivers no frames to
     * the app, so there is no analysis work at all. The setting survives rebinds.
     */
    fun setAnalyzer(analyzer: ImageAnalysis.Analyzer?) {
        this.analyzer = analyzer
        applyAnalyzer()
    }

    private fun applyAnalyzer() {
        val analysis = imageAnalysis ?: return
        val current = analyzer
        if (current != null) analysis.setAnalyzer(analysisExecutor, current) else analysis.clearAnalyzer()
    }

    fun setFlashMode(mode: Int) { imageCapture?.flashMode = mode }

    fun setZoom(ratio: Float, onFailure: (String) -> Unit = {}) {
        val active = camera ?: return
        val future = active.cameraControl.setZoomRatio(ratio)
        future.addListener({
            try { future.get() }
            catch (e: Exception) {
                // A newer pinch / zoom value replaces the older request; that is not a camera error.
                if (!isSuperseded(e)) onFailure(e.cause?.localizedMessage ?: "Zoom could not be applied.")
            }
        }, mainExecutor)
    }

    fun setExposure(index: Int, onFailure: (String) -> Unit = {}) {
        val active = camera ?: return
        val future = active.cameraControl.setExposureCompensationIndex(index)
        future.addListener({
            try {
                future.get()
            } catch (e: Exception) {
                // CameraX cancels an older exposure future when a newer dial value arrives, reporting it as
                // CameraControl.OperationCanceledException ("Cancelled by another setExposureCompensationIndex()").
                // That is an expected superseded request, not a camera error.
                if (!isSuperseded(e)) {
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
        keepLocked: Boolean = false,
    ) {
        val active = camera ?: return
        try {
            val point = previewView.meteringPointFactory.createPoint(x, y)
            // A tracked subject keeps its focus / metering region until releaseFocusLock(); a plain tap
            // reverts to continuous autofocus after 3 seconds.
            val builder = FocusMeteringAction.Builder(point)
            if (keepLocked) builder.disableAutoCancel() else builder.setAutoCancelDuration(3, TimeUnit.SECONDS)
            val action = builder.build()
            if (!active.cameraInfo.isFocusMeteringSupported(action)) {
                onFailure("Tap to focus is not supported by this camera.")
                return
            }
            val future = active.cameraControl.startFocusAndMetering(action)
            future.addListener({
                try {
                    onComplete(future.get().isFocusSuccessful)
                } catch (e: Exception) {
                    // A newer tap or re-aim cancels the older request; that is not a camera error.
                    if (!isSuperseded(e)) onFailure(e.cause?.localizedMessage ?: "Tap to focus is unavailable.")
                }
            }, mainExecutor)
        } catch (e: Exception) {
            onFailure(e.localizedMessage ?: "Tap to focus is unavailable.")
        }
    }

    /** Cancels a focus / metering region set with `keepLocked = true`, returning to continuous autofocus. */
    fun releaseFocusLock() {
        camera?.cameraControl?.cancelFocusAndMetering()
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
