package com.example.hackerlauncher

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import androidx.compose.runtime.snapshots.SnapshotStateList

// ─────────────────────────────────────────────────────────────
//  TORCH STATE  (in-memory toggle tracker)
// ─────────────────────────────────────────────────────────────

private var isTorchOn = false
private var torchCameraId: String? = null

// ─────────────────────────────────────────────────────────────
//  FIND THE REAR CAMERA ID THAT HAS A FLASH
// ─────────────────────────────────────────────────────────────

private fun getFlashCameraId(context: Context): String? {
    if (torchCameraId != null) return torchCameraId

    val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    for (id in manager.cameraIdList) {
        val chars = manager.getCameraCharacteristics(id)
        val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        val facing   = chars.get(CameraCharacteristics.LENS_FACING)
        if (hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK) {
            torchCameraId = id
            return id
        }
    }
    // Fallback: any camera with flash
    for (id in manager.cameraIdList) {
        val chars = manager.getCameraCharacteristics(id)
        if (chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true) {
            torchCameraId = id
            return id
        }
    }
    return null
}

// ─────────────────────────────────────────────────────────────
//  MAIN TORCH COMMAND HANDLER
//
//  Usage:
//    torch        → toggle on/off
//    torch on     → force on
//    torch off    → force off
//    torch status → show current state
// ─────────────────────────────────────────────────────────────

fun runTorchCommand(
    arg: String,
    context: Context,
    logs: SnapshotStateList<String>
) {
    val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    val cameraId = getFlashCameraId(context)

    if (cameraId == null) {
        logs.add(">> [TORCH] Error: No flash hardware detected on this device.")
        return
    }

    val target: Boolean = when (arg.trim().lowercase()) {
        "on"     -> true
        "off"    -> false
        "status" -> {
            val state = if (isTorchOn) "ON  [■■■■■■■░░░]" else "OFF [░░░░░░░░░░]"
            logs.add(">> [TORCH] Current state: $state")
            return
        }
        else     -> !isTorchOn  // toggle
    }

    try {
        manager.setTorchMode(cameraId, target)
        isTorchOn = target

        if (target) {
            logs.add(">> [TORCH] ████████░░  ACTIVATED")
            logs.add("   flashlight is ON — type 'torch off' to disable")
        } else {
            logs.add(">> [TORCH] ░░░░░░░░░░  DEACTIVATED")
        }
    } catch (e: Exception) {
        logs.add(">> [TORCH] Error: ${e.message}")
        logs.add("   Make sure no other app is using the camera.")
    }
}

// ─────────────────────────────────────────────────────────────
//  TORCH CALLBACK  (optional — keeps isTorchOn in sync
//  if the system or another app changes torch state externally)
//
//  Register this in your Activity or a ViewModel:
//
//    val torchCallback = buildTorchCallback()
//    cameraManager.registerTorchCallback(torchCallback, null)
//
//  And unregister in onDestroy:
//
//    cameraManager.unregisterTorchCallback(torchCallback)
// ─────────────────────────────────────────────────────────────

fun buildTorchCallback(): CameraManager.TorchCallback {
    return object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchCameraId) {
                isTorchOn = enabled
            }
        }
        override fun onTorchModeUnavailable(cameraId: String) {
            if (cameraId == torchCameraId) {
                isTorchOn = false
            }
        }
    }
}