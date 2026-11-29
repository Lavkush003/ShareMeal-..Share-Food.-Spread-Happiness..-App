package com.sharemeal.app.data.api

import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.core.media.ImageReference
import com.sharemeal.app.core.network.NetworkMonitor
import com.sharemeal.app.core.session.SessionManager
import com.sharemeal.app.data.sync.SyncManager
import com.sharemeal.app.domain.admin.AdminAccessToken
import com.sharemeal.app.domain.model.PendingOperation
import com.sharemeal.app.domain.model.SafetyReport
import com.sharemeal.app.domain.model.SafetyReportReason
import com.sharemeal.app.domain.model.SafetyReportStatus
import com.sharemeal.app.domain.model.SyncOperationType
import com.sharemeal.app.domain.repository.SafetyReportRepository
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Singleton
class ApiSafetyReportRepository @Inject constructor(
    private val api: ShareMealApi,
    private val sessionManager: SessionManager,
    private val networkMonitor: NetworkMonitor,
    private val syncManager: SyncManager
) : SafetyReportRepository {

    private val _reports = MutableStateFlow<List<SafetyReport>>(emptyList())
    override val reports: StateFlow<List<SafetyReport>> = _reports.asStateFlow()

    override suspend fun submitReport(
        reporterId: String,
        reason: SafetyReportReason,
        description: String,
        donationId: String?,
        ngoId: String?,
        evidence: List<ImageReference>
    ): AppResult<SafetyReport> {
        val reporter = reporterId.ifBlank {
            sessionManager.session.value?.userId
                ?: return AppResult.Failure(AppError.Unauthorized())
        }
        val body = ApiMappers.toComplaintBody(reason, description, donationId, ngoId, evidence)
        val offline = suspend {
            val local = SafetyReport(
                id = "local_${UUID.randomUUID()}",
                reporterId = reporter,
                donationId = donationId,
                ngoId = ngoId,
                reason = reason,
                description = description,
                evidence = evidence,
                status = SafetyReportStatus.OPEN,
                createdAt = System.currentTimeMillis()
            )
            syncManager.enqueue(
                PendingOperation.create(
                    type = SyncOperationType.SUBMIT_REQUEST,
                    entityType = "complaint",
                    entityId = local.id,
                    path = "complaints",
                    method = "POST",
                    payloadJson = apiJson.encodeToString(body)
                )
            )
            emit(local)
            AppResult.Success(local)
        }
        if (!networkMonitor.isOnline.value) return offline()
        return when (val result = executeApi { api.createComplaint(body) }) {
            is AppResult.Success -> {
                val report = ApiMappers.toComplaint(result.data)
                emit(report)
                AppResult.Success(report)
            }

            is AppResult.Failure -> result.error.onNetworkFailure(offline)
        }
    }

    override suspend fun getMyReports(reporterId: String): AppResult<List<SafetyReport>> {
        val reporter = reporterId.ifBlank {
            sessionManager.session.value?.userId
                ?: return AppResult.Failure(AppError.Unauthorized())
        }
        val cached: suspend () -> AppResult<List<SafetyReport>> = {
            AppResult.Success(_reports.value.filter { it.reporterId == reporter })
        }
        if (!networkMonitor.isOnline.value) return cached()
        return when (val result = executeApi { api.getMyComplaints() }) {
            is AppResult.Success -> {
                val reports = result.data.items.map(ApiMappers::toComplaint)
                _reports.value = (_reports.value.filterNot { it.reporterId == reporter } + reports)
                    .distinctBy { it.id }
                    .sortedByDescending { it.createdAt }
                AppResult.Success(reports.filter { it.reporterId == reporter })
            }

            is AppResult.Failure -> result.error.onNetworkFailure(cached)
        }
    }

    override suspend fun getReport(reportId: String): AppResult<SafetyReport> {
        val cached: suspend () -> AppResult<SafetyReport> = {
            _reports.value.firstOrNull { it.id == reportId }?.let { AppResult.Success(it) }
                ?: AppResult.Failure(AppError.NotFound("Safety report is not available offline."))
        }
        if (!networkMonitor.isOnline.value) return cached()
        return when (val result = executeApi { api.getComplaint(reportId) }) {
            is AppResult.Success -> {
                val report = ApiMappers.toComplaint(result.data)
                emit(report)
                AppResult.Success(report)
            }

            is AppResult.Failure -> result.error.onNetworkFailure(cached)
        }
    }

    override suspend fun applyAdminDecision(
        adminToken: AdminAccessToken?,
        reportId: String,
        status: SafetyReportStatus,
        note: String
    ): AppResult<SafetyReport> {
        val token = adminToken ?: return AppResult.Failure(AppError.Unauthorized())
        val authorization = "Bearer ${token.value}"
        val body = buildJsonObject {
            put("note", note)
            put("resolution", note)
        }
        return when (
            val result = executeApi {
                when (status) {
                    SafetyReportStatus.UNDER_REVIEW ->
                        api.markComplaintUnderReview(authorization, reportId, body)

                    SafetyReportStatus.DISMISSED ->
                        api.dismissComplaint(authorization, reportId, body)

                    SafetyReportStatus.OPEN ->
                        api.markComplaintUnderReview(authorization, reportId, body)

                    SafetyReportStatus.RESOLVED ->
                        api.resolveComplaint(authorization, reportId, body)
                }
            }
        ) {
            is AppResult.Success -> {
                val report = ApiMappers.toComplaint(result.data)
                emit(report)
                AppResult.Success(report)
            }

            is AppResult.Failure -> AppResult.Failure(result.error)
        }
    }

    private fun emit(report: SafetyReport) {
        _reports.value = (_reports.value.filterNot { it.id == report.id } + report)
            .sortedByDescending { it.createdAt }
    }
}
