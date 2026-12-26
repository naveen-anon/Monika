package com.monika.assistant.ai

/**
 * Pure APK rules: file names, host display, and SHA-256 format.
 * No Android imports, so these run in JVM unit tests.
 */
object ApkRules {

    private val SHA256_HEX = Regex("^[0-9a-fA-F]{64}$")
    private val UNSAFE_CHARS = Regex("[^A-Za-z0-9._-]")

    fun isSha256Hex(value: String): Boolean = SHA256_HEX.matches(value.trim())

    /** Safe local file name taken from the URL path. Always ends with .apk, or null. */
    fun fileNameFor(url: String): String? {
        if (!WebActions.isApkUrl(url)) return null
        val path = url.trim().substringBefore('?').substringBefore('#')
        val cleaned = path.substringAfterLast('/')
            .replace(UNSAFE_CHARS, "_")
            .trim('.', '_')
        if (cleaned.isEmpty()) return null
        return if (cleaned.lowercase().endsWith(".apk")) cleaned else null
    }

    /** Host name shown to the user, so they know where the file comes from. */
    fun hostOf(url: String): String =
        url.trim().substringAfter("://").substringBefore('/').substringBefore('?')
}
