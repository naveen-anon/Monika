package com.monika.assistant.ai

import android.app.SearchManager
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.ContactsContract
import android.provider.Settings
import android.telecom.TelecomManager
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
    private val mediaPlayer: MediaPlayer = MediaPlayer()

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
            "search_contacts" -> {
                val query = actionResult.args["query"] ?: ""
                val results = searchContacts(query)
                DeviceActionResult(
                    success = true,
                    message = "Found ${results.size} contact(s) matching '$query'."
                )
            }
            "call_contact" -> {
                val number = actionResult.args["number"] ?: ""
                val direct = actionResult.args["direct"]?.toBooleanOrNull() ?: false
                callContact(number, useDirectCall = direct)
            }
            "dial_number" -> {
                val number = actionResult.args["number"] ?: ""
                dialNumber(number)
            }
            "answer_call" -> answerCall()
            "end_call" -> endCall()
            "search_photos" -> {
                val query = actionResult.args["query"] ?: ""
                val results = searchPhotos(query)
                DeviceActionResult(
                    success = true,
                    message = "Found ${results.size} photo(s) matching '$query'."
                )
            }
            "play_music" -> {
                val query = actionResult.args["query"] ?: ""
                playMusic(query)
            }
            "search_web" -> {
                val query = actionResult.args["query"] ?: ""
                searchWeb(query)
            }
            "search_store" -> {
                val query = actionResult.args["query"] ?: ""
                searchStore(query)
            }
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

    // ==================================================================
    // Phase C: Contacts and calls
    // ==================================================================

    /**
     * search_contacts — query ContactsContract by name, return matching contacts.
     * Requires READ_CONTACTS permission (requested at runtime by caller).
     */
    fun searchContacts(query: String): List<ContactInfo> {
        val contacts = mutableListOf<ContactInfo>()
        if (context.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return contacts
        }

        val projection = arrayOf(
            ContactsContract.Contacts._ID,
            ContactsContract.Contacts.DISPLAY_NAME,
            ContactsContract.Contacts.HAS_PHONE_NUMBER
        )
        val selection = "${ContactsContract.Contacts.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$query%")

        context.contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            "${ContactsContract.Contacts.DISPLAY_NAME} ASC"
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(cursor.getColumnIndexOrThrow(ContactsContract.Contacts._ID))
                val name = cursor.getString(cursor.getColumnIndexOrThrow(ContactsContract.Contacts.DISPLAY_NAME))
                val hasPhone = cursor.getInt(cursor.getColumnIndexOrThrow(ContactsContract.Contacts.HAS_PHONE_NUMBER)) > 0

                var phoneNumber: String? = null
                if (hasPhone) {
                    context.contentResolver.query(
                        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                        arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                        "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                        arrayOf(id),
                        null
                    )?.use { phoneCursor ->
                        if (phoneCursor.moveToFirst()) {
                            phoneNumber = phoneCursor.getString(phoneCursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER))
                        }
                    }
                }

                contacts.add(ContactInfo(id, name, phoneNumber))
            }
        }
        return contacts
    }

    /**
     * call_contact — dial a contact's phone number.
     * Uses ACTION_DIAL by default. ACTION_CALL only after user confirmation.
     */
    fun callContact(phoneNumber: String, useDirectCall: Boolean = false): DeviceActionResult {
        val number = phoneNumber.trim()
        if (number.isEmpty()) {
            return DeviceActionResult(success = false, message = "No phone number provided.")
        }

        val intent = if (useDirectCall) {
            // ACTION_CALL requires CALL_PHONE permission and user confirmation
            if (context.checkSelfPermission(android.Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
                return DeviceActionResult(
                    success = false,
                    message = "Direct calling requires CALL_PHONE permission."
                )
            }
            Intent(Intent.ACTION_CALL).setData(Uri.parse("tel:$number"))
        } else {
            // ACTION_DIAL — no permission needed, user confirms in dialer
            Intent(Intent.ACTION_DIAL).setData(Uri.parse("tel:$number"))
        }

        try {
            activity.startActivity(intent)
            return DeviceActionResult(
                success = true,
                message = if (useDirectCall) "Calling $number" else "Dialer opened with $number"
            )
        } catch (e: Exception) {
            return DeviceActionResult(
                success = false,
                message = "Could not call $number: ${e.message}"
            )
        }
    }

    /**
     * dial_number — dial a raw phone number via ACTION_DIAL (user confirms).
     * No permission needed.
     */
    fun dialNumber(phoneNumber: String): DeviceActionResult {
        return callContact(phoneNumber, useDirectCall = false)
    }

    /**
     * answer_call — answer an incoming call via TelecomManager.
     * Capability-gated: only works if this app is the default phone app.
     */
    fun answerCall(): DeviceActionResult {
        val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        if (telecomManager == null) {
            return DeviceActionResult(
                success = false,
                message = "Telecom service not available on this device."
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!telecomManager.isAnswerCallEnabled) {
                return DeviceActionResult(
                    success = false,
                    message = "Answering calls is not supported on this phone (not default phone app)."
                )
            }
            try {
                telecomManager.acceptRingingCall()
                return DeviceActionResult(success = true, message = "Call answered.")
            } catch (e: Exception) {
                return DeviceActionResult(
                    success = false,
                    message = "Could not answer call: ${e.message}"
                )
            }
        } else {
            return DeviceActionResult(
                success = false,
                message = "Call answering requires API 23+."
            )
        }
    }

    /**
     * end_call — end an active call via TelecomManager.
     * Capability-gated: only works if this app is the default phone app.
     */
    fun endCall(): DeviceActionResult {
        val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        if (telecomManager == null) {
            return DeviceActionResult(
                success = false,
                message = "Telecom service not available on this device."
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!telecomManager.isAnswerCallEnabled) {
                return DeviceActionResult(
                    success = false,
                    message = "Ending calls is not supported on this phone (not default phone app)."
                )
            }
            try {
                telecomManager.endCall()
                return DeviceActionResult(success = true, message = "Call ended.")
            } catch (e: Exception) {
                return DeviceActionResult(
                    success = false,
                    message = "Could not end call: ${e.message}"
                )
            }
        } else {
            return DeviceActionResult(
                success = false,
                message = "Call ending requires API 23+."
            )
        }
    }

    /**
     * WhatsApp calls are unsupported by Android. Offer to open WhatsApp chat instead.
     */
    fun openWhatsAppChat(phoneNumber: String): DeviceActionResult {
        val cleanNumber = phoneNumber.replace(Regex("[^0-9+]"), "")
        val waUrl = "https://wa.me/$cleanNumber"
        val intent = Intent(Intent.ACTION_VIEW).setData(Uri.parse(waUrl))
        try {
            activity.startActivity(intent)
            return DeviceActionResult(
                success = true,
                message = "Opening WhatsApp chat."
            )
        } catch (e: Exception) {
            return DeviceActionResult(
                success = false,
                message = "Could not open WhatsApp: ${e.message}"
            )
        }
    }

    // ==================================================================
    // Phase D: Photos and music
    // ==================================================================

    /**
     * search_photos — query MediaStore by filename and date.
     * Requires READ_MEDIA_IMAGES (API 33+) or READ_EXTERNAL_STORAGE (below API 33).
     * Content search (ML Kit labeling) is NOT implemented here — no upload,
     * on-device only, cached labels. See spec section 1.
     */
    fun searchPhotos(query: String): List<PhotoInfo> {
        val photos = mutableListOf<PhotoInfo>()

        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATA
        )

        val selection: String?
        val selectionArgs: Array<String>?
        if (query.isNotBlank()) {
            selection = "${MediaStore.Images.Media.DISPLAY_NAME} LIKE ?"
            selectionArgs = arrayOf("%$query%")
        } else {
            selection = null
            selectionArgs = null
        }

        val sortOrder = "${MediaStore.Images.Media.DATE_TAKEN} DESC"

        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        context.contentResolver.query(
            uri,
            projection,
            selection,
            selectionArgs,
            sortOrder
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)

            while (cursor.moveToNext()) {
                val id = cursor.getString(idCol)
                val name = cursor.getString(nameCol)
                val dateTaken = cursor.getLong(dateCol)
                val contentUri = Uri.withAppendedPath(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    id
                )
                photos.add(PhotoInfo(id, name, contentUri, dateTaken))
            }
        }
        return photos
    }

    /**
     * play_music — search local MediaStore.Audio and play with MediaPlayer.
     * For streaming apps, uses INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH.
     */
    fun playMusic(query: String): DeviceActionResult {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.DATA
        )
        val selection = "${MediaStore.Audio.Media.DISPLAY_NAME} LIKE ? OR ${MediaStore.Audio.Media.ARTIST} LIKE ?"
        val selectionArgs = arrayOf("%$query%", "%$query%")

        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            "${MediaStore.Audio.Media.DISPLAY_NAME} ASC"
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID))
                val name = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME))
                val contentUri = Uri.withAppendedPath(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    id
                )

                try {
                    mediaPlayer.reset()
                    mediaPlayer.setDataSource(context, contentUri)
                    mediaPlayer.prepare()
                    mediaPlayer.start()
                    return DeviceActionResult(
                        success = true,
                        message = "Playing: $name"
                    )
                } catch (e: Exception) {
                    return DeviceActionResult(
                        success = false,
                        message = "Could not play $name: ${e.message}"
                    )
                }
            }
        }

        // No local match — try streaming app intent
        try {
            val streamIntent = Intent(Intent.ACTION_MEDIA_PLAY_FROM_SEARCH)
            streamIntent.putExtra(SearchManager.QUERY, query)
            activity.startActivity(streamIntent)
            return DeviceActionResult(
                success = true,
                message = "Searching for '$query' in music apps."
            )
        } catch (e: Exception) {
            return DeviceActionResult(
                success = false,
                message = "No music found for '$query' and no streaming app available."
            )
        }
    }

    /**
     * Releases the MediaPlayer when the activity is destroyed.
     */
    fun release() {
        mediaPlayer.release()
    }

    // ==================================================================
    // Phase E: Web and shopping
    // ==================================================================

    /**
     * search_web — open a web search URL via ACTION_VIEW.
     * Lets the user pick their preferred browser.
     */
    fun searchWeb(query: String): DeviceActionResult {
        val encodedQuery = Uri.encode(query)
        val url = "https://www.google.com/search?q=$encodedQuery"
        return openUrl(url, "web search")
    }

    /**
     * search_store — open a shopping search URL via ACTION_VIEW.
     * Lets the user pick their preferred store app/browser.
     */
    fun searchStore(query: String): DeviceActionResult {
        val encodedQuery = Uri.encode(query)
        // Multiple store options — user can pick via intent chooser
        val url = "https://www.google.com/search?tbm=shop&q=$encodedQuery"
        return openUrl(url, "shopping search")
    }

    private fun openUrl(url: String, label: String): DeviceActionResult {
        val intent = Intent(Intent.ACTION_VIEW).setData(Uri.parse(url))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
            return DeviceActionResult(success = true, message = "Opening $label.")
        } catch (e: Exception) {
            return DeviceActionResult(
                success = false,
                message = "Could not open $label: ${e.message}"
            )
        }
    }
}

/**
 * Photo info returned by searchPhotos.
 */
data class PhotoInfo(
    val id: String,
    val name: String,
    val contentUri: Uri,
    val dateTaken: Long
)

/**
 * Contact info returned by searchContacts.
 */
data class ContactInfo(
    val id: String,
    val name: String,
    val phoneNumber: String?
)
