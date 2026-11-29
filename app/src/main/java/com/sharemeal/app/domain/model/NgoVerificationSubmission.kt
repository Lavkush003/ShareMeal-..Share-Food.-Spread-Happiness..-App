package com.sharemeal.app.domain.model

import com.sharemeal.app.core.media.ImageReference
import kotlinx.serialization.Serializable

@Serializable
data class NgoVerificationSubmission(
    val documentInfo: String,
    val documents: List<ImageReference> = emptyList()
)
