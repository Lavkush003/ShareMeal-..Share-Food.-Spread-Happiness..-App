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
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Singleton
class ApiAuthenticationRepository @Inject constructor(
    private val api: ShareMealApi,
    private val sessionManager: SessionManager,
    private val dao: ShareMealDao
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
        is AppResult.Failure -> AppResult.Failure(result.error)
    }

    override suspend fun registerDonor(
        request: DonorRegistrationRequest
    ): AppResult<AuthSession> = when (
        val result = executeApi { api.register(ApiMappers.toRegisterDonorBody(request)) }
    ) {
        is AppResult.Success -> AppResult.Success(persist(result.data, rememberSession = true))
        is AppResult.Failure -> AppResult.Failure(result.error)
    }

    override suspend fun registerNgo(
        request: NgoRegistrationRequest
    ): AppResult<AuthSession> = when (
        val result = executeApi { api.register(ApiMappers.toRegisterNgoBody(request)) }
    ) {
        is AppResult.Success -> AppResult.Success(persist(result.data, rememberSession = true))
        is AppResult.Failure -> AppResult.Failure(result.error)
    }

    override suspend fun requestPasswordReset(email: String): AppResult<PasswordResetResult> {
        val body = buildJsonObject { put("email", email) }
        return when (val result = executeApi { api.forgotPassword(body) }) {
            is AppResult.Success -> AppResult.Success(PasswordResetResult.BACKEND_REQUIRED)
            is AppResult.Failure -> {
                val error = result.error
                if (error is AppError.Unknown && isUnavailable(error)) {
                    AppResult.Success(PasswordResetResult.BACKEND_REQUIRED)
                } else {
                    AppResult.Failure(error)
                }
            }
        }
    }

    override suspend fun logout(): AppResult<Unit> {
        executeApi { api.logout(buildJsonObject { }) }
        dao.clearCachedData()
        sessionManager.clearSession()
        return AppResult.Success(Unit)
    }

    private suspend fun persist(response: ApiAuthResponse, rememberSession: Boolean): AuthSession {
        val user = ApiMappers.toUser(response.user)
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
