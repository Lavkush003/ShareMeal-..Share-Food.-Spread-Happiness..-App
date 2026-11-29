package com.sharemeal.app.core.security

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Singleton
class SecureSessionTokenStore @Inject constructor(
    @ApplicationContext context: Context
) : SessionTokenStore {

    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val preferences = EncryptedSharedPreferences.create(
        context,
        PREFERENCES_NAME,
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    private val _accessToken = MutableStateFlow(preferences.getString(ACCESS_TOKEN_KEY, null))
    override val accessToken: StateFlow<String?> = _accessToken.asStateFlow()

    @Volatile
    private var refreshToken: String? = preferences.getString(REFRESH_TOKEN_KEY, null)

    override fun update(accessToken: String?, refreshToken: String?) {
        preferences.edit()
            .apply {
                if (accessToken.isNullOrBlank()) {
                    remove(ACCESS_TOKEN_KEY)
                } else {
                    putString(ACCESS_TOKEN_KEY, accessToken)
                }
                if (refreshToken.isNullOrBlank()) {
                    remove(REFRESH_TOKEN_KEY)
                } else {
                    putString(REFRESH_TOKEN_KEY, refreshToken)
                }
            }
            .apply()
        this.refreshToken = refreshToken
        _accessToken.value = accessToken
    }

    override fun currentAccessToken(): String? = _accessToken.value

    override fun currentRefreshToken(): String? = refreshToken

    override fun clear() {
        preferences.edit()
            .remove(ACCESS_TOKEN_KEY)
            .remove(REFRESH_TOKEN_KEY)
            .apply()
        refreshToken = null
        _accessToken.value = null
    }

    private companion object {
        const val PREFERENCES_NAME = "sharemeal_secure_session"
        const val ACCESS_TOKEN_KEY = "access_token"
        const val REFRESH_TOKEN_KEY = "refresh_token"
    }
}
