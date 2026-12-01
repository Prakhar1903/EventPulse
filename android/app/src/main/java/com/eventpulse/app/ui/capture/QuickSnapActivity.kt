package com.eventpulse.app.ui.capture

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.eventpulse.app.capture.QuickSnapProcessWorker
import java.io.File

/**
 * Translucent, zero-UI camera bridge for the Home Screen Quick Snap Widget.
 * Launches the system camera immediately, queues background OCR/AI auto-save on capture,
 * and closes right back to the user's home screen without opening the full app shell.
 */
class QuickSnapActivity : ComponentActivity() {

    private var pendingImagePath: String? = null
    private var hasLaunchedCamera: Boolean = false

    private val takePictureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val path = pendingImagePath
        if (success && !path.isNullOrBlank()) {
            QuickSnapProcessWorker.enqueue(applicationContext, path)
            Toast.makeText(
                applicationContext,
                "Scanning notice in background...",
                Toast.LENGTH_SHORT
            ).show()
        } else if (!path.isNullOrBlank()) {
            runCatching { File(path).delete() }
        }
        finishSilently()
    }

    private val requestCameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchSystemCamera()
        } else {
            Toast.makeText(
                applicationContext,
                "Camera permission is required for Quick Snap",
                Toast.LENGTH_SHORT
            ).show()
            finishSilently()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            pendingImagePath = savedInstanceState.getString(KEY_PENDING_PATH)
            hasLaunchedCamera = savedInstanceState.getBoolean(KEY_LAUNCHED, false)
        }

        if (!hasLaunchedCamera) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                launchSystemCamera()
            } else {
                requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_PENDING_PATH, pendingImagePath)
        outState.putBoolean(KEY_LAUNCHED, hasLaunchedCamera)
    }

    private fun launchSystemCamera() {
        hasLaunchedCamera = true
        try {
            val snapsDir = File(filesDir, "widget_snaps").apply { mkdirs() }
            val photoFile = File(snapsDir, "snap_${System.currentTimeMillis()}.jpg")
            pendingImagePath = photoFile.absolutePath
            val contentUri = FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                photoFile
            )
            takePictureLauncher.launch(contentUri)
        } catch (_: Exception) {
            Toast.makeText(applicationContext, "Unable to open camera", Toast.LENGTH_SHORT).show()
            finishSilently()
        }
    }

    private fun finishSilently() {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        private const val KEY_PENDING_PATH = "pending_snap_path"
        private const val KEY_LAUNCHED = "has_launched_camera"
    }
}
