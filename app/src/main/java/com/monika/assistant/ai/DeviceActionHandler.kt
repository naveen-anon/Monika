package com.monika.assistant.ai

import android.app.Activity
import android.app.SearchManager
import android.content.ActivityNotFoundException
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

class DeviceActionHandler(private val activity: Activity, private val context: Context) {

    private val packageManager: PackageManager = context.packageManager
    private val audioManager: AudioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val cameraManager: CameraManager? =
        context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private val mediaPlayer: MediaPlayer = MediaPlayer()
    private val apkActions = ApkActions(activity, context)

    fun handle(actionResult: IntentResult.Action): DeviceActionResult {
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
                // Voice commands never place a call directly. The user taps to call.
                val direct = false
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
                openUrl(WebActions.searchUrl(query), "web search")
            }
            "search_store" -> {
                val query = actionResult.args["query"] ?: ""
                val store = actionResult.args["store"] ?: "google_shopping"
                searchStore(query, store)
            }
            "open_url" -> openSafeUrl(actionResult.args["url"] ?: "")
            "open_play_store" -> openPlayStore(actionResult.args["package"] ?: "")
            "download_apk" -> apkActions.requestDownload(actionResult.args["url"] ?: "", actionResult.args["sha256"])
            "install_apk" -> apkActions.requestInstall()
            else -> DeviceActionResult(
                success = false,
                message = "Unknown action: ${actionResult.action}"
            )
        }
    }

    private fun openApp(args: Map<String, String>): DeviceActionResult {
        val packageName = args["packageName"] ?: args["app"]
        if (packageName.isNullOrBlank()) {
            return DeviceActionResult(success = false, message = "No app name specified.")
        }

        var launchIntent: Intent? = packageManager.getLaunchIntentForPackage(packageName.trim())
        if (launchIntent == null) {
            val queryIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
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
            }
        }
        if (torchCameraId == null) {
            torchCameraId = cameraIdList.first()
        }

        try {
            cameraManager!!.setTorchMode(torchCameraId!!, true)
            return DeviceActionResult(
                success = true,
                message = "Torch on"
            )
        } catch (e: Exception) {
            return DeviceActionResult(
                success = false,
                message = "Could not toggle torch: ${e.message}"
            )
        }
    }

    private fun setVolume(args: Map<String, String>): DeviceActionResult {
        val direction = args["direction"]?.lowercase()
        val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)

        val newVolume = when (direction) {
            "up" -> (current + 5).coerceAtMost(maxVolume)
            "down" -> (current - 5).coerceAtLeast(0)
            "mute" -> 0
            else -> {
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

    private fun setBrightness(args: Map<String, String>): DeviceActionResult {
        if (!Settings.System.canWrite(context)) {
            return DeviceActionResult(
                success = false,
                message = "Brightness control needs WRITE_SETTINGS permission."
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
                context.contentResolver,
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

    private fun openSettingsPanel(): DeviceActionResult {
        try {
            val intent = Intent(Settings.ACTION_SETTINGS)
            activity.startActivity(intent)
            return DeviceActionResult(success = true, message = "Opening settings.")
        } catch (e: Exception) {
            return DeviceActionResult(
                success = false,
                message = "Settings not available: ${e.message}"
            )
        }
    }

    fun canWriteSettings(): Boolean {
        return Settings.System.canWrite(context)
    }

    fun requestWriteSettingsIntent(): Intent {
        return Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).setData(
            Uri.parse("package:${context.packageName}")
        )
    }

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

    fun callContact(phoneNumber: String, useDirectCall: Boolean = false): DeviceActionResult {
        val number = phoneNumber.trim()
        if (number.isEmpty()) {
            return DeviceActionResult(success = false, message = "No phone number provided.")
        }

        val intent = if (useDirectCall) {
            if (context.checkSelfPermission(android.Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
                return DeviceActionResult(
                    success = false,
                    message = "Direct calling requires CALL_PHONE permission."
                )
            }
            Intent(Intent.ACTION_CALL).setData(Uri.parse("tel:$number"))
        } else {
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

    fun dialNumber(phoneNumber: String): DeviceActionResult {
        return callContact(phoneNumber, useDirectCall = false)
    }

    fun answerCall(): DeviceActionResult {
        val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        if (telecomManager == null) {
            return DeviceActionResult(
                success = false,
                message = "Telecom service not available on this device."
            )
        }

        try {
            telecomManager.acceptRingingCall()
            return DeviceActionResult(success = true, message = "Call answered.")
        } catch (e: Exception) {
            return DeviceActionResult(
                success = false,
                message = "Could not answer call (not default phone app?)."
            )
        }
    }

    fun endCall(): DeviceActionResult {
        // TelecomManager.endCall() exists only from API 28; minSdk is 26.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return DeviceActionResult(
                success = false,
                message = "Ending calls needs Android 9 or newer."
            )
        }
        val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        if (telecomManager == null) {
            return DeviceActionResult(
                success = false,
                message = "Telecom service not available on this device."
            )
        }

        try {
            telecomManager.endCall()
            return DeviceActionResult(success = true, message = "Call ended.")
        } catch (e: Exception) {
            return DeviceActionResult(
                success = false,
                message = "Could not end call (not default phone app?)."
            )
        }
    }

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

        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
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

        return DeviceActionResult(
            success = false,
            message = "No music found for '$query'."
        )
    }

    fun release() {
        mediaPlayer.release()
    }

    private fun openSafeUrl(url: String): DeviceActionResult {
        val clean = url.trim()
        if (!WebActions.isHttpsUrl(clean)) {
            return DeviceActionResult(success = false, message = "Only https links can be opened.")
        }
        return openUrl(clean, "page")
    }

    private fun searchStore(query: String, store: String): DeviceActionResult {
        val url = WebActions.storeSearchUrl(store, query)
            ?: return DeviceActionResult(
                success = false,
                message = "Unknown store '$store'. Try amazon, flipkart, or google_shopping."
            )
        return openUrl(url, "$store search")
    }

    private fun openPlayStore(pkg: String): DeviceActionResult {
        val name = pkg.trim()
        if (!WebActions.isValidPackageName(name)) {
            return DeviceActionResult(success = false, message = "That is not a valid app package name.")
        }
        val market = Intent(Intent.ACTION_VIEW, Uri.parse(WebActions.marketUrl(name)))
        market.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(market)
            DeviceActionResult(success = true, message = "Opening Play Store for $name.")
        } catch (e: ActivityNotFoundException) {
            openUrl(WebActions.playStoreWebUrl(name), "Play Store page for $name")
        }
    }

    private fun openUrl(urlString: String, label: String): DeviceActionResult {
        val intent = Intent(Intent.ACTION_VIEW).setData(Uri.parse(urlString))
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

data class ContactInfo(
    val id: String,
    val name: String,
    val phoneNumber: String?
)

data class PhotoInfo(
    val id: String,
    val name: String,
    val contentUri: Uri,
    val dateTaken: Long
)