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

    suspend fun signIn(email: String, password: String): Pair<String?, String> =
        auth("token?grant_type=password", email, password)

    suspend fun signUp(email: String, password: String): Pair<String?, String> =
        auth("signup", email, password)

    suspend fun verifySignupOtp(email: String, code: String): Pair<String?, String> =
        withContext(Dispatchers.IO) {
            if (code.length != 6 || !code.all(Char::isDigit)) {
                return@withContext null to "Enter the 6-digit code from your email."
            }
            try {
                val body = JSONObject()
                    .put("type", "signup")
                    .put("email", email)
                    .put("token", code)
                    .toString()
                    .toRequestBody(jsonType)
                val request = Request.Builder()
                    .url("$base/auth/v1/verify")
                    .addHeader("apikey", key)
                    .addHeader("Content-Type", "application/json")
                    .post(body)
                    .build()
                client.newCall(request).execute().use { response ->
                    val responseText = response.body?.string().orEmpty()
                    val data = runCatching { JSONObject(responseText) }.getOrNull()
                    if (!response.isSuccessful) {
                        return@withContext null to (data?.let(::extractErrorMessage)
                            ?: "Code verification failed (HTTP ${response.code}).")
                    }
                    val access = data?.optString("access_token")
                        ?.takeIf { !it.isNullOrBlank() && it != "null" }
                    if (access == null) null to "Email verified, but no session was returned. Please sign in."
                    else access to "Success"
                }
            } catch (e: IOException) {
                null to "Network error. Check your internet connection and try again."
            } catch (e: Exception) {
                null to "Could not verify the code. Please try again."
            }
        }

    private suspend fun auth(path: String, email: String, password: String): Pair<String?, String> =
        withContext(Dispatchers.IO) {
            if (key.isBlank()) return@withContext null to "App configuration is missing the public Supabase key."
            if (email.isBlank() || !android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                return@withContext null to "Enter a valid email address."
            }
            if (password.length < 6) {
                return@withContext null to "Password must contain at least 6 characters."
            }
            try {
                val body = JSONObject().put("email", email).put("password", password)
                    .toString().toRequestBody(jsonType)
                val request = Request.Builder()
                    .url("$base/auth/v1/$path")
                    .addHeader("apikey", key)
                    .addHeader("Content-Type", "application/json")
                    .post(body)
                    .build()
                client.newCall(request).execute().use { response ->
                    val responseText = response.body?.string().orEmpty()
                    val data = runCatching { JSONObject(responseText) }.getOrNull()
                    if (!response.isSuccessful) {
                        return@withContext null to (data?.let(::extractErrorMessage)
                            ?: "Authentication failed (HTTP ${response.code}). Please try again.")
                    }
                    val access = data?.optString("access_token")
                        ?.takeIf { !it.isNullOrBlank() && it != "null" }
                    if (access == null) null to "OTP_SENT"
                    else access to "Success"
                }
            } catch (e: IOException) {
                null to "Network error. Check your internet connection and try again."
            } catch (e: Exception) {
                null to "Could not complete registration or sign-in. Please try again."
            }
        }

    private fun extractErrorMessage(data: JSONObject): String {
        val fields = listOf("error_description", "msg", "message", "error")
        for (field in fields) {
            val value = data.optString(field).trim()
            if (value.isNotEmpty() && value != "null") return value
        }
        val code = data.optString("code").ifBlank { data.optString("error_code") }
        return if (code.isNotBlank() && code != "null") "Authentication failed: $code"
        else "Authentication was rejected. Check your details and try again."
    }
}
