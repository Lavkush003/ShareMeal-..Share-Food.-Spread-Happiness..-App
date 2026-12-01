package com.sharemeal.app.di

import com.sharemeal.app.BuildConfig
import com.sharemeal.app.core.config.AppConfig
import com.sharemeal.app.core.network.AuthInterceptor
import com.sharemeal.app.core.security.InMemorySessionTokenStore
import com.sharemeal.app.core.security.SecureSessionTokenStore
import com.sharemeal.app.core.security.SessionTokenStore
import com.sharemeal.app.data.api.ShareMealApi
import com.sharemeal.app.data.api.TokenAuthenticator
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideSessionTokenStore(
        appConfig: AppConfig,
        inMemory: InMemorySessionTokenStore,
        secure: SecureSessionTokenStore
    ): SessionTokenStore = if (appConfig.isMockMode) inMemory else secure

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        authInterceptor: AuthInterceptor,
        tokenAuthenticator: TokenAuthenticator
    ): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .authenticator(tokenAuthenticator)
            .apply {
                if (BuildConfig.DEBUG) {
                    addInterceptor(
                        HttpLoggingInterceptor().apply {
                            level = HttpLoggingInterceptor.Level.BASIC
                        }
                    )
                    configureUnsafeSslForDebug()
                }
            }
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

    @Provides
    @Singleton
    fun provideRetrofit(
        appConfig: AppConfig,
        json: Json,
        okHttpClient: OkHttpClient
    ): Retrofit = Retrofit.Builder()
        .baseUrl(appConfig.apiBaseUrl)
        .client(okHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides
    @Singleton
    fun provideShareMealApi(retrofit: Retrofit): ShareMealApi =
        retrofit.create(ShareMealApi::class.java)
}

internal fun OkHttpClient.Builder.configureUnsafeSslForDebug(): OkHttpClient.Builder {
    if (!BuildConfig.DEBUG) return this
    return try {
        val trustAllCerts = arrayOf<TrustManager>(
            object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
            }
        )
        val sslContext = SSLContext.getInstance("SSL")
        sslContext.init(null, trustAllCerts, SecureRandom())
        val sslSocketFactory = sslContext.socketFactory
        this.sslSocketFactory(sslSocketFactory, trustAllCerts[0] as X509TrustManager)
        this.hostnameVerifier { _, _ -> true }
    } catch (_: Exception) {
        this
    }
}
