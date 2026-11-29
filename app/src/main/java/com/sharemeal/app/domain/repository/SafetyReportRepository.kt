package com.sharemeal.app.domain.repository

import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.core.media.ImageReference
import com.sharemeal.app.domain.admin.AdminAccessToken
import com.sharemeal.app.domain.model.SafetyReport
import com.sharemeal.app.domain.model.SafetyReportReason
import com.sharemeal.app.domain.model.SafetyReportStatus
import kotlinx.coroutines.flow.StateFlow

interface SafetyReportRepository {
    val reports: StateFlow<List<SafetyReport>>

    suspend fun submitReport(
        reporterId: String,
        reason: SafetyReportReason,
        description: String,
        donationId: String? = null,
        ngoId: String? = null,
        evidence: List<ImageReference> = emptyList()
    ): AppResult<SafetyReport>

    suspend fun getMyReports(reporterId: String): AppResult<List<SafetyReport>>

    suspend fun getReport(reportId: String): AppResult<SafetyReport>

    suspend fun applyAdminDecision(
        adminToken: AdminAccessToken?,
        reportId: String,
        status: SafetyReportStatus,
        note: String
    ): AppResult<SafetyReport>
}
