package com.monika.assistant.auth

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

const val MONIKA_WORKER_URL = "https://wispy-feather-0aa1.naveen1khatri.workers.dev"

data class AccountSession(val token: String, val username: String)

data class AuthResult(val session: AccountSession?, val error: String?)

object SessionStore {
    private const val PREFS = "monika_session"

    fun load(context: Context): AccountSession? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val token = prefs.getString("token", null) ?: return null
        val username = prefs.getString("username", null) ?: return null
        return AccountSession(token, username)
    }

    fun save(context: Context, session: AccountSession) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("token", session.token)
            .putString("username", session.username)
            .apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}

object AuthApi {
    fun signup(username: String, password: String): AuthResult =
        send("/auth/signup", username, password)

    fun login(username: String, password: String): AuthResult =
        send("/auth/login", username, password)

    fun logout(token: String) {
        try {
            request("POST", "/auth/logout", null, token)
        } catch (e: Exception) {
            // The local session is cleared anyway, so a failed server call is not fatal.
        }
    }

    private fun send(path: String, username: String, password: String): AuthResult {
        val body = JSONObject()
            .put("username", username)
            .put("password", password)
            .toString()
        return try {
            val (code, text) = request("POST", path, body, null)
            val json = JSONObject(text)
            if (code in 200..299) {
                val user = json.getJSONObject("user")
                AuthResult(
                    AccountSession(json.getString("token"), user.optString("username", username)),
                    null
                )
            } else {
                AuthResult(null, json.optString("error", "Something went wrong (HTTP $code)."))
            }
        } catch (e: Exception) {
            AuthResult(null, "Could not reach Moni's server. Check your internet.")
        }
    }

    private fun request(method: String, path: String, body: String?, token: String?): Pair<Int, String> {
        val conn = URL(MONIKA_WORKER_URL + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("Content-Type", "application/json")
            if (token != null) conn.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                conn.doOutput = true
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: "{}"
            return code to text
        } finally {
            conn.disconnect()
        }
    }
}
