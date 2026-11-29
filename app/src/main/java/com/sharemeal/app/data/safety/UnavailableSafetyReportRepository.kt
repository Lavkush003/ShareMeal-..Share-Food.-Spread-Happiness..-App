package com.sharemeal.app.data.safety

import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.core.media.ImageReference
import com.sharemeal.app.domain.admin.AdminAccessToken
import com.sharemeal.app.domain.model.SafetyReport
import com.sharemeal.app.domain.model.SafetyReportReason
import com.sharemeal.app.domain.model.SafetyReportStatus
import com.sharemeal.app.domain.repository.SafetyReportRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Singleton
class UnavailableSafetyReportRepository @Inject constructor() : SafetyReportRepository {

    private val _reports = MutableStateFlow<List<SafetyReport>>(emptyList())
    override val reports: StateFlow<List<SafetyReport>> = _reports.asStateFlow()

    override suspend fun submitReport(
        reporterId: String,
        reason: SafetyReportReason,
        description: String,
        donationId: String?,
        ngoId: String?,
        evidence: List<ImageReference>
    ): AppResult<SafetyReport> = backendUnavailable()

    override suspend fun getMyReports(reporterId: String): AppResult<List<SafetyReport>> =
        backendUnavailable()

    override suspend fun getReport(reportId: String): AppResult<SafetyReport> = backendUnavailable()

    override suspend fun applyAdminDecision(
        adminToken: AdminAccessToken?,
        reportId: String,
        status: SafetyReportStatus,
        note: String
    ): AppResult<SafetyReport> = backendUnavailable()

    private fun <T> backendUnavailable(): AppResult<T> = AppResult.Failure(
        AppError.Unknown("Safety report backend is not configured for this build.")
    )
}
