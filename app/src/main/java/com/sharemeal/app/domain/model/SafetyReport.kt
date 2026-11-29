package com.sharemeal.app.domain.model

import com.sharemeal.app.core.media.ImageReference
import kotlinx.serialization.Serializable

@Serializable
enum class SafetyReportReason {
    UNSAFE_FOOD,
    DAMAGED_PACKAGING,
    FALSE_DONATION,
    FAKE_NGO_ACCOUNT,
    MISSED_COLLECTION,
    INCORRECT_QUANTITY,
    INFORMATION_MISUSE
}

@Serializable
enum class SafetyReportStatus {
    OPEN,
    UNDER_REVIEW,
    RESOLVED,
    DISMISSED
}

@Serializable
data class SafetyReportAuditEntry(
    val id: String,
    val status: SafetyReportStatus,
    val note: String,
    val actorRole: String,
    val timestamp: Long
)

@Serializable
data class SafetyReport(
    val id: String,
    val reporterId: String,
    val donationId: String? = null,
    val ngoId: String? = null,
    val reason: SafetyReportReason,
    val description: String,
    val evidence: List<ImageReference> = emptyList(),
    val status: SafetyReportStatus = SafetyReportStatus.OPEN,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
    val auditHistory: List<SafetyReportAuditEntry> = emptyList()
)
