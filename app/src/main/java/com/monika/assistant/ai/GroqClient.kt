package com.monika.assistant.ai

import com.monika.assistant.BuildConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GroqClient(
    private val apiKey: String = BuildConfig.GROQ_API_KEY
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val systemPrompt =
        "You are Monika, a warm intelligent female AI companion. " +
        "Be concise, natural, and helpful. You are not Jarvis."

    fun chat(userMessage: String): String {
        if (apiKey.isBlank()) {
            return "Add GROQ_API_KEY in GitHub secrets or local.properties."
        }
        val body = JSONObject()
            .put("model", "llama-3.3-70b-versatile")
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemPrompt))
                    .put(JSONObject().put("role", "user").put("content", userMessage))
            )
            .put("temperature", 0.7)
            .toString()

        val req = Request.Builder()
            .url("https://api.groq.com/openai/v1/chat/completions")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) return "Groq error ${resp.code}"
            val json = JSONObject(raw)
            return json
                .getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
                .trim()
        }
    }
}
