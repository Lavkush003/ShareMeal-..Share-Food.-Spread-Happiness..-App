package com.sharemeal.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class NgoVerificationSnapshot(
    val status: NgoVerificationStatus,
    val rejectionReason: String? = null,
    val documentInfo: String = "",
    val documentCount: Int = 0,
    val submittedAt: Long? = null,
    val reviewedAt: Long? = null,
    val accountStatus: AccountStatus = AccountStatus.ACTIVE
)
