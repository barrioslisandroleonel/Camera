package com.example.permissions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat

data class CameraPermissionState(
    val hasCameraPermission: Boolean,
    val hasAudioPermission: Boolean,
    val requestCameraPermission: () -> Unit,
    val requestAudioPermission: () -> Unit
)

fun Context.hasPermission(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

@Composable
fun rememberCameraPermissionState(context: Context): CameraPermissionState {
    var hasCamera by remember { mutableStateOf(context.hasPermission(Manifest.permission.CAMERA)) }
    var hasAudio by remember { mutableStateOf(context.hasPermission(Manifest.permission.RECORD_AUDIO)) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCamera = granted
    }

    val audioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudio = granted
    }

    return remember(hasCamera, hasAudio) {
        CameraPermissionState(
            hasCameraPermission = hasCamera,
            hasAudioPermission = hasAudio,
            requestCameraPermission = { cameraLauncher.launch(Manifest.permission.CAMERA) },
            requestAudioPermission = { audioLauncher.launch(Manifest.permission.RECORD_AUDIO) }
        )
    }
}
