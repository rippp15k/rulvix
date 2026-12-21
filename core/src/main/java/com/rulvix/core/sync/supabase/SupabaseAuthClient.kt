package com.rulvix.core.sync.supabase

import com.rulvix.core.BuildConfig
import com.rulvix.core.network.DohDns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What the account has switched on, read from the Supabase user record. */
data class SupabaseSecurityInfo(
    val verifiedTotpFactorId: String?,
    val emailTwoFactor: Boolean,
) {
    val needsSecondStep: Boolean get() = verifiedTotpFactorId != null || emailTwoFactor
}

/** Result of starting an authenticator-app enrollment. */
data class SupabaseTotpEnrollment(val factorId: String, val secret: String, val uri: String)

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

    // ---------------------------------------------------------------------------------------------
    // E-mail codes, password reset, security (2FA)
    // ---------------------------------------------------------------------------------------------

    /** Sends a 6-digit sign-in code to an existing account (used as the e-mail second step). */
    suspend fun sendEmailCode(email: String): Result<Unit> =
        call("POST", "/auth/v1/otp", buildJsonObject { put("email", email); put("create_user", false) }.toString(), null)
            .map { }

    /** Sends a 6-digit password-reset code. Needs working SMTP in Supabase. */
    suspend fun sendRecoveryCode(email: String): Result<Unit> =
        call("POST", "/auth/v1/recover", buildJsonObject { put("email", email) }.toString(), null)
            .map { }

    /** Verifies an e-mail code. [type] is "email" for sign-in codes and "recovery" for reset codes. */
    suspend fun verifyEmailCode(email: String, code: String, type: String): Result<SupabaseSession> =
        call(
            "POST", "/auth/v1/verify",
            buildJsonObject { put("type", type); put("email", email); put("token", code.trim()) }.toString(),
            null,
        ).mapCatching { mapToSession(json.decodeFromString<SupabaseAuthTokenResponse>(it.toString())) }

    suspend fun updatePassword(accessToken: String, newPassword: String): Result<Unit> =
        call("PUT", "/auth/v1/user", buildJsonObject { put("password", newPassword) }.toString(), accessToken)
            .map { }

    /** Stores the "e-mail code as second step" switch in the user's metadata. */
    suspend fun setEmailTwoFactor(accessToken: String, enabled: Boolean): Result<Unit> =
        call(
            "PUT", "/auth/v1/user",
            buildJsonObject { put("data", buildJsonObject { put("email_2fa", enabled) }) }.toString(),
            accessToken,
        ).map { }

    suspend fun getSecurityInfo(accessToken: String): Result<SupabaseSecurityInfo> =
        call("GET", "/auth/v1/user", null, accessToken).map { obj ->
            val factors = obj["factors"] as? JsonArray
            val totpId = factors
                ?.mapNotNull { it as? JsonObject }
                ?.firstOrNull {
                    it["factor_type"]?.jsonPrimitive?.content == "totp" &&
                        it["status"]?.jsonPrimitive?.content == "verified"
                }
                ?.get("id")?.jsonPrimitive?.content
            val meta = obj["user_metadata"] as? JsonObject
            val email2fa = meta?.get("email_2fa")?.jsonPrimitive?.booleanOrNull == true
            SupabaseSecurityInfo(totpId, email2fa)
        }

    suspend fun enrollTotp(accessToken: String): Result<SupabaseTotpEnrollment> =
        call(
            "POST", "/auth/v1/factors",
            buildJsonObject {
                put("factor_type", "totp")
                put("friendly_name", "Rulvix-" + (System.currentTimeMillis() / 1000L))
                put("issuer", "Rulvix")
            }.toString(),
            accessToken,
        ).mapCatching { obj ->
            val totp = obj["totp"] as? JsonObject ?: throw IllegalStateException("Authenticator setup failed.")
            SupabaseTotpEnrollment(
                factorId = obj["id"]?.jsonPrimitive?.content ?: throw IllegalStateException("Authenticator setup failed."),
                secret = totp["secret"]?.jsonPrimitive?.content ?: "",
                uri = totp["uri"]?.jsonPrimitive?.content ?: "",
            )
        }

    /** Challenge + verify in one go. On success returns the upgraded (AAL2) session. */
    suspend fun verifyTotp(accessToken: String, factorId: String, code: String): Result<SupabaseSession> {
        val challenge = call("POST", "/auth/v1/factors/$factorId/challenge", "{}", accessToken)
            .getOrElse { return Result.failure(it) }
        val challengeId = challenge["id"]?.jsonPrimitive?.content
            ?: return Result.failure(IllegalStateException("Could not start the check. Try again."))
        return call(
            "POST", "/auth/v1/factors/$factorId/verify",
            buildJsonObject { put("challenge_id", challengeId); put("code", code.trim()) }.toString(),
            accessToken,
        ).mapCatching { mapToSession(json.decodeFromString<SupabaseAuthTokenResponse>(it.toString())) }
    }

    suspend fun unenrollFactor(accessToken: String, factorId: String): Result<Unit> =
        call("DELETE", "/auth/v1/factors/$factorId", null, accessToken).map { }

    private suspend fun call(
        method: String,
        path: String,
        bodyJson: String?,
        accessToken: String?,
    ): Result<JsonObject> = withContext(Dispatchers.IO) {
        try {
            val builder = Request.Builder()
                .url(supabaseUrl + path)
                .header("apikey", anonKey)
                .header("Content-Type", "application/json")
            if (accessToken != null) builder.header("Authorization", "Bearer $accessToken")
            val body = bodyJson?.toRequestBody(jsonMediaType)
            when (method) {
                "GET" -> builder.get()
                "POST" -> builder.post(body ?: "{}".toRequestBody(jsonMediaType))
                "PUT" -> builder.put(body ?: "{}".toRequestBody(jsonMediaType))
                else -> builder.delete(body)
            }
            httpClient.newCall(builder.build()).execute().use { response ->
                updateClockSkew(response.header("Date"))
                val raw = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException(friendlyError(response.code, raw)))
                }
                val parsed = if (raw.isBlank()) JsonObject(emptyMap()) else json.parseToJsonElement(raw) as? JsonObject
                Result.success(parsed ?: JsonObject(emptyMap()))
            }
        } catch (e: IOException) {
            Result.failure(IOException("No connection. Check your internet and try again.", e))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun friendlyError(code: Int, raw: String): String {
        val obj = try { json.parseToJsonElement(raw) as? JsonObject } catch (_: Exception) { null }
        val msg = obj?.get("msg")?.jsonPrimitive?.content
            ?: obj?.get("message")?.jsonPrimitive?.content
            ?: obj?.get("error_description")?.jsonPrimitive?.content
            ?: ""
        val l = (msg + " " + raw).lowercase(Locale.ROOT)
        return when {
            l.contains("expired") || l.contains("otp_expired") -> "That code expired. Request a new one."
            l.contains("invalid") && (l.contains("token") || l.contains("code") || l.contains("totp")) -> "Wrong code. Try again."
            l.contains("rate limit") || code == 429 -> "Too many requests. Wait a minute and try again."
            l.contains("error sending") || l.contains("smtp") -> "The email could not be sent. Check the SMTP settings in Supabase (see docs/EMAIL_SETUP.md)."
            l.contains("signups not allowed") || l.contains("user not found") -> "No account with that email."
            l.contains("same password") -> "Pick a different password than the old one."
            l.contains("weak") || l.contains("at least") -> "Password is too weak. Use at least 6 characters."
            l.contains("aal2") -> "Verify your authenticator code first."
            msg.isNotBlank() -> msg
            else -> "Request failed [HTTP $code]"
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
