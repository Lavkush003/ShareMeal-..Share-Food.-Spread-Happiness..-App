package com.sharemeal.app.domain.admin

import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.domain.model.DonationStatus
import com.sharemeal.app.domain.model.FoodDonation

interface ContentModerationService {
    suspend fun placeSafetyHold(
        adminToken: AdminAccessToken?,
        donationId: String
    ): AppResult<FoodDonation>

    suspend fun releaseSafetyHold(
        adminToken: AdminAccessToken?,
        donationId: String,
        restoreStatus: DonationStatus = DonationStatus.PUBLISHED
    ): AppResult<FoodDonation>
}
