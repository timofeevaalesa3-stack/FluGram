package com.flugram.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class UsernameAuthResult(
    val accessToken: String?,
    val refreshToken: String?,
    val userId: String?,
    val username: String?,
    val phoneVisible: Boolean = false,
    val message: String
)

class FluGramApi {
    private val client = OkHttpClient()
    private val base = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val key = BuildConfig.SUPABASE_ANON_KEY
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun registerUsername(rawUsername: String, password: String): UsernameAuthResult = withContext(Dispatchers.IO) {
        val username = rawUsername.trim().removePrefix("@")
        if (!username.matches(Regex("^[A-Za-z0-9_]{5,32}$"))) return@withContext failure("Юзернейм: 5–32 символа, латинские буквы, цифры или _.")
        if (password.length < 8) return@withContext failure("Пароль должен содержать минимум 8 символов.")
        try {
            val request = Request.Builder().url("$base/functions/v1/flugram-auth-register")
                .addHeader("apikey", key).addHeader("Content-Type", "application/json")
                .post(JSONObject().put("username", username).put("password", password).toString().toRequestBody(jsonType)).build()
            client.newCall(request).execute().use { response ->
                val result = JSONObject(response.body?.string().orEmpty().ifBlank { "{}" })
                if (!response.isSuccessful) return@withContext failure(result.optString("error", "Не удалось создать аккаунт."))
            }
            signIn(username, password)
        } catch (e: Exception) { failure("Не удалось создать аккаунт. Проверьте интернет.") }
    }

    suspend fun signIn(rawUsername: String, password: String): UsernameAuthResult = withContext(Dispatchers.IO) {
        val username = rawUsername.trim().removePrefix("@")
        if (!username.matches(Regex("^[A-Za-z0-9_]{5,32}$"))) return@withContext failure("Проверьте юзернейм.")
        if (password.isBlank()) return@withContext failure("Введите пароль.")
        try {
            val email = "${username.lowercase()}@accounts.flugram.invalid"
            val body = JSONObject().put("email", email).put("password", password).toString().toRequestBody(jsonType)
            val request = Request.Builder().url("$base/auth/v1/token?grant_type=password")
                .addHeader("apikey", key).addHeader("Content-Type", "application/json").post(body).build()
            client.newCall(request).execute().use { response ->
                val data = JSONObject(response.body?.string().orEmpty().ifBlank { "{}" })
                if (!response.isSuccessful) return@withContext failure("Неверный юзернейм или пароль.")
                val access = data.optString("access_token").takeIf { it.isNotBlank() && it != "null" }
                val refresh = data.optString("refresh_token").takeIf { it.isNotBlank() && it != "null" }
                val userId = data.optJSONObject("user")?.optString("id")?.takeIf { it.isNotBlank() && it != "null" }
                if (access == null || refresh == null || userId == null) return@withContext failure("Supabase не вернул сессию.")
                UsernameAuthResult(access, refresh, userId, username, false, "Успешно")
            }
        } catch (e: Exception) { failure("Не удалось войти. Проверьте интернет.") }
    }

    suspend fun restoreSession(refreshToken: String): UsernameAuthResult = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().put("refresh_token", refreshToken).toString().toRequestBody(jsonType)
            val request = Request.Builder().url("$base/auth/v1/token?grant_type=refresh_token")
                .addHeader("apikey", key).addHeader("Content-Type", "application/json").post(body).build()
            client.newCall(request).execute().use { response ->
                val data = JSONObject(response.body?.string().orEmpty().ifBlank { "{}" })
                if (!response.isSuccessful) return@withContext failure("Сессия истекла. Войдите снова.")
                val access = data.optString("access_token").takeIf { it.isNotBlank() && it != "null" }
                val refresh = data.optString("refresh_token").takeIf { it.isNotBlank() && it != "null" }
                val user = data.optJSONObject("user") ?: return@withContext failure("Пользователь не найден.")
                val userId = user.optString("id").takeIf { it.isNotBlank() && it != "null" }
                val name = user.optJSONObject("user_metadata")?.optString("username")?.takeIf { it.isNotBlank() }
                    ?: return@withContext failure("Юзернейм не найден.")
                if (access == null || refresh == null || userId == null) return@withContext failure("Не удалось восстановить сессию.")
                UsernameAuthResult(access, refresh, userId, name, false, "Успешно")
            }
        } catch (e: Exception) { failure("Нет соединения. Проверьте интернет.") }
    }

    suspend fun setPhoneVisibility(accessToken: String?, userId: String?, visible: Boolean): String? =
        withContext(Dispatchers.IO) {
            if (accessToken.isNullOrBlank() || userId.isNullOrBlank()) return@withContext "Сессия истекла."
            try {
                val body = JSONObject().put("phone_visible", false).toString().toRequestBody(jsonType)
                val request = Request.Builder().url("$base/rest/v1/profiles?user_id=eq.$userId")
                    .addHeader("apikey", key).addHeader("Authorization", "Bearer $accessToken")
                    .addHeader("Content-Type", "application/json").addHeader("Prefer", "return=minimal").patch(body).build()
                client.newCall(request).execute().use { if (it.isSuccessful) null else "Не удалось сохранить настройку." }
            } catch (e: Exception) { "Не удалось сохранить настройку. Проверьте интернет." }
        }

    private fun failure(message: String) = UsernameAuthResult(null, null, null, null, false, message)
}