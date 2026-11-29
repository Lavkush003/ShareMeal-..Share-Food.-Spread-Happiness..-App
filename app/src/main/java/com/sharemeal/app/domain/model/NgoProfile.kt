package com.sharemeal.app.domain.model

import com.sharemeal.app.core.media.ImageReference
import kotlinx.serialization.Serializable

@Serializable
data class NgoProfile(
    val ngoName: String,
    val registrationNumber: String? = null,
    val contactPersonName: String,
    val address: Address,
    val operatingArea: String,
    val estimatedDistributionCapacity: String,
    val verificationDocumentInfo: String,
    val verificationStatus: NgoVerificationStatus = NgoVerificationStatus.PENDING,
    val verificationDocuments: List<ImageReference> = emptyList(),
    val verificationRejectionReason: String? = null,
    val verificationSubmittedAt: Long? = null,
    val verificationReviewedAt: Long? = null,
    val accountStatus: AccountStatus = AccountStatus.ACTIVE
)
