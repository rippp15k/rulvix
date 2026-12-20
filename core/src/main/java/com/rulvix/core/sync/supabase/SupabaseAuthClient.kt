package com.rulvix.core.sync.supabase

import com.rulvix.core.BuildConfig
import com.rulvix.core.network.DohDns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class SupabaseAuthClient(
    private val supabaseUrl: String = BuildConfig.SUPABASE_URL.trimEnd('/'),
    private val anonKey: String = BuildConfig.SUPABASE_ANON_KEY,
    private val httpClient: OkHttpClient = DohDns.createOkHttpClient()
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    @Volatile
    var serverClockSkewMs: Long = 0L
        private set

    suspend fun signInWithGoogleIdToken(idToken: String, nonce: String? = null): Result<SupabaseSession> = withContext(Dispatchers.IO) {
        try {
            val reqBody = SupabaseIdTokenRequest(
                provider = "google",
                idToken = idToken,
                nonce = nonce
            )
            val request = Request.Builder()
                .url("$supabaseUrl/auth/v1/token?grant_type=id_token")
                .header("apikey", anonKey)
                .header("Content-Type", "application/json")
                .post(json.encodeToString(reqBody).toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                updateClockSkew(response.header("Date"))
                if (!response.isSuccessful) {
                    val err = response.body?.string() ?: ""
                    return@withContext Result.failure(IOException("Google Sign-In failed [HTTP ${response.code}]: $err"))
                }
                val raw = response.body?.string() ?: ""
                val tokenResp = json.decodeFromString<SupabaseAuthTokenResponse>(raw)
                val session = mapToSession(tokenResp)
                Result.success(session)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * E-mail + password sign-in/sign-up against Supabase Auth.
     * Returns [Result.failure] with an [IllegalStateException] whose message is already user-friendly
     * for the common cases (wrong password, account exists, e-mail confirmation required).
     */
    suspend fun signInWithPassword(email: String, password: String): Result<SupabaseSession> =
        passwordRequest("$supabaseUrl/auth/v1/token?grant_type=password", email, password, isSignUp = false)

    suspend fun signUpWithPassword(email: String, password: String): Result<SupabaseSession> =
        passwordRequest("$supabaseUrl/auth/v1/signup", email, password, isSignUp = true)

    private suspend fun passwordRequest(
        url: String,
        email: String,
        password: String,
        isSignUp: Boolean,
    ): Result<SupabaseSession> = withContext(Dispatchers.IO) {
        try {
            val body = kotlinx.serialization.json.buildJsonObject {
                put("email", kotlinx.serialization.json.JsonPrimitive(email))
                put("password", kotlinx.serialization.json.JsonPrimitive(password))
            }.toString()
            val request = Request.Builder()
                .url(url)
                .header("apikey", anonKey)
                .header("Content-Type", "application/json")
                .post(body.toRequestBody(jsonMediaType))
                .build()
            httpClient.newCall(request).execute().use { response ->
                updateClockSkew(response.header("Date"))
                val raw = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    val lower = raw.lowercase(Locale.ROOT)
                    val message = when {
                        lower.contains("already registered") || lower.contains("user_already_exists") ->
                            "This email already has an account. Sign in instead."
                        lower.contains("invalid login") || lower.contains("invalid_credentials") ->
                            "Incorrect email or password."
                        lower.contains("email not confirmed") || lower.contains("email_not_confirmed") ->
                            "Email confirmation is still ON in Supabase. Turn off Confirm email in Authentication > Providers > Email."
                        lower.contains("weak_password") || lower.contains("at least") ->
                            "Password is too weak. Use at least 6 characters."
                        lower.contains("rate limit") || response.code == 429 ->
                            "Too many attempts. Wait a minute and try again."
                        else -> "Sign in failed [HTTP ${response.code}]"
                    }
                    return@withContext Result.failure(IllegalStateException(message))
                }
                val parsed = json.parseToJsonElement(raw)
                val hasToken = (parsed as? kotlinx.serialization.json.JsonObject)?.containsKey("access_token") == true
                if (!hasToken) {
                    // Sign-up succeeded but Supabase wants the e-mail confirmed first, so no session came back.
                    return@withContext Result.failure(
                        IllegalStateException(
                            if (isSignUp) "Email confirmation is ON in Supabase. Turn off Confirm email in Authentication > Providers > Email, then try again."
                            else "Sign in failed."
                        )
                    )
                }
                val tokenResp = json.decodeFromString<SupabaseAuthTokenResponse>(raw)
                Result.success(mapToSession(tokenResp))
            }
        } catch (e: IOException) {
            Result.failure(IOException("No connection. Check your internet and try again.", e))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun refreshSession(refreshToken: String): Result<SupabaseSession> = withContext(Dispatchers.IO) {
        try {
            val reqBody = SupabaseRefreshTokenRequest(refreshToken = refreshToken)
            val request = Request.Builder()
                .url("$supabaseUrl/auth/v1/token?grant_type=refresh_token")
                .header("apikey", anonKey)
                .header("Content-Type", "application/json")
                .post(json.encodeToString(reqBody).toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                updateClockSkew(response.header("Date"))
                if (!response.isSuccessful) {
                    val err = response.body?.string() ?: ""
                    return@withContext Result.failure(IOException("Session refresh failed [HTTP ${response.code}]: $err"))
                }
                val raw = response.body?.string() ?: ""
                val tokenResp = json.decodeFromString<SupabaseAuthTokenResponse>(raw)
                val session = mapToSession(tokenResp)
                Result.success(session)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signOut(accessToken: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("$supabaseUrl/auth/v1/logout")
                .header("apikey", anonKey)
                .header("Authorization", "Bearer $accessToken")
                .post("{}".toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                updateClockSkew(response.header("Date"))
                if (!response.isSuccessful && response.code != 401 && response.code != 404) {
                    val err = response.body?.string() ?: ""
                    return@withContext Result.failure(IOException("Sign out failed [HTTP ${response.code}]: $err"))
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun mapToSession(resp: SupabaseAuthTokenResponse): SupabaseSession {
        val user = resp.user
        val meta = user?.userMetadata
        val displayName = meta?.get("full_name")?.jsonPrimitive?.content
            ?: meta?.get("name")?.jsonPrimitive?.content
            ?: user?.email?.substringBefore("@")
        val avatarUrl = meta?.get("avatar_url")?.jsonPrimitive?.content
            ?: meta?.get("picture")?.jsonPrimitive?.content
        val now = System.currentTimeMillis()
        val expiresAtMs = now + (resp.expiresIn * 1000L)

        return SupabaseSession(
            accessToken = resp.accessToken,
            refreshToken = resp.refreshToken,
            expiresIn = resp.expiresIn,
            expiresAtMs = expiresAtMs,
            userId = user?.id ?: "",
            email = user?.email,
            displayName = displayName,
            avatarUrl = avatarUrl
        )
    }

    private fun updateClockSkew(dateHeader: String?) {
        if (dateHeader.isNullOrBlank()) return
        try {
            val serverZdt = ZonedDateTime.parse(dateHeader, DateTimeFormatter.RFC_1123_DATE_TIME)
            val serverMillis = serverZdt.toInstant().toEpochMilli()
            serverClockSkewMs = serverMillis - System.currentTimeMillis()
        } catch (_: Exception) {
            // Ignore clock skew parse failure, fallback to 0
        }
    }
}
