package com.naomi.assistant

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class CameraActivity : ComponentActivity() {

    companion object {
        const val EXTRA_SELFIE = "com.naomi.assistant.CAMERA_SELFIE"
        const val EXTRA_AUTO_CAPTURE = "com.naomi.assistant.CAMERA_AUTO"
        const val RESULT_URI = "com.naomi.assistant.CAMERA_RESULT_URI"
    }

    private lateinit var previewView: PreviewView
    private lateinit var statusView: TextView
    private lateinit var captureButton: Button
    private lateinit var cameraExecutor: ExecutorService
    private var imageCapture: ImageCapture? = null
    private var captureStarted = false
    private var autoCapture = false
    private var selfie = false

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startCamera()
            else {
                statusView.text = "Camera permission denied"
                captureButton.text = "Close"
                captureButton.setOnClickListener { finish() }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        selfie = intent.getBooleanExtra(EXTRA_SELFIE, false)
        autoCapture = intent.getBooleanExtra(EXTRA_AUTO_CAPTURE, false)
        cameraExecutor = Executors.newSingleThreadExecutor()

        previewView = PreviewView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }

        statusView = TextView(this).apply {
            text = "Starting camera…"
            textSize = 16f
            setTextColor(android.graphics.Color.WHITE)
            setPadding(24, 18, 24, 18)
            setBackgroundColor(0x99000000.toInt())
        }

        captureButton = Button(this).apply {
            text = if (autoCapture) "Preparing photo…" else "Take photo"
            isEnabled = !autoCapture
            setOnClickListener { takePhoto() }
        }

        val cancelButton = Button(this).apply {
            text = "Cancel"
            setOnClickListener { finish() }
        }

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(16, 16, 16, 24)
            setBackgroundColor(0x88000000.toInt())
            addView(statusView)
            addView(captureButton)
            addView(cancelButton)
        }

        val root = FrameLayout(this)
        root.addView(previewView)
        root.addView(
            controls,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )
        setContentView(root)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startCamera()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun startCamera() {
        statusView.text = "Preparing camera…"
        val future = ProcessCameraProvider.getInstance(this)

        future.addListener({
            try {
                val provider = future.get()
                val selector = if (selfie) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }

                if (!provider.hasCamera(selector)) {
                    statusView.text = "Requested camera is unavailable"
                    return@addListener
                }

                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }

                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()

                provider.unbindAll()
                provider.bindToLifecycle(
                    this,
                    selector,
                    preview,
                    imageCapture
                )

                statusView.text = if (selfie) "Front camera ready" else "Rear camera ready"

                if (autoCapture) {
                    captureButton.text = "Capturing…"
                    HandlerCompat.postDelayed(1200) { takePhoto() }
                } else {
                    captureButton.isEnabled = true
                }
            } catch (e: Exception) {
                statusView.text = "Could not start camera: ${e.message}"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun takePhoto() {
        if (captureStarted) return
        val capture = imageCapture ?: run {
            statusView.text = "Camera is not ready"
            return
        }

        captureStarted = true
        captureButton.isEnabled = false
        statusView.text = "Saving photo…"

        val timestamp = SimpleDateFormat(
            "yyyyMMdd_HHmmss",
            Locale.US
        ).format(Date())

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "VECTOR_$timestamp.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/VECTOR")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val uri = contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values
        )

        if (uri == null) {
            captureStarted = false
            statusView.text = "Could not create Gallery photo"
            captureButton.isEnabled = true
            return
        }

        val output = ImageCapture.OutputFileOptions.Builder(
            contentResolver, uri, values
        ).build()

        capture.takePicture(
            output,
            cameraExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(
                    result: ImageCapture.OutputFileResults
                ) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val completed = ContentValues().apply {
                            put(MediaStore.Images.Media.IS_PENDING, 0)
                        }
                        contentResolver.update(uri, completed, null, null)
                    }

                    runOnUiThread {
                        statusView.text = "Photo saved to Pictures/VECTOR"
                        val resultIntent = intent
                        resultIntent.putExtra(RESULT_URI, uri.toString())
                        setResult(RESULT_OK, resultIntent)
                        finish()
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    contentResolver.delete(uri, null, null)
                    runOnUiThread {
                        captureStarted = false
                        statusView.text = "Photo failed: ${exception.message}"
                        captureButton.text = "Try again"
                        captureButton.isEnabled = true
                    }
                }
            }
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::cameraExecutor.isInitialized) cameraExecutor.shutdown()
    }
}

/** Main-thread delay without creating a separate Handler at each call site. */
private object HandlerCompat {
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    fun postDelayed(delay: Long, action: () -> Unit) {
        handler.postDelayed(action, delay)
    }
}
