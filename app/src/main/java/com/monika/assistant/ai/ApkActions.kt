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
 * The pending download is saved, so it survives activity recreation.
 */
class ApkActions(private val activity: Activity, private val context: Context) {

    private data class Pending(val fileName: String, val expectedSha: String?, val downloadId: Long)

    private val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private var pending: Pending? = loadPending()

    fun requestDownload(url: String, expectedSha: String?): DeviceActionResult {
        val cleanUrl = normalizeScheme(url)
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
        // Capture the download now. The confirm button must install this one, not whatever is pending later.
        val target = pending
            ?: return DeviceActionResult(
                success = false,
                message = "No downloaded APK to install. Download one first."
            )
        showConfirm(
            title = "Install app?",
            message = "File: ${target.fileName}\nAndroid will ask you to confirm the install.",
            positive = "Install"
        ) {
            installDownload(target)
        }
        return DeviceActionResult(
            success = true,
            message = "Please confirm the install on the screen.",
            requiresConfirmation = true
        )
    }

    private fun startDownload(url: String, fileName: String, sha: String?) {
        val dir = downloadDir() ?: run {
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
        setPending(Pending(fileName, sha, id))
        toast("Download started: $fileName")
    }

    private fun installDownload(target: Pending) {
        when (downloadStatus(target.downloadId)) {
            DownloadManager.STATUS_SUCCESSFUL -> Unit
            DownloadManager.STATUS_FAILED -> {
                clearPending(target)
                toast("The download failed. Ask me to download it again.")
                return
            }
            -1 -> {
                clearPending(target)
                toast("That download no longer exists. Download it again.")
                return
            }
            else -> {
                toast("The download is not finished yet.")
                return
            }
        }

        val dir = downloadDir() ?: run {
            toast("Storage is not available.")
            return
        }
        val file = File(dir, target.fileName)
        if (!file.exists()) {
            clearPending(target)
            toast("The downloaded file is missing.")
            return
        }

        val expected = target.expectedSha
        if (expected == null) {
            startInstall(file)
            return
        }

        // Hashing a large APK can take a while, so it runs off the main thread.
        toast("Checking the file...")
        Thread {
            val actual = try {
                sha256OfFile(file)
            } catch (e: Exception) {
                ""
            }
            activity.runOnUiThread {
                if (actual.equals(expected, ignoreCase = true)) {
                    startInstall(file)
                } else {
                    file.delete()
                    clearPending(target)
                    toast("SHA-256 does not match. The file was deleted and not installed.")
                }
            }
        }.start()
    }

    private fun startInstall(file: File) {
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
            file
        )
        val install = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        activity.startActivity(install)
    }

    /** Returns the DownloadManager status for this id, or -1 if the download is unknown. */
    private fun downloadStatus(id: Long): Int {
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val cursor = manager.query(DownloadManager.Query().setFilterById(id)) ?: return -1
        return cursor.use { c ->
            if (c.moveToFirst()) {
                c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            } else {
                -1
            }
        }
    }

    private fun loadPending(): Pending? {
        val name = prefs.getString("file", null) ?: return null
        val id = prefs.getLong("id", -1L)
        if (id < 0L) return null
        return Pending(name, prefs.getString("sha", null), id)
    }

    private fun setPending(value: Pending) {
        pending = value
        prefs.edit()
            .putString("file", value.fileName)
            .putLong("id", value.downloadId)
            .putString("sha", value.expectedSha)
            .apply()
    }

    private fun clearPending(target: Pending) {
        if (pending == target) pending = null
        // Saves and cleanup run on the UI thread, including the hash result callback.
        if (prefs.getLong("id", -1L) == target.downloadId) {
            prefs.edit().clear().apply()
        }
    }

    private fun downloadDir(): File? = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)

    private fun normalizeScheme(url: String): String =
        url.trim().replaceFirst(Regex("^https://", RegexOption.IGNORE_CASE), "https://")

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

    private companion object {
        const val PREFS = "apk_pending"
    }
}
