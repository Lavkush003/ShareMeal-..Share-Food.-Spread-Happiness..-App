package com.sharemeal.app.domain.admin

import kotlinx.serialization.Serializable

@Serializable
data class AdminPrincipal(
    val adminId: String,
    val role: String = "ADMIN"
) {
    init {
        require(role == "ADMIN") { "Only ADMIN principals are accepted." }
    }
}
