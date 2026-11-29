package com.sharemeal.app.domain.admin

import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.domain.model.User

interface NgoVerificationAdminService {
    suspend fun approve(adminToken: AdminAccessToken?, ngoId: String): AppResult<User>

    suspend fun reject(
        adminToken: AdminAccessToken?,
        ngoId: String,
        reason: String
    ): AppResult<User>

    suspend fun suspend(
        adminToken: AdminAccessToken?,
        ngoId: String,
        reason: String
    ): AppResult<User>
}
