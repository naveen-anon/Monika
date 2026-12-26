package com.monika.assistant.ai

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.security.MessageDigest

/**
 * APK download and install. Every step asks the user first.
 * Nothing installs silently: Android's installer always asks for confirmation.
 */
class ApkActions(private val activity: Activity, private val context: Context) {

    private data class Pending(val file: File, val expectedSha: String?, val downloadId: Long)

    private var pending: Pending? = null

    fun requestDownload(url: String, expectedSha: String?): DeviceActionResult {
        val cleanUrl = url.trim()
        if (!WebActions.isApkUrl(cleanUrl)) {
            return DeviceActionResult(
                success = false,
                message = "Only https links to a .apk file can be downloaded."
            )
        }
        val fileName = ApkRules.fileNameFor(cleanUrl)
            ?: return DeviceActionResult(
                success = false,
                message = "Could not read a safe file name from that link."
            )
        val sha = expectedSha?.trim()?.takeIf { it.isNotEmpty() }
        if (sha != null && !ApkRules.isSha256Hex(sha)) {
            return DeviceActionResult(success = false, message = "The SHA-256 value is not valid.")
        }
        val shaNote = if (sha == null) {
            "No SHA-256 given, so the file cannot be checked."
        } else {
            "The file will be checked against the SHA-256 you gave."
        }
        showConfirm(
            title = "Download APK?",
            message = "File: $fileName\nFrom: ${ApkRules.hostOf(cleanUrl)}\n$shaNote",
            positive = "Download"
        ) {
            startDownload(cleanUrl, fileName, sha)
        }
        return DeviceActionResult(
            success = true,
            message = "Please confirm the download on the screen.",
            requiresConfirmation = true
        )
    }

    fun requestInstall(): DeviceActionResult {
        val current = pending
            ?: return DeviceActionResult(
                success = false,
                message = "No downloaded APK to install. Download one first."
            )
        showConfirm(
            title = "Install app?",
            message = "File: ${current.file.name}\nAndroid will ask you to confirm the install.",
            positive = "Install"
        ) {
            installPending()
        }
        return DeviceActionResult(
            success = true,
            message = "Please confirm the install on the screen.",
            requiresConfirmation = true
        )
    }

    private fun startDownload(url: String, fileName: String, sha: String?) {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        if (dir == null) {
            toast("Storage is not available.")
            return
        }
        val file = File(dir, fileName)
        if (file.exists()) file.delete()

        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(fileName)
            .setDescription("Monika APK download")
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val id = manager.enqueue(request)
        pending = Pending(file = file, expectedSha = sha, downloadId = id)
        toast("Download started: $fileName")
    }

    private fun installPending() {
        val current = pending
        if (current == null) {
            toast("Nothing to install.")
            return
        }
        if (!isDownloadComplete(current.downloadId)) {
            toast("The download is not finished yet.")
            return
        }
        if (!current.file.exists()) {
            pending = null
            toast("The downloaded file is missing.")
            return
        }
        val expected = current.expectedSha
        if (expected != null && !sha256OfFile(current.file).equals(expected, ignoreCase = true)) {
            current.file.delete()
            pending = null
            toast("SHA-256 does not match. The file was deleted and not installed.")
            return
        }
        if (!context.packageManager.canRequestPackageInstalls()) {
            toast("Allow installs from Monika on the next screen, then try again.")
            activity.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                    .setData(Uri.parse("package:${context.packageName}"))
            )
            return
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            current.file
        )
        val install = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        activity.startActivity(install)
    }

    private fun isDownloadComplete(id: Long): Boolean {
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val cursor = manager.query(DownloadManager.Query().setFilterById(id)) ?: return false
        return cursor.use { c ->
            c.moveToFirst() &&
                c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) ==
                DownloadManager.STATUS_SUCCESSFUL
        }
    }

    private fun sha256OfFile(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun showConfirm(title: String, message: String, positive: String, onYes: () -> Unit) {
        if (activity.isFinishing) return
        AlertDialog.Builder(activity)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(positive) { _, _ -> onYes() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun toast(text: String) {
        Toast.makeText(activity, text, Toast.LENGTH_LONG).show()
    }
}
