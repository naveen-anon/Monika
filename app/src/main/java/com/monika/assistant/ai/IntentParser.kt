package com.monika.assistant.ai

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Strict parser for device-action JSON returned by the AI worker.
 *
 * Expected shape:
 *   { "action": "<whitelisted name>", "args": { ... }, "reply": "<short text>" }
 *
 * Rules:
 *   * Unknown action → no execution, return only the reply text.
 *   * Never eval anything, never run shell commands.
   *   Never build an intent from raw model text beyond whitelisted fields.
 */
sealed class IntentResult {
    data class Action(val action: String, val args: Map<String, String>, val reply: String) : IntentResult()
    data class ReplyOnly(val reply: String) : IntentResult()
    data class Error(val message: String) : IntentResult()
}

/** Whitelisted device actions (Phase B initial set). */
val WHITELISTED_ACTIONS = setOf(
    "open_app",
    "toggle_torch",
    "set_volume",
    "set_brightness",
    "open_settings_panel",
    "search_contacts",
    "call_contact",
    "dial_number",
    "search_photos",
    "play_music",
    "search_web",
    "search_store",
    "answer_call",
    "end_call",
    "open_url",
    "open_play_store",
    "download_apk",
    "install_apk"
)

class IntentParser {

    /**
     * Parses a raw JSON string from the AI worker into an [IntentResult].
     * Malformed JSON or missing required fields returns [IntentResult.Error].
     * Unknown actions return [IntentResult.ReplyOnly] — no execution.
     */
    fun parse(rawJson: String): IntentResult {
        val cleaned = rawJson.trim()
        if (cleaned.isEmpty()) {
            return IntentResult.Error("Empty response from AI.")
        }

        val json: JSONObject
        try {
            json = JSONObject(cleaned)
        } catch (e: JSONException) {
            return IntentResult.Error("Invalid JSON from AI: ${e.message}")
        }

        val reply = json.optString("reply", "").trim()
        val action = json.optString("action", null)

        if (action.isNullOrBlank()) {
            // No action requested — just return the reply text
            return if (reply.isNotEmpty()) IntentResult.ReplyOnly(reply)
            else IntentResult.Error("AI returned no action and no reply.")
        }

        if (action !in WHITELISTED_ACTIONS) {
            // Unknown action — return only the reply, do NOT execute
            return IntentResult.ReplyOnly(if (reply.isNotEmpty()) reply else "I can't do that.")
        }

        val argsJson = json.optJSONObject("args")
        val args = mutableMapOf<String, String>()
        if (argsJson != null) {
            val keys = JSONArray()
            keys.put("placeholder") // dummy to get keys iteration
            val iterator = argsJson.keys()
            while (iterator.hasNext()) {
                val key = iterator.next()
                args[key] = argsJson.optString(key, "")
            }
        }

        return IntentResult.Action(action, args.toMap(), reply)
    }
}

data class DeviceActionResult(
    val success: Boolean,
    val message: String,
    val requiresConfirmation: Boolean = false
)
