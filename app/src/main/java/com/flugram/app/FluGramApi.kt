package com.flugram.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException

class FluGramApi {
    private val client = OkHttpClient()
    private val base = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val key = BuildConfig.SUPABASE_ANON_KEY
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun signIn(email: String, password: String): Pair<String?, String> = auth("token?grant_type=password", email, password)
    suspend fun signUp(email: String, password: String): Pair<String?, String> = auth("signup", email, password)

    private suspend fun auth(path: String, email: String, password: String): Pair<String?, String> = withContext(Dispatchers.IO) {
        if (key.isBlank()) return@withContext null to "Add SUPABASE_ANON_KEY to build configuration first."
        if (email.isBlank() || password.length < 6) return@withContext null to "Enter an email and a password of at least 6 characters."
        try {
            val body = JSONObject().put("email", email).put("password", password).toString().toRequestBody(jsonType)
            val request = Request.Builder().url("$base/auth/v1/$path").addHeader("apikey", key)
                .addHeader("Content-Type", "application/json").post(body).build()
            client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val message = runCatching { JSONObject(text).optString("msg").ifBlank { JSONObject(text).optString("message") } }.getOrNull()
                    return@withContext null to (message?.takeIf { it.isNotBlank() } ?: "Supabase request failed (${response.code}).")
                }
                val data = JSONObject(text)
                val access = data.optString("access_token").takeIf { it.isNotBlank() }
                if (access == null) null to "Check your email to confirm the account, then sign in." else access to "Success"
            }
        } catch (e: IOException) {
            null to "Network error. Check your connection and Supabase URL."
        } catch (e: Exception) {
            null to "Could not complete authentication."
        }
    }
}
