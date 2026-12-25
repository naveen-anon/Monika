package com.monika.assistant.ai

import java.net.URLEncoder
import java.security.MessageDigest

/**
 * Pure helpers for web, store, and app-link actions.
 * No Android imports, so these run in JVM unit tests.
 */
object WebActions {

    private val PACKAGE_NAME = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+\$")

    /** Store key to search URL prefix. The query is appended, URL-encoded. */
    val STORE_SEARCH_TEMPLATES: Map<String, String> = mapOf(
        "amazon" to "https://www.amazon.in/s?k=",
        "flipkart" to "https://www.flipkart.com/search?q=",
        "google_shopping" to "https://www.google.com/search?tbm=shop&q="
    )

    fun searchUrl(query: String): String = "https://www.google.com/search?q=" + encode(query)

    fun storeSearchUrl(store: String, query: String): String? {
        val prefix = STORE_SEARCH_TEMPLATES[store.trim().lowercase()] ?: return null
        return prefix + encode(query)
    }

    fun isHttpsUrl(url: String): Boolean {
        val clean = url.trim()
        return clean.startsWith("https://", ignoreCase = true) && clean.length > "https://".length
    }

    fun isApkUrl(url: String): Boolean {
        if (!isHttpsUrl(url)) return false
        val path = url.trim().substringBefore('?').substringBefore('#')
        return path.lowercase().endsWith(".apk")
    }

    fun isValidPackageName(name: String): Boolean = PACKAGE_NAME.matches(name)

    fun marketUrl(packageName: String): String = "market://details?id=$packageName"

    fun playStoreWebUrl(packageName: String): String =
        "https://play.google.com/store/apps/details?id=$packageName"

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun encode(query: String): String = URLEncoder.encode(query, "UTF-8")
}
