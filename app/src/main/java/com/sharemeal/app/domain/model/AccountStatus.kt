package com.sharemeal.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class AccountStatus {
    ACTIVE,
    SUSPENDED
}
