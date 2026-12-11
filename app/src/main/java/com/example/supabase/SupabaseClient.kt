package com.example.supabase

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object SupabaseConfig {
    private const val URL_PLACEHOLDER = "SUPABASE_URL_DEFAULT_VALUE"
    private const val KEY_PLACEHOLDER = "SUPABASE_ANON_KEY_DEFAULT_VALUE"
    private val PRIVATE_HOST_REGEX = Regex(
        "^(localhost|127\\..*|10\\..*|192\\.168\\..*|169\\.254\\..*|172\\.(1[6-9]|2[0-9]|3[0-1])\\..*|.*\\.local)$"
    )

    val url: String
        get() {
            val raw = BuildConfig.SUPABASE_URL.trim()
            val parsed = raw.toHttpUrlOrNull() ?: return raw.trimEnd('/')
            val portSuffix = if (parsed.port != 443 && parsed.port != 80) ":${parsed.port}" else ""
            return "${parsed.scheme}://${parsed.host}$portSuffix"
        }

    val anonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY.trim()

    fun isConfigured(): Boolean {
        val u = url
        val k = anonKey
        if (u.isBlank() || k.isBlank() || u.contains(URL_PLACEHOLDER) || k.contains(KEY_PLACEHOLDER)) {
            return false
        }
        val parsed = u.toHttpUrlOrNull() ?: return false
        if (!parsed.isHttps) return false
        val host = parsed.host.lowercase()
        if (!host.contains(".") || PRIVATE_HOST_REGEX.matches(host)) return false
        return true
    }
}

data class SupabaseSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val email: String,
    val emailVerified: Boolean,
    val expiresAtEpochSec: Long
)

object SupabaseSessionManager {
    private const val TAG = "SupabaseAuth"
    private const val PREFS_NAME = "supabase_session_prefs"
    private const val KEY_ACCESS = "access_token"
    private const val KEY_REFRESH = "refresh_token"
    private const val KEY_UID = "user_id"
    private const val KEY_EMAIL = "email"
    private const val KEY_VERIFIED = "email_verified"
    private const val KEY_EXPIRES_AT = "expires_at"

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var cachedSession: SupabaseSession? = null

    private val _sessionFlow = MutableStateFlow<SupabaseSession?>(null)
    val sessionFlow: StateFlow<SupabaseSession?> = _sessionFlow.asStateFlow()

    fun getSession(context: Context): SupabaseSession? {
        cachedSession?.let {
            if (_sessionFlow.value == null) _sessionFlow.value = it
            return it
        }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val access = prefs.getString(KEY_ACCESS, null) ?: return null
        val refresh = prefs.getString(KEY_REFRESH, null) ?: return null
        val uid = prefs.getString(KEY_UID, null) ?: return null
        val email = prefs.getString(KEY_EMAIL, "").orEmpty()
        val verified = prefs.getBoolean(KEY_VERIFIED, false)
        val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
        return SupabaseSession(access, refresh, uid, email, verified, expiresAt).also {
            cachedSession = it
            _sessionFlow.value = it
        }
    }

    fun hasSession(context: Context): Boolean = getSession(context) != null

    fun currentUserId(context: Context): String? = getSession(context)?.userId

    fun isCurrentUserAdmin(context: Context, adminEmail: String): Boolean {
        val s = getSession(context) ?: return false
        return s.email.equals(adminEmail, ignoreCase = true) && s.emailVerified
    }

