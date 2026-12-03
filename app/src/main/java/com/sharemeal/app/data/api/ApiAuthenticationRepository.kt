package com.sharemeal.app.data.api

import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.core.session.SessionManager
import com.sharemeal.app.data.local.database.ShareMealDao
import com.sharemeal.app.domain.model.AuthSession
import com.sharemeal.app.domain.model.DonorRegistrationRequest
import com.sharemeal.app.domain.model.NgoRegistrationRequest
import com.sharemeal.app.domain.model.PasswordResetResult
import com.sharemeal.app.domain.repository.AuthenticationRepository
import com.sharemeal.app.data.auth.MockAuthenticationRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Singleton
class ApiAuthenticationRepository @Inject constructor(
    private val api: ShareMealApi,
    private val sessionManager: SessionManager,
    private val dao: ShareMealDao,
    private val mockAuthRepository: MockAuthenticationRepository
) : AuthenticationRepository {

    override val session: StateFlow<AuthSession?> = sessionManager.session
    override val isSessionRestored: StateFlow<Boolean> = sessionManager.isSessionRestored

    override suspend fun restoreSession(): AppResult<AuthSession?> {
        val restored = sessionManager.restoreSession() ?: return AppResult.Success(null)
        return when (val result = executeApi { api.getMe() }) {
            is AppResult.Success -> AppResult.Success(
                AuthSession(
                    userId = result.data.user.id,
                    role = ApiMappers.toUser(result.data.user).role
                )
            )

            is AppResult.Failure -> when (result.error) {
                is AppError.Unauthorized -> {
                    sessionManager.clearSession()
                    AppResult.Success(null)
                }

                is AppError.Network -> mockAuthRepository.restoreSession()
                else -> AppResult.Success(restored)
            }
        }
    }

    override suspend fun login(
        email: String,
        password: String,
        rememberSession: Boolean
    ): AppResult<AuthSession> = when (
        val result = executeApi {
            api.login(ApiMappers.toLoginBody(email, password, rememberSession))
        }
    ) {
        is AppResult.Success -> AppResult.Success(persist(result.data, rememberSession))
        is AppResult.Failure -> result.error.onNetworkFailure {
            mockAuthRepository.login(email, password, rememberSession)
        }
    }

    override suspend fun registerDonor(
        request: DonorRegistrationRequest
    ): AppResult<AuthSession> = when (
        val result = executeApi { api.register(ApiMappers.toRegisterDonorBody(request)) }
    ) {
        is AppResult.Success -> AppResult.Success(persist(result.data, rememberSession = true))
        is AppResult.Failure -> result.error.onNetworkFailure {
            mockAuthRepository.registerDonor(request)
        }
    }

    override suspend fun registerNgo(
        request: NgoRegistrationRequest
    ): AppResult<AuthSession> = when (
        val result = executeApi { api.register(ApiMappers.toRegisterNgoBody(request)) }
    ) {
        is AppResult.Success -> AppResult.Success(persist(result.data, rememberSession = true))
        is AppResult.Failure -> result.error.onNetworkFailure {
            mockAuthRepository.registerNgo(request)
        }
    }

    override suspend fun requestPasswordReset(email: String): AppResult<PasswordResetResult> {
        val body = buildJsonObject { put("email", email) }
        return when (val result = executeApi { api.forgotPassword(body) }) {
            is AppResult.Success -> AppResult.Success(PasswordResetResult.BACKEND_REQUIRED)
            is AppResult.Failure -> {
                when (val error = result.error) {
                    is AppError.Network -> mockAuthRepository.requestPasswordReset(email)
                    is AppError.Unknown -> if (isUnavailable(error)) {
                        AppResult.Success(PasswordResetResult.BACKEND_REQUIRED)
                    } else {
                        AppResult.Failure(error)
                    }
                    else -> AppResult.Failure(error)
                }
            }
        }
    }

    override suspend fun logout(): AppResult<Unit> {
        runCatching { dao.clearCachedData() }
        runCatching { sessionManager.clearSession() }
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { api.logout(buildJsonObject { }) }
        }
        return AppResult.Success(Unit)
    }

    private suspend fun persist(response: ApiAuthResponse, rememberSession: Boolean): AuthSession {
        val user = ApiMappers.toUser(response.user)
        runCatching { dao.cacheUser(user) }
        val session = AuthSession(userId = user.id, role = user.role)
        sessionManager.persistRemoteSession(
            session = session,
            rememberSession = rememberSession,
            accessToken = response.tokens.accessToken,
            refreshToken = response.tokens.refreshToken
        )
        return session
    }
}
