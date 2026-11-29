package com.sharemeal.app.domain.admin

data class AdminAccessToken(val value: String) {
    init {
        require(value.isNotBlank()) { "Admin access token is required." }
    }
}
