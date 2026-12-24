package com.framed.app.ai.detection

import android.graphics.Rect
import android.os.SystemClock
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.ObjectDetector
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions

/**
 * Runs ML Kit face and object detection on CameraX analysis frames and reports the results in preview-frame
 * coordinates (see [FrameGeometry]). Runs on the analysis executor, never on the main thread.
 *
 * - Models are bundled with the app; nothing is downloaded and no frame leaves the device or is stored.
 * - Frames are skipped when the last run was less than [minIntervalMs] ago, which keeps the CPU load (and the
 *   preview) smooth. Stage 9's performance mode raises this value.
 * - Faces and objects can be switched on independently; with both off the frame is closed immediately.
 *
 * Limits of the models: the face detector finds faces only. The base object detector finds up to a few
 * prominent objects and gives tracking ids but does not name them, and it will miss many things (it is not a
 * general "person / pet / car" recogniser). The UI says so.
 */
class SubjectAnalyzer(
    private val onResult: (subjects: List<DetectedSubject>, nowMs: Long, light: LumaGrid?) -> Unit,
    private val onError: (message: String) -> Unit,
) : ImageAnalysis.Analyzer {

    @Volatile var detectFaces: Boolean = false
    @Volatile var detectObjects: Boolean = false

    /** True for the front camera: its preview is mirrored, analysis frames are not. */
    @Volatile var mirror: Boolean = false

    @Volatile var minIntervalMs: Long = 120L

    /** Brightness is sampled only while something needs it (the Shot Finder). */
    @Volatile var measureLight: Boolean = false

    private val detectorLock = Any()
    @Volatile private var closed = false
    private var faceDetector: FaceDetector? = null
    private var objectDetector: ObjectDetector? = null
    private var lastRunMs = 0L
    private var consecutiveFailures = 0

    @androidx.annotation.OptIn(ExperimentalGetImage::class)
    override fun analyze(image: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        val wantFaces = detectFaces
        val wantObjects = detectObjects
        val media = image.image
        if (closed || media == null || (!wantFaces && !wantObjects) || now - lastRunMs < minIntervalMs) {
            image.close()
            return
        }
        lastRunMs = now
        try {
            val rotation = image.imageInfo.rotationDegrees
            val input = InputImage.fromMediaImage(media, rotation)
            val crop = image.cropRect
            val geometry = FrameGeometry(
                imageWidth = image.width,
                imageHeight = image.height,
                rotationDegrees = rotation,
                crop = PixelRect(crop.left.toFloat(), crop.top.toFloat(), crop.right.toFloat(), crop.bottom.toFloat()),
            )
            val mirrored = mirror
            val light = if (measureLight) sampleLight(image, geometry, mirrored) else null
            val found = ArrayList<DetectedSubject>()
            if (wantFaces) {
                val detector = faces() ?: return
                for (face in Tasks.await(detector.process(input))) {
                    geometry.toFrame(face.boundingBox.toPixelRect(), mirrored)?.let {
                        found += DetectedSubject(SubjectKind.FACE, face.trackingId, it)
                    }
                }
            }
            if (wantObjects) {
                val detector = objects() ?: return
                for (obj in Tasks.await(detector.process(input))) {
                    geometry.toFrame(obj.boundingBox.toPixelRect(), mirrored)?.let {
                        found += DetectedSubject(SubjectKind.OBJECT, obj.trackingId, it)
                    }
                }
            }
            if (!closed) {
                consecutiveFailures = 0
                onResult(found, now, light)
            }
        } catch (e: Exception) {
            if (!closed && ++consecutiveFailures == FAILURES_BEFORE_REPORT) {
                onError(e.localizedMessage ?: "Detection stopped working on this device.")
            }
        } finally {
            image.close()
        }
    }

    /** Reads the Y (brightness) plane; absolute reads leave the buffer position untouched for ML Kit. */
    private fun sampleLight(image: ImageProxy, geometry: FrameGeometry, mirrored: Boolean): LumaGrid {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val rect = image.cropRect
        val crop = PixelRect(rect.left.toFloat(), rect.top.toFloat(), rect.right.toFloat(), rect.bottom.toFloat())
        return LumaGrid.sample(geometry, crop, mirrored) { x, y ->
            val index = y * plane.rowStride + x * plane.pixelStride
            buffer.get(index.coerceIn(0, buffer.limit() - 1)).toInt() and 0xFF
        }
    }

    /** Releases the ML Kit detectors. Call once when the camera screen is left. */
    fun close() {
        synchronized(detectorLock) {
            closed = true
            faceDetector?.close()
            objectDetector?.close()
            faceDetector = null
            objectDetector = null
        }
    }

    private fun faces(): FaceDetector? = synchronized(detectorLock) {
        if (closed) return null
        faceDetector ?: FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
                .setMinFaceSize(0.08f)
                .enableTracking()
                .build(),
        ).also { faceDetector = it }
    }

    private fun objects(): ObjectDetector? = synchronized(detectorLock) {
        if (closed) return null
        objectDetector ?: ObjectDetection.getClient(
            ObjectDetectorOptions.Builder()
                .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
                .enableMultipleObjects()
                .build(),
        ).also { objectDetector = it }
    }

    private fun Rect.toPixelRect() = PixelRect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())

    private companion object {
        const val FAILURES_BEFORE_REPORT = 3
    }
}
