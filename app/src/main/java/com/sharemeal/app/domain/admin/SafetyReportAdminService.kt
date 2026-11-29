package com.sharemeal.app.domain.admin

import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.domain.model.SafetyReport

interface SafetyReportAdminService {
    suspend fun markUnderReview(
        adminToken: AdminAccessToken?,
        reportId: String,
        note: String
    ): AppResult<SafetyReport>

    suspend fun resolve(
        adminToken: AdminAccessToken?,
        reportId: String,
        note: String
    ): AppResult<SafetyReport>

    suspend fun dismiss(
        adminToken: AdminAccessToken?,
        reportId: String,
        note: String
    ): AppResult<SafetyReport>
}
