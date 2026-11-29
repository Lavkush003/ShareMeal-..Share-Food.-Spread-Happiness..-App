package com.sharemeal.app.data.admin

import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.domain.admin.AdminAccessToken
import com.sharemeal.app.domain.admin.AdminAuthorizationVerifier
import com.sharemeal.app.domain.admin.AdminPrincipal
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MockAdminAuthorizationVerifier @Inject constructor() : AdminAuthorizationVerifier {

    private val lock = Any()
    private val adminIds = mutableMapOf<String, String>()
    private val nonAdminTokens = mutableSetOf<String>()

    fun registerAdminToken(token: String, adminId: String = "mock-admin-1"): AdminAccessToken {
        require(token.isNotBlank()) { "Admin access token is required." }
        require(adminId.isNotBlank()) { "Admin id is required." }
        synchronized(lock) {
            adminIds[token] = adminId
            nonAdminTokens -= token
        }
        return AdminAccessToken(token)
    }

    fun registerNonAdminToken(token: String): AdminAccessToken {
        require(token.isNotBlank()) { "Access token is required." }
        synchronized(lock) {
            nonAdminTokens += token
            adminIds -= token
        }
        return AdminAccessToken(token)
    }

    override suspend fun verify(token: AdminAccessToken?): AppResult<AdminPrincipal> {
        val denial: AppResult<AdminPrincipal> = AppResult.Failure(
            AppError.Forbidden("Only authorized administrators can perform this action.")
        )
        if (token == null) return denial
        return synchronized(lock) {
            when (token.value) {
                in nonAdminTokens -> denial
                in adminIds -> AppResult.Success(AdminPrincipal(adminId = adminIds.getValue(token.value)))
                else -> denial
            }
        }
    }
}