    private fun saveSession(context: Context, session: SupabaseSession) {
        cachedSession = session
        _sessionFlow.value = session
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_ACCESS, session.accessToken)
            .putString(KEY_REFRESH, session.refreshToken)
            .putString(KEY_UID, session.userId)
            .putString(KEY_EMAIL, session.email)
            .putBoolean(KEY_VERIFIED, session.emailVerified)
            .putLong(KEY_EXPIRES_AT, session.expiresAtEpochSec)
            .apply()
    }

    fun clearSession(context: Context) {
        cachedSession = null
        _sessionFlow.value = null
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
    }

    suspend fun signInWithGoogleIdToken(context: Context, googleIdToken: String): Result<SupabaseSession> {
        if (!SupabaseConfig.isConfigured()) {
            return Result.failure(IllegalStateException("Supabase URL or Anon Key is not configured."))
        }
        return withContext(Dispatchers.IO) {
            try {
                val baseUrl = SupabaseConfig.url.toHttpUrlOrNull()
                    ?: return@withContext Result.failure(IllegalArgumentException("Invalid Supabase URL"))
                val endpoint = baseUrl.newBuilder()
                    .addPathSegments("auth/v1/token")
                    .addQueryParameter("grant_type", "id_token")
                    .build()

                val payload = JSONObject()
                    .put("provider", "google")
                    .put("id_token", googleIdToken)
                    .toString()

                val req = Request.Builder()
                    .url(endpoint)
                    .post(payload.toRequestBody(jsonMediaType))
                    .header("apikey", SupabaseConfig.anonKey)
                    .header("Content-Type", "application/json")
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val msg = parseSupabaseError(bodyStr, "Supabase Google sign-in failed (${resp.code}).")
                        return@withContext Result.failure(IllegalStateException(msg))
                    }
                    val session = parseAuthResponse(bodyStr)
                    saveSession(context, session)
                    Result.success(session)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Supabase ID token exchange failed", e)
                Result.failure(e)
            }
        }
    }

    suspend fun getValidAccessToken(context: Context): String? {
        val current = getSession(context) ?: return null
        val nowSec = System.currentTimeMillis() / 1000L
        if (current.expiresAtEpochSec > nowSec + 45L) {
            return current.accessToken
        }
        return refreshSession(context, current.refreshToken).getOrNull()?.accessToken
    }

    suspend fun refreshSession(context: Context, refreshToken: String): Result<SupabaseSession> {
        if (!SupabaseConfig.isConfigured()) {
            return Result.failure(IllegalStateException("Supabase not configured."))
        }
        return withContext(Dispatchers.IO) {
            try {
                val baseUrl = SupabaseConfig.url.toHttpUrlOrNull()
                    ?: return@withContext Result.failure(IllegalArgumentException("Invalid Supabase URL"))
                val endpoint = baseUrl.newBuilder()
                    .addPathSegments("auth/v1/token")
                    .addQueryParameter("grant_type", "refresh_token")
                    .build()

                val payload = JSONObject()
                    .put("refresh_token", refreshToken)
                    .toString()

                val req = Request.Builder()
                    .url(endpoint)
                    .post(payload.toRequestBody(jsonMediaType))
                    .header("apikey", SupabaseConfig.anonKey)
                    .header("Content-Type", "application/json")
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        clearSession(context)
                        return@withContext Result.failure(IllegalStateException(parseSupabaseError(bodyStr, "Session expired")))
                    }
                    val session = parseAuthResponse(bodyStr)
                    saveSession(context, session)
                    Result.success(session)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Supabase refresh failed", e)
                Result.failure(e)
            }
        }
    }

    suspend fun signOutRemote(context: Context) {
        val token = getSession(context)?.accessToken
        clearSession(context)
        if (token.isNullOrBlank() || !SupabaseConfig.isConfigured()) return
        withContext(Dispatchers.IO) {
            try {
                val baseUrl = SupabaseConfig.url.toHttpUrlOrNull() ?: return@withContext
                val endpoint = baseUrl.newBuilder().addPathSegments("auth/v1/logout").build()
                val req = Request.Builder()
                    .url(endpoint)
                    .post("{}".toRequestBody(jsonMediaType))
                    .header("apikey", SupabaseConfig.anonKey)
                    .header("Authorization", "Bearer $token")
                    .build()
                httpClient.newCall(req).execute().close()
            } catch (_: Exception) {
            }
        }
    }

    private fun parseAuthResponse(bodyStr: String): SupabaseSession {
        val root = JSONObject(bodyStr)
        val access = root.getString("access_token")
        val refresh = root.getString("refresh_token")
        val expiresIn = root.optLong("expires_in", 3600L)
        val userObj = root.getJSONObject("user")
        val uid = userObj.getString("id")
        val email = userObj.optString("email", "")
        val meta = userObj.optJSONObject("user_metadata")
        val confirmedAt = userObj.optString("email_confirmed_at", "")
        val verified = (meta?.optBoolean("email_verified", false) == true) || confirmedAt.isNotBlank()
        val expiresAt = (System.currentTimeMillis() / 1000L) + expiresIn
        return SupabaseSession(
            accessToken = access,
            refreshToken = refresh,
            userId = uid,
            email = email,
            emailVerified = verified,
            expiresAtEpochSec = expiresAt
        )
    }

    fun parseSupabaseError(bodyStr: String, fallback: String): String {
        return try {
            val json = JSONObject(bodyStr)
            json.optString("msg").takeIf { it.isNotBlank() }
                ?: json.optString("message").takeIf { it.isNotBlank() }
                ?: json.optString("error_description").takeIf { it.isNotBlank() }
                ?: json.optString("error").takeIf { it.isNotBlank() }
                ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }

    fun buildRestUrl(table: String, configure: HttpUrl.Builder.() -> Unit = {}): HttpUrl {
        val base = SupabaseConfig.url.toHttpUrlOrNull()
            ?: throw IllegalStateException("Supabase URL is invalid")
        return base.newBuilder()
            .addPathSegments("rest/v1/$table")
            .apply(configure)
            .build()
    }
}
