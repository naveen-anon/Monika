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
 * Talks to Hugging Face (chat) and ElevenLabs (TTS) directly.
 *
 * - `POST /chat` → Hugging Face Inference Providers (via Worker proxy)
 * - `POST /tts`  → ElevenLabs text-to-speech (direct, female voice)
 */
class MonikaApiClient(
    private val proxyUrl: String = PROXY_URL,
    private val appSecret: String = BuildConfig.APP_SHARED_SECRET,
    private val elevenLabsApiKey: String = BuildConfig.ELEVENLABS_API_KEY,
    private val elevenLabsVoiceId: String = BuildConfig.ELEVENLABS_VOICE_ID,
    private val groqApiKey: String = BuildConfig.GROQ_API_KEY,
    private val groqModel: String = BuildConfig.GROQ_MODEL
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

    /** Cloud parsing via Groq (Llama-3.1-8b-instant). Returns the AI reply text. */
    fun groqChat(userMessage: String, history: List<ChatHistoryItem> = emptyList()): String {
        if (groqApiKey.isBlank()) {
            throw MonikaApiException("Groq API key is not configured.")
        }

        val messagesJson = JSONArray()
        // System prompt to make Monika a friendly female companion
        messagesJson.put(
            JSONObject()
                .put("role", "system")
                .put("content", "You are Monika, a warm, friendly and helpful female AI companion. Reply in Hindi-English mix (Hinglish) when it feels natural. Keep responses concise, conversational and emotionally supportive.")
        )
        history.takeLast(MAX_HISTORY_ITEMS).forEach { item ->
            messagesJson.put(
                JSONObject()
                    .put("role", item.role)
                    .put("content", item.text)
            )
        }
        messagesJson.put(
            JSONObject()
                .put("role", "user")
                .put("content", userMessage)
        )

        val body = JSONObject()
            .put("model", groqModel)
            .put("messages", messagesJson)
            .put("temperature", 0.7)
            .put("max_tokens", 1024)
            .put("stream", false)
            .toString()

        val request = Request.Builder()
            .url("https://api.groq.com/openai/v1/chat/completions")
            .header("Authorization", "Bearer $groqApiKey")
            .header("Content-Type", "application/json")
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return client.newCall(request).execute().use { response ->
            val code = response.code
            val raw = response.body?.string().orEmpty()
            Log.d("MonikaApiClient", "Groq response: HTTP $code body length=${raw.length}")
            if (!response.isSuccessful) {
                throw MonikaApiException(errorMessage(raw, "Groq request failed (HTTP $code)."))
            }
            val json = JSONObject(raw)
            val choices = json.optJSONArray("choices")
            if (choices == null || choices.length() == 0) {
                throw MonikaApiException("Groq returned no choices.")
            }
            val message = choices.getJSONObject(0).optJSONObject("message")
            val content = message?.optString("content")?.trim()
            if (content.isNullOrBlank()) {
                throw MonikaApiException("Groq returned an empty reply.")
            }
            content
        }
    }

    /** Returns MP3 bytes generated by ElevenLabs (female voice), or throws a safe error. */
    fun synthesize(text: String): ByteArray {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return ByteArray(0)
        if (elevenLabsApiKey.isBlank()) {
            throw MonikaApiException("ElevenLabs API key is not configured.")
        }

        val body = JSONObject()
            .put("text", cleanText)
            .put("model_id", "eleven_multilingual_v2")
            .put("voice_settings", JSONObject()
                .put("stability", 0.5)
                .put("similarity_boost", 0.75)
                .put("style", 0.4)
                .put("use_speaker_boost", true))
            .toString()

        val request = Request.Builder()
            .url("https://api.elevenlabs.io/v1/text-to-speech/$elevenLabsVoiceId")
            .header("Accept", "audio/mpeg")
            .header("Content-Type", "application/json")
            .header("xi-api-key", elevenLabsApiKey)
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(request).execute().use { response ->
            val code = response.code
            val raw = response.body?.string().orEmpty()
            Log.d("MonikaApiClient", "ElevenLabs TTS response: HTTP $code body length=${raw.length}")
            if (!response.isSuccessful) {
                throw MonikaApiException(errorMessage(raw, "ElevenLabs voice request failed (HTTP $code)."))
            }
            val contentType = response.header("Content-Type").orEmpty()
            val bytes = response.body?.bytes() ?: ByteArray(0)
            if (bytes.isEmpty()) {
                throw MonikaApiException("ElevenLabs returned no audio.")
            }
            if (contentType.isNotBlank() && !contentType.contains("audio", ignoreCase = true)) {
                throw MonikaApiException(errorMessage(String(bytes), "ElevenLabs returned invalid audio."))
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
