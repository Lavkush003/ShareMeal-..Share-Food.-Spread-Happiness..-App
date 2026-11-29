package com.sharemeal.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class DonorVerificationCategory {
    RESTAURANT,
    HOTEL,
    WEDDING_ORGANIZER,
    CATERING_BUSINESS,
    INSTITUTIONAL_KITCHEN,
    FOOD_PROCESSING_UNIT
}
