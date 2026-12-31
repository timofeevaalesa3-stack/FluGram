package com.flugram.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

data class PhoneAuthResult(
    val accessToken: String?,
    val userId: String?,
    val username: String?,
    val phoneVisible: Boolean,
    val message: String
)

class FluGramApi {
    private val client = OkHttpClient()
    private val base = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val key = BuildConfig.SUPABASE_ANON_KEY
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun sendPhoneOtp(
        phone: String,
        username: String?,
        createUser: Boolean
    ): String = withContext(Dispatchers.IO) {
        if (key.isBlank()) return@withContext "Не задан публичный ключ Supabase."
        if (!phone.matches(Regex("^\\+[1-9][0-9]{7,14}$"))) {
            return@withContext "Введите номер в международном формате, например +4915112345678."
        }
        if (createUser && (username.isNullOrBlank() ||
                    !username.removePrefix("@").matches(Regex("^[A-Za-z0-9_]{5,32}$")))) {
            return@withContext "Юзернейм: 5–32 символа, латинские буквы, цифры или _."
        }
        try {
            val body = JSONObject()
                .put("phone", phone)
                .put("create_user", createUser)
                .apply {
                    if (createUser && !username.isNullOrBlank()) {
                        put("data", JSONObject().put("username", username.removePrefix("@")))
                    }
                }
                .toString()
                .toRequestBody(jsonType)
            val request = Request.Builder()
                .url("$base/auth/v1/otp")
                .addHeader("apikey", key)
                .addHeader("Content-Type", "application/json")
                .post(body)
                .build()
            client.newCall(request).execute().use { response ->
                val responseText = response.body?.string().orEmpty()
                val data = runCatching { JSONObject(responseText) }.getOrNull()
                if (response.isSuccessful) "OTP_SENT"
                else data?.let(::extractErrorMessage)
                    ?: "Не удалось отправить SMS (HTTP ${response.code})."
            }
        } catch (e: IOException) {
            "Нет соединения. Проверьте интернет и попробуйте снова."
        } catch (e: Exception) {
            "Не удалось отправить код. Попробуйте снова."
        }
    }

    suspend fun verifyPhoneOtp(
        phone: String,
        code: String,
        username: String?
    ): PhoneAuthResult = withContext(Dispatchers.IO) {
        if (code.length != 6 || !code.all(Char::isDigit)) {
            return@withContext PhoneAuthResult(null, null, null, false, "Введите шестизначный код из SMS.")
        }
        try {
            val body = JSONObject()
                .put("type", "sms")
                .put("phone", phone)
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
                    return@withContext PhoneAuthResult(
                        null, null, null, false,
                        data?.let(::extractErrorMessage) ?: "Код не принят (HTTP ${response.code})."
                    )
                }
                val access = data?.optString("access_token")?.takeIf { it.isNotBlank() && it != "null" }
                val userId = data?.optJSONObject("user")?.optString("id")?.takeIf { it.isNotBlank() && it != "null" }
                if (access == null || userId == null) {
                    return@withContext PhoneAuthResult(null, null, null, false, "Supabase не вернул сессию. Попробуйте войти ещё раз.")
                }

                if (!username.isNullOrBlank()) {
                    val saveError = saveProfile(access, userId, username.removePrefix("@"))
                    if (saveError != null) {
                        return@withContext PhoneAuthResult(access, userId, username.removePrefix("@"), false,
                            "Вход выполнен, но профиль не сохранился: $saveError")
                    }
                    PhoneAuthResult(access, userId, username.removePrefix("@"), false, "Успешно")
                } else {
                    val profile = loadProfile(access, userId)
                    PhoneAuthResult(access, userId, profile?.optString("username"),
                        profile?.optBoolean("phone_visible", false) ?: false, "Успешно")
                }
            }
        } catch (e: IOException) {
            PhoneAuthResult(null, null, null, false, "Нет соединения. Проверьте интернет и попробуйте снова.")
        } catch (e: Exception) {
            PhoneAuthResult(null, null, null, false, "Не удалось проверить код. Попробуйте снова.")
        }
    }

    suspend fun setPhoneVisibility(accessToken: String?, userId: String?, visible: Boolean): String? =
        withContext(Dispatchers.IO) {
            if (accessToken.isNullOrBlank() || userId.isNullOrBlank()) {
                return@withContext "Сессия истекла. Войдите в FluGram заново."
            }
            try {
                val body = JSONObject().put("phone_visible", visible).toString().toRequestBody(jsonType)
                val request = Request.Builder()
                    .url("$base/rest/v1/profiles?user_id=eq.$userId")
                    .addHeader("apikey", key)
                    .addHeader("Authorization", "Bearer $accessToken")
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Prefer", "return=minimal")
                    .patch(body)
                    .build()
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) null
                    else {
                        val data = runCatching { JSONObject(response.body?.string().orEmpty()) }.getOrNull()
                        data?.let(::extractErrorMessage) ?: "Не удалось сохранить настройку (HTTP ${response.code})."
                    }
                }
            } catch (e: Exception) {
                "Не удалось сохранить настройку. Проверьте интернет."
            }
        }

    private fun saveProfile(accessToken: String, userId: String, username: String): String? {
        val body = JSONObject()
            .put("user_id", userId)
            .put("username", username)
            .put("phone_visible", false)
            .toString()
            .toRequestBody(jsonType)
        val request = Request.Builder()
            .url("$base/rest/v1/profiles?on_conflict=user_id")
            .addHeader("apikey", key)
            .addHeader("Authorization", "Bearer $accessToken")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "resolution=merge-duplicates,return=minimal")
            .post(body)
            .build()
        return client.newCall(request).execute().use { response ->
            if (response.isSuccessful) null
            else {
                val data = runCatching { JSONObject(response.body?.string().orEmpty()) }.getOrNull()
                data?.let(::extractErrorMessage) ?: "Ошибка сохранения профиля (HTTP ${response.code})."
            }
        }
    }

    private fun loadProfile(accessToken: String, userId: String): JSONObject? {
        val request = Request.Builder()
            .url("$base/rest/v1/profiles?select=username,phone_visible&user_id=eq.$userId")
            .addHeader("apikey", key)
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val rows = JSONArray(response.body?.string().orEmpty())
            if (rows.length() == 0) null else rows.optJSONObject(0)
        }
    }

    private fun extractErrorMessage(data: JSONObject): String {
        val fields = listOf("error_description", "msg", "message", "error")
        for (field in fields) {
            val value = data.optString(field).trim()
            if (value.isNotEmpty() && value != "null") return value
        }
        val code = data.optString("code").ifBlank { data.optString("error_code") }
        return if (code.isNotBlank() && code != "null") "Ошибка авторизации: $code"
        else "Запрос отклонён. Проверьте номер и попробуйте снова."
    }
}
