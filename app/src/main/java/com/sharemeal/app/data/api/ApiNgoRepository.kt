package com.sharemeal.app.data.api

import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.core.session.SessionManager
import com.sharemeal.app.data.offline.RoomCachedDataRepository
import com.sharemeal.app.domain.model.DonationRequest
import com.sharemeal.app.domain.model.DonationRequestStatus
import com.sharemeal.app.domain.model.DonationStatus
import com.sharemeal.app.domain.model.NgoActivity
import com.sharemeal.app.domain.model.NgoActivityType
import com.sharemeal.app.domain.model.NgoDashboardStats
import com.sharemeal.app.domain.model.NgoVerificationSnapshot
import com.sharemeal.app.domain.model.NgoVerificationStatus
import com.sharemeal.app.domain.repository.NgoRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first

@Singleton
class ApiNgoRepository @Inject constructor(
    private val api: ShareMealApi,
    private val requestRepository: ApiDonationRequestRepository,
    private val cachedData: RoomCachedDataRepository,
    private val sessionManager: SessionManager
) : NgoRepository {

    override val donationRequests: StateFlow<List<DonationRequest>> = requestRepository.requests

    override suspend fun getDashboardStats(ngoId: String): AppResult<NgoDashboardStats> {
        if (sessionManager.session.value == null) {
            return AppResult.Failure(AppError.Unauthorized())
        }
        val donations = cachedData.observeActiveDonations().first()
        val requests = when (val result = requestRepository.getUserRequests(ngoId)) {
            is AppResult.Success -> result.data
            is AppResult.Failure -> return AppResult.Failure(result.error)
        }
        val profile = cachedData.observeUser(ngoId).first()?.ngoProfile
        val verification = when (val result = getVerificationSnapshot(ngoId)) {
            is AppResult.Success -> result.data
            is AppResult.Failure -> cachedSnapshot(ngoId)
                ?: NgoVerificationSnapshot(status = NgoVerificationStatus.PENDING)
        }
        val available = donations.count {
            (it.status == DonationStatus.PUBLISHED || it.status == DonationStatus.PARTIALLY_ALLOCATED) &&
                it.remainingQuantity > 0
        }
        val now = System.currentTimeMillis()
        return AppResult.Success(
            NgoDashboardStats(
                ngoName = profile?.ngoName.orEmpty(),
                verificationStatus = verification.status,
                availableNearbyDonationsCount = available,
                pendingRequestsCount = requests.count { it.status == DonationRequestStatus.PENDING },
                approvedCollectionsCount = requests.count {
                    it.status == DonationRequestStatus.APPROVED ||
                        it.status == DonationRequestStatus.PICKUP_SCHEDULED
                },
                upcomingPickupsCount = requests.count {
                    it.status == DonationRequestStatus.PICKUP_SCHEDULED &&
                        (it.pickupScheduledTime ?: 0L) > now
                },
                completedDistributionsCount = requests.count {
                    it.status == DonationRequestStatus.COMPLETED ||
                        it.status == DonationRequestStatus.DISTRIBUTED
                },
                totalMealsCollected = requests
                    .filter {
                        it.status == DonationRequestStatus.COLLECTED ||
                            it.status == DonationRequestStatus.COMPLETED ||
                            it.status == DonationRequestStatus.DISTRIBUTED
                    }
                    .sumOf { it.approvedQuantity ?: it.requestedQuantity },
                recentActivities = recentActivities(verification.status, requests)
            )
        )
    }

    override suspend fun requestDonation(
        donationId: String,
        requestedQuantity: Int,
        notes: String?
    ): AppResult<DonationRequest> = requestRepository.submitRequest(
        donationId = donationId,
        requestedQuantity = requestedQuantity,
        peopleToServe = 1,
        expectedPickupAt = System.currentTimeMillis() + 86_400_000L,
        notes = notes
    )

    override suspend fun updateRequestStatus(
        requestId: String,
        status: DonationRequestStatus
    ): AppResult<DonationRequest> = when (status) {
        DonationRequestStatus.APPROVED -> requestRepository.approveRequest(requestId, 1)
        DonationRequestStatus.REJECTED -> requestRepository.rejectRequest(requestId, null)
        DonationRequestStatus.CANCELLED -> requestRepository.cancelRequest(requestId)
        DonationRequestStatus.PICKUP_SCHEDULED -> requestRepository.schedulePickup(
            requestId,
            System.currentTimeMillis() + 86_400_000L
        )

        else -> requestRepository.requests.value.firstOrNull { it.id == requestId }
            ?.let { AppResult.Success(it) }
            ?: AppResult.Failure(
                AppError.Conflict("This status change must use the request workflow actions.")
            )
    }

    override suspend fun getVerificationSnapshot(ngoId: String): AppResult<NgoVerificationSnapshot> {
        if (sessionManager.session.value == null) {
            return AppResult.Failure(AppError.Unauthorized())
        }
        return when (val result = executeApi { api.getVerificationStatus() }) {
            is AppResult.Success -> AppResult.Success(ApiMappers.toVerificationSnapshot(result.data))
            is AppResult.Failure -> when (result.error) {
                is AppError.Network -> cachedSnapshot(ngoId)?.let { AppResult.Success(it) }
                    ?: AppResult.Failure(result.error)

                else -> AppResult.Failure(result.error)
            }
        }
    }

    private suspend fun cachedSnapshot(ngoId: String): NgoVerificationSnapshot? =
        cachedData.observeUser(ngoId).first()?.ngoProfile?.let { profile ->
            NgoVerificationSnapshot(
                status = profile.verificationStatus,
                rejectionReason = profile.verificationRejectionReason,
                documentInfo = profile.verificationDocumentInfo,
                documentCount = profile.verificationDocuments.size,
                submittedAt = profile.verificationSubmittedAt,
                reviewedAt = profile.verificationReviewedAt,
                accountStatus = profile.accountStatus
            )
        }

    private fun recentActivities(
        status: NgoVerificationStatus,
        requests: List<DonationRequest>
    ): List<NgoActivity> {
        val activities = mutableListOf(
            NgoActivity(
                id = "act_verification",
                title = "Verification Status: ${status.name}",
                description = when (status) {
                    NgoVerificationStatus.VERIFIED -> "Your NGO is verified for food pickup."
                    NgoVerificationStatus.PENDING,
                    NgoVerificationStatus.UNDER_REVIEW -> "Documents are under administrator review."
                    NgoVerificationStatus.NOT_SUBMITTED -> "Verification documents have not been submitted."
                    NgoVerificationStatus.REJECTED -> "Verification was not approved."
                    NgoVerificationStatus.SUSPENDED -> "Verification was suspended."
                },
                timestamp = System.currentTimeMillis() - 86_400_000L,
                type = NgoActivityType.VERIFICATION_UPDATE
            )
        )
        requests.forEach { request ->
            val type = when (request.status) {
                DonationRequestStatus.PENDING -> NgoActivityType.REQUEST_SUBMITTED
                DonationRequestStatus.APPROVED -> NgoActivityType.REQUEST_APPROVED
                DonationRequestStatus.PICKUP_SCHEDULED -> NgoActivityType.PICKUP_SCHEDULED
                DonationRequestStatus.COLLECTED,
                DonationRequestStatus.COMPLETED,
                DonationRequestStatus.DISTRIBUTED -> NgoActivityType.DISTRIBUTION_COMPLETED

                else -> NgoActivityType.REQUEST_SUBMITTED
            }
            activities.add(
                NgoActivity(
                    id = "act_${request.id}",
                    title = type.name.replace('_', ' ').lowercase()
                        .replaceFirstChar { it.uppercase() },
                    description = "Request ${request.id} is ${request.status.name.lowercase()}.",
                    timestamp = request.updatedAt ?: request.requestedAt,
                    type = type
                )
            )
        }
        return activities.sortedByDescending { it.timestamp }
    }
}
