package com.sharemeal.app.data.admin

import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.domain.admin.AdminAccessToken
import com.sharemeal.app.domain.admin.AdminAuthorizationVerifier
import com.sharemeal.app.domain.admin.NgoVerificationAdminService
import com.sharemeal.app.domain.model.AccountStatus
import com.sharemeal.app.domain.model.NgoVerificationStatus
import com.sharemeal.app.domain.model.User
import com.sharemeal.app.domain.repository.UserRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MockNgoVerificationAdminService @Inject constructor(
    private val userRepository: UserRepository,
    private val adminAuthorizationVerifier: AdminAuthorizationVerifier
) : NgoVerificationAdminService {

    override suspend fun approve(adminToken: AdminAccessToken?, ngoId: String): AppResult<User> {
        val authorizationError = verify(adminToken)
        if (authorizationError != null) return AppResult.Failure(authorizationError)
        return userRepository.setNgoVerificationStatus(
            adminToken = adminToken,
            userId = ngoId,
            status = NgoVerificationStatus.VERIFIED,
            rejectionReason = null,
            accountStatus = AccountStatus.ACTIVE
        )
    }

    override suspend fun reject(
        adminToken: AdminAccessToken?,
        ngoId: String,
        reason: String
    ): AppResult<User> {
        val authorizationError = verify(adminToken)
        if (authorizationError != null) return AppResult.Failure(authorizationError)
        if (reason.isBlank()) {
            return AppResult.Failure(AppError.Validation(message = "A rejection reason is required."))
        }
        return userRepository.setNgoVerificationStatus(
            adminToken = adminToken,
            userId = ngoId,
            status = NgoVerificationStatus.REJECTED,
            rejectionReason = reason,
            accountStatus = AccountStatus.ACTIVE
        )
    }

    override suspend fun suspend(
        adminToken: AdminAccessToken?,
        ngoId: String,
        reason: String
    ): AppResult<User> {
        val authorizationError = verify(adminToken)
        if (authorizationError != null) return AppResult.Failure(authorizationError)
        if (reason.isBlank()) {
            return AppResult.Failure(AppError.Validation(message = "A suspension reason is required."))
        }
        return userRepository.setNgoVerificationStatus(
            adminToken = adminToken,
            userId = ngoId,
            status = NgoVerificationStatus.SUSPENDED,
            rejectionReason = reason,
            accountStatus = AccountStatus.SUSPENDED
        )
    }

    private suspend fun verify(adminToken: AdminAccessToken?): AppError? =
        when (val result = adminAuthorizationVerifier.verify(adminToken)) {
            is AppResult.Success -> null
            is AppResult.Failure -> result.error
        }
}
