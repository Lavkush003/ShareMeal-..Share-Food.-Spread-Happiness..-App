package com.sharemeal.app.data.safety

import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.core.media.ImageReference
import com.sharemeal.app.data.local.MockDonationStore
import com.sharemeal.app.domain.admin.AdminAccessToken
import com.sharemeal.app.domain.admin.AdminAuthorizationVerifier
import com.sharemeal.app.domain.model.SafetyReport
import com.sharemeal.app.domain.model.SafetyReportAuditEntry
import com.sharemeal.app.domain.model.SafetyReportReason
import com.sharemeal.app.domain.model.SafetyReportStatus
import com.sharemeal.app.domain.repository.SafetyReportRepository
import com.sharemeal.app.domain.repository.UserRepository
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@Singleton
class MockSafetyReportRepository @Inject constructor(
    private val store: MockDonationStore,
    private val userRepository: UserRepository,
    private val adminAuthorizationVerifier: AdminAuthorizationVerifier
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
        val sessionUser = currentUser() ?: return AppResult.Failure(AppError.Unauthorized())
        if (sessionUser.id != reporterId) {
            return AppResult.Failure(AppError.Forbidden("You can only submit reports for your own account."))
        }
        val cleanDescription = description.trim()
        if (cleanDescription.isEmpty()) {
            return AppResult.Failure(AppError.Validation(message = "Describe the issue."))
        }

        val now = System.currentTimeMillis()
        val report = SafetyReport(
            id = "report_${UUID.randomUUID()}",
            reporterId = reporterId,
            donationId = donationId,
            ngoId = ngoId,
            reason = reason,
            description = cleanDescription,
            evidence = evidence,
            status = SafetyReportStatus.OPEN,
            createdAt = now,
            auditHistory = listOf(
                SafetyReportAuditEntry(
                    id = "audit_${UUID.randomUUID()}",
                    status = SafetyReportStatus.OPEN,
                    note = "Report submitted.",
                    actorRole = "REPORTER",
                    timestamp = now
                )
            )
        )
        _reports.update { it + report }

        if (donationId != null &&
            reason in setOf(
                SafetyReportReason.UNSAFE_FOOD,
                SafetyReportReason.DAMAGED_PACKAGING
            )
        ) {
            runCatching { store.setSafetyHold(donationId, onHold = true) }
        }
        return AppResult.Success(report)
    }

    override suspend fun getMyReports(reporterId: String): AppResult<List<SafetyReport>> {
        val sessionUser = currentUser() ?: return AppResult.Failure(AppError.Unauthorized())
        if (sessionUser.id != reporterId) {
            return AppResult.Failure(AppError.Forbidden("You can only view your own reports."))
        }
        return AppResult.Success(_reports.value.filter { it.reporterId == reporterId })
    }

    override suspend fun getReport(reportId: String): AppResult<SafetyReport> {
        val report = _reports.value.firstOrNull { it.id == reportId }
            ?: return AppResult.Failure(AppError.NotFound("Report not found."))
        val sessionUser = currentUser() ?: return AppResult.Failure(AppError.Unauthorized())
        if (sessionUser.id != report.reporterId) {
            return AppResult.Failure(AppError.Forbidden("You cannot view this report."))
        }
        return AppResult.Success(report)
    }

    override suspend fun applyAdminDecision(
        adminToken: AdminAccessToken?,
        reportId: String,
        status: SafetyReportStatus,
        note: String
    ): AppResult<SafetyReport> {
        val principal = when (val result = adminAuthorizationVerifier.verify(adminToken)) {
            is AppResult.Success -> result.data
            is AppResult.Failure -> return result
        }
        val existing = _reports.value.firstOrNull { it.id == reportId }
            ?: return AppResult.Failure(AppError.NotFound("Report not found."))
        val now = System.currentTimeMillis()
        val updated = existing.copy(
            status = status,
            updatedAt = now,
            auditHistory = existing.auditHistory + SafetyReportAuditEntry(
                id = "audit_${UUID.randomUUID()}",
                status = status,
                note = note.trim().ifEmpty { "Status changed to ${status.name}." },
                actorRole = principal.role,
                timestamp = now
            )
        )
        _reports.update { list -> list.map { if (it.id == reportId) updated else it } }
        return AppResult.Success(updated)
    }

    private suspend fun currentUser() = userRepository.currentUser.value
        ?: when (val result = userRepository.getCurrentUser()) {
            is AppResult.Success -> result.data
            is AppResult.Failure -> null
        }
}
