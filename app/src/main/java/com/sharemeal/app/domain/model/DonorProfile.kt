package com.sharemeal.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class DonorProfile(
    val fullName: String,
    val organizationName: String? = null,
    val category: DonorCategory,
    val address: Address,
    val verificationCategory: DonorVerificationCategory? = null,
    val verificationStatus: DonorVerificationStatus = DonorVerificationStatus.NOT_SUBMITTED,
    val verificationDocumentInfo: String? = null
)
