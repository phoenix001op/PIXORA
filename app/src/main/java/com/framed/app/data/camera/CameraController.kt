package com.framed.app.data.camera

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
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

/**
 * Owns the CameraX use cases for the camera screen. Binding is lifecycle-aware;
 * callers must invoke [unbind] when the screen leaves composition.
 */
class CameraController(context: Context) {
    private val appContext = context.applicationContext
    private val mainExecutor: Executor = ContextCompat.getMainExecutor(appContext)

    private var provider: ProcessCameraProvider? = null
    private var imageCapture: ImageCapture? = null
    private var bindGeneration: Int = 0

    fun bind(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lensFacing: Int,
        onReady: (hasFlash: Boolean) -> Unit,
        onError: (String) -> Unit,
    ) {
        val generation = ++bindGeneration
        val providerFuture = ProcessCameraProvider.getInstance(appContext)

        providerFuture.addListener({
            if (generation != bindGeneration) return@addListener

            try {
                val cameraProvider = providerFuture.get()
                val selector = CameraSelector.Builder()
                    .requireLensFacing(lensFacing)
                    .build()

                if (!cameraProvider.hasCamera(selector)) {
                    onError(if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                        "Front camera is not available on this device."
                    } else {
                        "Rear camera is not available on this device."
                    })
                    return@addListener
                }

                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()

                cameraProvider.unbindAll()
                val camera: Camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    capture,
                )

                provider = cameraProvider
                imageCapture = capture
                onReady(camera.cameraInfo.hasFlashUnit())
            } catch (exception: Exception) {
                onError(exception.localizedMessage ?: "Unable to start the camera.")
            }
        }, mainExecutor)
    }

    fun unbind() {
        bindGeneration++
        provider?.unbindAll()
        provider = null
        imageCapture = null
    }

    fun takePhoto(
        onSaved: (Uri) -> Unit,
        onFailure: (String) -> Unit,
    ) {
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
        val outputOptions = ImageCapture.OutputFileOptions.Builder(
            resolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values,
        ).build()

        capture.takePicture(
            outputOptions,
            mainExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    val savedUri = output.savedUri
                    if (savedUri == null) {
                        onFailure("The camera finished but did not return a photo location.")
                        return
                    }
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val completed = ContentValues().apply {
                                put(MediaStore.Images.Media.IS_PENDING, 0)
                            }
                            resolver.update(savedUri, completed, null, null)
                        }
                        onSaved(savedUri)
                    } catch (exception: Exception) {
                        resolver.delete(savedUri, null, null)
                        onFailure(exception.localizedMessage ?: "Could not finish saving the photo.")
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    onFailure(exception.localizedMessage ?: "Photo capture failed. Please try again.")
                }
            },
        )
    }
}
