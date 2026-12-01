package com.sharemeal.app.data.api

import com.sharemeal.app.BuildConfig
import com.sharemeal.app.core.config.AppConfig
import com.sharemeal.app.core.session.SessionManager
import com.sharemeal.app.core.security.SessionTokenStore
import com.sharemeal.app.di.configureUnsafeSslForDebug
import com.sharemeal.app.domain.model.AuthSession
import com.sharemeal.app.domain.model.UserRole
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Authenticator
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import java.util.Locale
import java.util.concurrent.TimeUnit

@Singleton
class TokenAuthenticator @Inject constructor(
    private val tokenStore: SessionTokenStore,
    private val sessionManager: SessionManager,
    private val appConfig: AppConfig,
    private val json: Json
) : Authenticator {

    private val refreshClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .apply {
            if (BuildConfig.DEBUG) {
                configureUnsafeSslForDebug()
            }
        }
        .build()

    private val refreshLock = Any()

    override fun authenticate(route: Route?, response: Response): Request? = synchronized(refreshLock) {
        authenticateOnce(response)
    }

    private fun authenticateOnce(response: Response): Request? {
        if (response.code != 401) return null
        if (response.request.url.encodedPath.endsWith("auth/refresh")) {
            clearSession()
            return null
        }
        if (response.priorResponse?.header("Authorization") != null) {
            clearSession()
            return null
        }

        val refreshToken = tokenStore.currentRefreshToken()
        if (refreshToken.isNullOrBlank()) {
            clearSession()
            return null
        }

        val body = buildJsonObject { put("refreshToken", refreshToken) }.toString()
        val request = Request.Builder()
            .url(refreshUrl())
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val refreshed = try {
            refreshClient.newCall(request).execute().use { refreshResponse ->
                if (!refreshResponse.isSuccessful) {
                    clearSession()
                    return null
                }
                val raw = refreshResponse.body.string()
                if (raw.isBlank()) {
                    clearSession()
                    return null
                }
                json.decodeFromString<ApiAuthResponse>(raw)
            }
        } catch (_: Exception) {
            clearSession()
            return null
        }

        val accessToken = refreshed.tokens.accessToken
        val nextRefreshToken = refreshed.tokens.refreshToken
        if (accessToken.isBlank() || nextRefreshToken.isBlank()) {
            clearSession()
            return null
        }

        val role = runCatching {
            UserRole.valueOf(refreshed.user.role.trim().uppercase(Locale.US))
        }.getOrDefault(UserRole.DONOR)
        val session = AuthSession(userId = refreshed.user.id, role = role)

        val persisted = runCatching {
            runBlocking { sessionManager.persistRemoteSession(session, true, accessToken, nextRefreshToken) }
        }.isSuccess
        if (!persisted) {
            clearSession()
            return null
        }

        return response.request.newBuilder()
            .header("Authorization", "Bearer $accessToken")
            .build()
    }

    private fun refreshUrl(): String = if (appConfig.apiBaseUrl.endsWith("/")) {
        "${appConfig.apiBaseUrl}auth/refresh"
    } else {
        "${appConfig.apiBaseUrl}/auth/refresh"
    }

    private fun clearSession() {
        runCatching { runBlocking { sessionManager.clearSession() } }
    }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json".toMediaType()
    }
}
