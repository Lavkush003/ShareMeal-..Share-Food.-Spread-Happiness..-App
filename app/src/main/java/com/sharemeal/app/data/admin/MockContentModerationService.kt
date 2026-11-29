package com.sharemeal.app.data.admin

import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.data.local.MockDonationStore
import com.sharemeal.app.domain.admin.AdminAccessToken
import com.sharemeal.app.domain.admin.AdminAuthorizationVerifier
import com.sharemeal.app.domain.admin.ContentModerationService
import com.sharemeal.app.domain.model.DonationStatus
import com.sharemeal.app.domain.model.FoodDonation
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MockContentModerationService @Inject constructor(
    private val store: MockDonationStore,
    private val adminAuthorizationVerifier: AdminAuthorizationVerifier
) : ContentModerationService {

    override suspend fun placeSafetyHold(
        adminToken: AdminAccessToken?,
        donationId: String
    ): AppResult<FoodDonation> {
        val authorizationError = verify(adminToken)
        if (authorizationError != null) return AppResult.Failure(authorizationError)
        return runCatching { store.setSafetyHold(donationId, onHold = true) }
            .fold(
                onSuccess = { AppResult.Success(it) },
                onFailure = { AppResult.Failure(AppError.NotFound("Donation listing not found.")) }
            )
    }

    override suspend fun releaseSafetyHold(
        adminToken: AdminAccessToken?,
        donationId: String,
        restoreStatus: DonationStatus
    ): AppResult<FoodDonation> {
        val authorizationError = verify(adminToken)
        if (authorizationError != null) return AppResult.Failure(authorizationError)
        return runCatching { store.setSafetyHold(donationId, false, restoreStatus) }
            .fold(
                onSuccess = { AppResult.Success(it) },
                onFailure = { AppResult.Failure(AppError.NotFound("Donation listing not found.")) }
            )
    }

    private suspend fun verify(adminToken: AdminAccessToken?): AppError? =
        when (val result = adminAuthorizationVerifier.verify(adminToken)) {
            is AppResult.Success -> null
            is AppResult.Failure -> result.error
        }
}
