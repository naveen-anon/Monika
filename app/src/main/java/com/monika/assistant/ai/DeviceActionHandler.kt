package com.monika.assistant.ai

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast

/**
 * Handles device actions whitelisted by [IntentParser].
 *
 * All actions are safe, reversible, and require user confirmation where
 * specified by the OpenCode task specification.
 */
class DeviceActionHandler(private val activity: Activity, private val context: Context) {

    private val packageManager: PackageManager = context.packageManager
    private val audioManager: AudioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val cameraManager: CameraManager? =
        context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager

    /**
     * Dispatches a parsed [IntentResult.Action] to the appropriate handler.
     * Returns a [DeviceActionResult] describing the outcome.
     */
    fun handle(actionResult: IntentParser.IntentResult.Action): DeviceActionResult {
        return when (actionResult.action) {
            "open_app" -> openApp(actionResult.args)
            "toggle_torch" -> toggleTorch()
            "set_volume" -> setVolume(actionResult.args)
            "set_brightness" -> setBrightness(actionResult.args)
            "open_settings_panel" -> openSettingsPanel()
            else -> DeviceActionResult(
                success = false,
                message = "Unknown action: ${actionResult.action}"
            )
        }
    }

    // ------------------------------------------------------------------
    // open_app — launch an app intent through PackageManager
    // ------------------------------------------------------------------
    private fun openApp(args: Map<String, String>): DeviceActionResult {
        val packageName = args["packageName"] ?: args["app"]
        if (packageName.isNullOrBlank()) {
            return DeviceActionResult(success = false, message = "No app name specified.")
        }

        // Try exact package name first
        var launchIntent: Intent? = packageManager.getLaunchIntentForPackage(packageName.trim())
        if (launchIntent == null) {
            // Fall back to searching by app name via intent query
            val queryIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_LAUNCHER)
            val candidates = packageManager.queryIntentActivities(queryIntent, 0)
            for (info in candidates) {
                val label = info.loadLabel(packageManager)?.toString() ?: ""
                if (label.equals(packageName.trim(), ignoreCase = true)) {
                    launchIntent = packageManager.getLaunchIntentForPackage(info.activityInfo.packageName)
                    break
                }
            }
        }

        if (launchIntent == null) {
            return DeviceActionResult(
                success = false,
                message = "Could not find app: $packageName"
            )
        }

        try {
            activity.startActivity(launchIntent)
            return DeviceActionResult(success = true, message = "Opening $packageName")
        } catch (e: Exception) {
            return DeviceActionResult(
                success = false,
                message = "Failed to open $packageName: ${e.message}"
            )
        }
    }

    // ------------------------------------------------------------------
    // toggle_torch — CameraManager.setTorchMode
    // No camera permission needed on API 23+ (minSdk 26)
    // ------------------------------------------------------------------
    private fun toggleTorch(): DeviceActionResult {
        val cameraIdList = cameraManager?.cameraIdList ?: return DeviceActionResult(
            success = false,
            message = "Camera manager not available."
        )

        if (cameraIdList.isEmpty()) {
            return DeviceActionResult(
                success = false,
                message = "No camera available on this device."
            )
        }

        // Use the first rear-facing camera if available
        var torchCameraId: String? = null
        for (id in cameraIdList) {
            try {
                val characteristics = cameraManager!!.getCameraCharacteristics(id)
                val facing = characteristics.get(CameraCharacteristics.LENS_FACING)
                if (facing == CameraCharacteristics.LENS_FACING_BACK) {
                    torchCameraId = id
                    break
                }
            } catch (e: Exception) {
                // Try next camera
            }
        }
        if (torchCameraId == null) {
            torchCameraId = cameraIdList.first()
        }

        try {
            val current = cameraManager!!.getTorchMode(torchCameraId!!)
            cameraManager!!.setTorchMode(torchCameraId, !current)
            return DeviceActionResult(
                success = true,
                message = if (!current) "Torch on" else "Torch off"
            )
        } catch (e: Exception) {
            return DeviceActionResult(
                success = false,
                message = "Could not toggle torch: ${e.message}"
            )
        }
    }

    // ------------------------------------------------------------------
    // set_volume — AudioManager
    // ------------------------------------------------------------------
    private fun setVolume(args: Map<String, String>): DeviceActionResult {
        val direction = args["direction"]?.lowercase()
        val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)

        val newVolume = when (direction) {
            "up" -> (current + 5).coerceAtMost(maxVolume)
            "down" -> (current - 5).coerceAtLeast(0)
            "mute" -> 0
            else -> {
                // Try to parse as absolute level
                args["level"]?.toIntOrNull()?.let { level ->
                    level.coerceIn(0, maxVolume)
                } ?: return DeviceActionResult(
                    success = false,
                    message = "Specify volume direction: up, down, mute, or level."
                )
            }
        }

        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVolume, 0)
        return DeviceActionResult(
            success = true,
            message = "Volume set to ${(newVolume * 100 / maxVolume)}%"
        )
    }

    // ------------------------------------------------------------------
    // set_brightness — requires WRITE_SETTINGS permission
    // ------------------------------------------------------------------
    private fun setBrightness(args: Map<String, String>): DeviceActionResult {
        val contextRef = context
        if (!Settings.System.canWrite(contextRef)) {
            return DeviceActionResult(
                success = false,
                message = "Brightness control needs WRITE_SETTINGS permission. " +
                    "Grant it in Settings → Apps → Monika → Modify system settings.",
                requiresConfirmation = false
            )
        }

        val levelStr = args["level"] ?: args["brightness"]
        val level = levelStr?.toIntOrNull()
        if (level == null) {
            return DeviceActionResult(
                success = false,
                message = "Specify brightness level (0-255)."
            )
        }

        val clampedLevel = level.coerceIn(0, 255)
        try {
            Settings.System.putInt(
                contextRef.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                clampedLevel
            )
            return DeviceActionResult(
                success = true,
                message = "Brightness set to $clampedLevel"
            )
        } catch (e: Exception) {
            return DeviceActionResult(
                success = false,
                message = "Could not set brightness: ${e.message}"
            )
        }
    }

    // ------------------------------------------------------------------
    // open_settings_panel — Settings.Panel (API 29+)
    // ------------------------------------------------------------------
    private fun openSettingsPanel(): DeviceActionResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val intent = Intent(Settings.Panel.ACTION_BLUETOOTH)
                activity.startActivity(intent)
                return DeviceActionResult(success = true, message = "Opening settings panel.")
            } catch (e: Exception) {
                return DeviceActionResult(
                    success = false,
                    message = "Settings panel not available: ${e.message}"
                )
            }
        } else {
            // Fallback: open main settings page
            val intent = Intent(Settings.ACTION_SETTINGS)
            activity.startActivity(intent)
            return DeviceActionResult(success = true, message = "Opening settings.")
        }
    }

    /**
     * Checks whether WRITE_SETTINGS permission is granted.
     */
    fun canWriteSettings(): Boolean {
        return Settings.System.canWrite(context)
    }

    /**
     * Returns an intent to request WRITE_SETTINGS from the user.
     */
    fun requestWriteSettingsIntent(): Intent {
        return Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).setData(
            Uri.parse("package:${context.packageName}")
        )
    }
}
