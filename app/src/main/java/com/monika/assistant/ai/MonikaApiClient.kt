package com.monika.assistant.ai

import com.monika.assistant.BuildConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Talks to our own Cloudflare Worker proxy, never to Groq directly.
 * The Groq key lives only in the Worker's environment, server-side —
 * it is never compiled into this APK.
 *
 * X-App-Secret is a shared app-level secret (BuildConfig.APP_SHARED_SECRET,
 * injected at build time from a GitHub Actions secret). It deters casual
 * scraping of the proxy endpoint and lets you kill/rotate access instantly
 * from the Cloudflare dashboard without touching the app. It is NOT strong
 * per-device auth — anyone who fully decompiles the APK can extract it too.
 * Pair this with Cloudflare's built-in rate limiting for real abuse protection.
 */
class MonikaApiClient(
    private val proxyUrl: String = PROXY_URL,
    private val appSecret: String = BuildConfig.APP_SHARED_SECRET
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    fun chat(userMessage: String): String {
        if (proxyUrl.contains("your-worker-name")) {
            return "Set PROXY_URL in MonikaApiClient.kt to your deployed Worker URL."
        }
        if (appSecret.isBlank()) {
            return "Add APP_SHARED_SECRET in GitHub secrets."
        }

        val body = JSONObject()
            .put("message", userMessage)
            .toString()

        val req = Request.Builder()
            .url(proxyUrl)
            .addHeader("X-App-Secret", appSecret)
            .addHeader("Content-Type", "application/json")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) return "Proxy error ${resp.code}"
            val json = JSONObject(raw)
            if (json.has("error")) return "Error: ${json.getString("error")}"
            return json.optString("reply", "No response.").trim()
        }
    }

    companion object {
        // Not secret — just the public URL of your deployed Worker.
        // Replace this before building a release you'll actually use.
        private const val PROXY_URL = "https://wispy-feather-0aa1.naveen1khatri.workers.dev"
    }
}
