package com.sharemeal.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class DonorVerificationStatus {
    NOT_SUBMITTED,
    PENDING,
    UNDER_REVIEW,
    VERIFIED,
    REJECTED,
    SUSPENDED
}
