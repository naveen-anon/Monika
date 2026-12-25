package com.monika.assistant.ai

import android.util.Log
import com.monika.assistant.BuildConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Talks only to the Monika Cloudflare Worker. Provider keys (Hugging Face and
 * ElevenLabs) live in Worker secrets and are never compiled into the APK.
 *
 * - `POST /chat` → Hugging Face Inference Providers
 * - `POST /tts`  → ElevenLabs text-to-speech (female voice)
 */
class MonikaApiClient(
    private val proxyUrl: String = PROXY_URL,
    private val appSecret: String = BuildConfig.APP_SHARED_SECRET
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    fun chat(userMessage: String, history: List<ChatHistoryItem> = emptyList()): String {
        if (proxyUrl.contains("your-worker-name")) {
            throw MonikaApiException("Monika's AI worker is not configured yet.")
        }

        val historyJson = JSONArray()
        history.takeLast(MAX_HISTORY_ITEMS).forEach { item ->
            historyJson.put(
                JSONObject()
                    .put("role", item.role)
                    .put("content", item.text)
            )
        }
        val body = JSONObject()
            .put("message", userMessage)
            .put("history", historyJson)
            .toString()

        val request = requestBuilder("/chat")
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return client.newCall(request).execute().use { response ->
            val code = response.code
            val raw = response.body?.string().orEmpty()
            Log.d("MonikaApiClient", "Chat response: HTTP $code body length=${raw.length}")
            if (!response.isSuccessful) {
                throw MonikaApiException(errorMessage(raw, "Chat request failed (HTTP $code)."))
            }
            if (raw.isBlank()) {
                throw MonikaApiException("Chat request failed (HTTP $code): empty response body.")
            }
            val json = try {
                JSONObject(raw)
            } catch (e: JSONException) {
                throw MonikaApiException("Chat request failed (HTTP $code): invalid JSON response.")
            }
            val reply = json.optString("reply").trim()
            if (reply.isEmpty()) {
                throw MonikaApiException("The AI returned an empty reply.")
            }
            reply
        }
    }

    /** Returns MP3 bytes from the Worker's /tts route, or throws a safe error. */
    fun synthesize(text: String): ByteArray {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return ByteArray(0)

        val body = JSONObject()
            .put("text", cleanText)
            .toString()

        val request = requestBuilder("/tts")
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(request).execute().use { response ->
            val code = response.code
            val contentType = response.header("Content-Type").orEmpty()
            val bytes = response.body?.bytes() ?: ByteArray(0)
            Log.d("MonikaApiClient", "TTS response: HTTP $code bytes=${bytes.size}")
            if (!response.isSuccessful) {
                throw MonikaApiException(
                    errorMessage(String(bytes, Charsets.UTF_8), "Voice request failed (HTTP $code).")
                )
            }
            if (bytes.isEmpty()) {
                throw MonikaApiException("Voice service returned no audio.")
            }
            if (contentType.isNotBlank() && !contentType.contains("audio", ignoreCase = true)) {
                throw MonikaApiException("Voice service returned invalid audio.")
            }
            return bytes
        }
    }

    private fun requestBuilder(path: String): Request.Builder {
        val base = proxyUrl.trimEnd('/')
        return Request.Builder()
            .url("$base$path")
            .header("Accept", "application/json, audio/mpeg")
            .apply {
                if (appSecret.isNotBlank()) {
                    header("X-App-Secret", appSecret)
                }
            }
    }

    private fun errorMessage(raw: String, fallback: String): String {
        if (raw.isBlank()) return fallback
        return runCatching {
            val json = JSONObject(raw)
            json.optString("error").trim().ifEmpty { fallback }
        }.getOrDefault(fallback)
    }

    companion object {
        // Public URL of the deployed Worker. Provider API keys never live here.
        private const val PROXY_URL = "https://wispy-feather-0aa1.naveen1khatri.workers.dev"
        private const val MAX_HISTORY_ITEMS = 16
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}

data class ChatHistoryItem(val role: String, val text: String)

class MonikaApiException(message: String) : IOException(message)
