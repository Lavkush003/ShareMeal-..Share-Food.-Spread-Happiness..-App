package com.sharemeal.app.data.admin

import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.domain.admin.AdminAccessToken
import com.sharemeal.app.domain.admin.SafetyReportAdminService
import com.sharemeal.app.domain.model.SafetyReport
import com.sharemeal.app.domain.model.SafetyReportStatus
import com.sharemeal.app.domain.repository.SafetyReportRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MockSafetyReportAdminService @Inject constructor(
    private val repository: SafetyReportRepository
) : SafetyReportAdminService {

    override suspend fun markUnderReview(
        adminToken: AdminAccessToken?,
        reportId: String,
        note: String
    ): AppResult<SafetyReport> = decide(adminToken, reportId, SafetyReportStatus.UNDER_REVIEW, note)

    override suspend fun resolve(
        adminToken: AdminAccessToken?,
        reportId: String,
        note: String
    ): AppResult<SafetyReport> = decide(adminToken, reportId, SafetyReportStatus.RESOLVED, note)

    override suspend fun dismiss(
        adminToken: AdminAccessToken?,
        reportId: String,
        note: String
    ): AppResult<SafetyReport> = decide(adminToken, reportId, SafetyReportStatus.DISMISSED, note)

    private suspend fun decide(
        adminToken: AdminAccessToken?,
        reportId: String,
        status: SafetyReportStatus,
        note: String
    ): AppResult<SafetyReport> = repository.applyAdminDecision(adminToken, reportId, status, note)
}
