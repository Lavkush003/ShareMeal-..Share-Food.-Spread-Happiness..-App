package com.sharemeal.app.data.api

import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.core.network.NetworkMonitor
import com.sharemeal.app.core.session.SessionManager
import com.sharemeal.app.data.local.database.RoomEntityMapper
import com.sharemeal.app.data.local.database.ShareMealDao
import com.sharemeal.app.domain.model.DonationQuantityCalculator
import com.sharemeal.app.domain.model.DonationQuantitySummary
import com.sharemeal.app.domain.model.DonationRequest
import com.sharemeal.app.domain.model.DonationRequestStatus
import com.sharemeal.app.domain.model.PickupSchedule
import com.sharemeal.app.domain.model.SyncOperationType
import com.sharemeal.app.domain.repository.DonationRequestRepository
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Singleton
class ApiDonationRequestRepository @Inject constructor(
    private val api: ShareMealApi,
    private val dao: ShareMealDao,
    private val sessionManager: SessionManager,
    private val networkMonitor: NetworkMonitor,
    private val pickupRepository: ApiPickupRepository
) : DonationRequestRepository {

    override val requests: StateFlow<List<DonationRequest>> = dao.observeRequests()
        .map { entities -> entities.map(RoomEntityMapper::toDomain) }
        .stateIn(repositoryScope, SharingStarted.Eagerly, emptyList())

    override suspend fun getRequest(requestId: String): AppResult<DonationRequest> {
        val cached: suspend () -> AppResult<DonationRequest> = {
            cachedRequest(requestId)?.let { AppResult.Success(it) }
                ?: AppResult.Failure(AppError.NotFound("Request is not cached."))
        }
        if (!networkMonitor.isOnline.value) return cached()
        return when (val result = executeApi { api.getRequest(requestId) }) {
            is AppResult.Success -> {
                val request = ApiMappers.toRequest(result.data)
                dao.cacheRequests(listOf(request))
                AppResult.Success(request)
            }

            is AppResult.Failure -> result.error.onNetworkFailure(cached)
        }
    }

    override suspend fun getQuantitySummary(
        donationId: String
    ): AppResult<DonationQuantitySummary> {
        val donation = dao.getDonation(donationId)?.let(RoomEntityMapper::toDomain)
            ?: return AppResult.Failure(AppError.NotFound("Donation is not cached."))
        val requests = dao.observeDonationRequests(donationId).first()
            .map(RoomEntityMapper::toDomain)
        return runCatching { DonationQuantityCalculator.calculate(donation, requests) }
            .fold(
                onSuccess = { AppResult.Success(it) },
                onFailure = {
                    AppResult.Failure(
                        AppError.Conflict(it.message ?: "Quantity allocation is inconsistent.")
                    )
                }
            )
    }

    override suspend fun getUserRequests(ngoId: String): AppResult<List<DonationRequest>> =
        listRequests(roleContext = "ngo") { it.ngoId == ngoId }

    override suspend fun getIncomingRequests(donorId: String): AppResult<List<DonationRequest>> =
        listRequests(roleContext = "donor") { it.donorId == donorId }

    override suspend fun submitRequest(
        donationId: String,
        requestedQuantity: Int,
        peopleToServe: Int,
        expectedPickupAt: Long,
        notes: String?,
        idempotencyKey: String?
    ): AppResult<DonationRequest> {
        val session = when (val result = requireSession(sessionManager)) {
            is AppResult.Success -> result.data
            is AppResult.Failure -> return result
        }
        val offline: suspend () -> AppResult<DonationRequest> = {
            val donation = dao.getDonation(donationId)?.let(RoomEntityMapper::toDomain)
            val local = DonationRequest(
                id = "local_${UUID.randomUUID()}",
                donationId = donationId,
                ngoId = session.userId,
                ngoName = dao.getUser(session.userId)?.displayName.orEmpty(),
                requestedQuantity = requestedQuantity,
                status = DonationRequestStatus.PENDING,
                requestedAt = System.currentTimeMillis(),
                notes = notes,
                peopleToServe = peopleToServe,
                expectedPickupAt = expectedPickupAt,
                donorId = donation?.donorId,
                donationTitle = donation?.title,
                idempotencyKey = idempotencyKey ?: "local_${UUID.randomUUID()}",
                syncPending = true
            )
            dao.cacheDirtyRequest(local)
            dao.enqueueRequestOperation(local, SyncOperationType.SUBMIT_REQUEST)
            AppResult.Success(local)
        }
        if (!networkMonitor.isOnline.value) return offline()
        val body = ApiMappers.toRequestBody(
            donationId = donationId,
            requestedQuantity = requestedQuantity,
            peopleToServe = peopleToServe,
            expectedPickupAt = expectedPickupAt,
            notes = notes
        )
        return when (val result = executeApi { api.createRequest(body) }) {
            is AppResult.Success -> {
                val request = ApiMappers.toRequest(result.data)
                dao.cacheRequests(listOf(request))
                AppResult.Success(request)
            }

            is AppResult.Failure -> result.error.onNetworkFailure(offline)
        }
    }

    override suspend fun approveRequest(
        requestId: String,
        approvedQuantity: Int,
        pickupScheduledTime: Long?
    ): AppResult<DonationRequest> {
        val body = ApiMappers.toApprovalBody(approvedQuantity, pickupScheduledTime)
        val offline = suspend {
            mutateLocally(
                requestId = requestId,
                status = DonationRequestStatus.APPROVED,
                type = SyncOperationType.APPROVE_REQUEST
            ) { request ->
                request.copy(
                    approvedQuantity = approvedQuantity,
                    pickupScheduledTime = pickupScheduledTime ?: request.pickupScheduledTime
                )
            }
        }
        if (!networkMonitor.isOnline.value) return offline()
        return when (val result = executeApi { api.approveRequest(requestId, body) }) {
            is AppResult.Success -> cacheRemote(result.data)
            is AppResult.Failure -> result.error.onNetworkFailure(offline)
        }
    }

    override suspend fun rejectRequest(requestId: String, reason: String?): AppResult<DonationRequest> {
        val body = buildJsonObject {
            reason?.let {
                put("reason", it)
                put("rejectionReason", it)
            }
        }
        val offline = suspend {
            mutateLocally(
                requestId = requestId,
                status = DonationRequestStatus.REJECTED,
                type = SyncOperationType.REJECT_REQUEST
            ) { request -> request.copy(rejectionReason = reason) }
        }
        if (!networkMonitor.isOnline.value) return offline()
        return when (val result = executeApi { api.rejectRequest(requestId, body) }) {
            is AppResult.Success -> cacheRemote(result.data)
            is AppResult.Failure -> result.error.onNetworkFailure(offline)
        }
    }

    override suspend fun cancelRequest(requestId: String): AppResult<DonationRequest> {
        val offline = suspend {
            mutateLocally(
                requestId = requestId,
                status = DonationRequestStatus.CANCELLED,
                type = SyncOperationType.CANCEL_REQUEST
            ) { it }
        }
        if (!networkMonitor.isOnline.value) return offline()
        return when (val result = executeApi { api.cancelRequest(requestId, buildJsonObject { }) }) {
            is AppResult.Success -> cacheRemote(result.data)
            is AppResult.Failure -> result.error.onNetworkFailure(offline)
        }
    }

    override suspend fun schedulePickup(requestId: String, pickupTime: Long): AppResult<DonationRequest> {
        val current = cachedRequest(requestId)
        val quantity = current?.approvedQuantity ?: current?.requestedQuantity ?: 0
        val schedule = PickupSchedule(
            scheduledAt = pickupTime,
            contactPerson = "",
            collectionInstructions = "",
            volunteerName = "",
            volunteerPhone = "",
            expectedQuantity = quantity
        )
        when (val pickup = pickupRepository.schedulePickup(requestId, schedule)) {
            is AppResult.Failure -> return AppResult.Failure(pickup.error)
            is AppResult.Success -> {
                val session = sessionManager.session.value
                val request = cachedRequest(requestId) ?: DonationRequest(
                    id = requestId,
                    donationId = pickup.data.donationId,
                    ngoId = session?.userId.orEmpty(),
                    ngoName = "",
                    requestedQuantity = quantity,
                    status = DonationRequestStatus.PICKUP_SCHEDULED,
                    requestedAt = pickup.data.createdAt,
                    approvedQuantity = quantity,
                    pickupScheduledTime = pickupTime
                )
                val updated = request.copy(
                    status = DonationRequestStatus.PICKUP_SCHEDULED,
                    approvedQuantity = request.approvedQuantity ?: quantity,
                    pickupScheduledTime = pickupTime,
                    updatedAt = System.currentTimeMillis(),
                    syncPending = false
                )
                dao.cacheRequests(listOf(updated))
                return AppResult.Success(updated)
            }
        }
    }

    override suspend fun markCollected(requestId: String): AppResult<DonationRequest> {
        val current = cachedRequest(requestId)
        val quantity = current?.approvedQuantity ?: current?.requestedQuantity ?: 0
        when (
            val result = pickupRepository.confirmCollection(
                requestId = requestId,
                actualCollectedQuantity = quantity,
                discrepancyReason = null,
                note = null
            )
        ) {
            is AppResult.Failure -> return AppResult.Failure(result.error)
            is AppResult.Success -> {
                val request = cachedRequest(requestId)
                    ?: return AppResult.Failure(AppError.NotFound("Request is not cached."))
                val updated = request.copy(
                    status = DonationRequestStatus.COLLECTED,
                    approvedQuantity = request.approvedQuantity ?: quantity,
                    completedAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis(),
                    syncPending = false
                )
                dao.cacheRequests(listOf(updated))
                return AppResult.Success(updated)
            }
        }
    }

    override suspend fun markCompleted(requestId: String): AppResult<DonationRequest> {
        when (val result = pickupRepository.complete(requestId)) {
            is AppResult.Failure -> return AppResult.Failure(result.error)
            is AppResult.Success -> {
                val request = cachedRequest(requestId)
                    ?: return AppResult.Failure(AppError.NotFound("Request is not cached."))
                val updated = request.copy(
                    status = DonationRequestStatus.COMPLETED,
                    completedAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis(),
                    syncPending = false
                )
                dao.cacheRequests(listOf(updated))
                return AppResult.Success(updated)
            }
        }
    }

    override suspend fun expireOverdueRequests(): AppResult<Int> {
        val now = System.currentTimeMillis()
        val expired = dao.observeRequests().first().map(RoomEntityMapper::toDomain).mapNotNull { request ->
            if (request.status != DonationRequestStatus.PENDING &&
                request.status != DonationRequestStatus.APPROVED
            ) {
                return@mapNotNull null
            }
            val deadline = request.pickupScheduledTime ?: request.expectedPickupAt
            ?: dao.getDonation(request.donationId)?.pickupDeadline ?: request.requestedAt
            if (deadline < now) {
                request.copy(status = DonationRequestStatus.EXPIRED, updatedAt = now)
            } else {
                null
            }
        }
        if (expired.isNotEmpty()) dao.cacheRequests(expired)
        return AppResult.Success(expired.size)
    }

    private suspend fun listRequests(
        roleContext: String,
        filter: (DonationRequest) -> Boolean
    ): AppResult<List<DonationRequest>> {
        val cached: suspend () -> AppResult<List<DonationRequest>> = {
            val items = dao.observeRequests().first()
                .map(RoomEntityMapper::toDomain)
                .filter(filter)
            AppResult.Success(items)
        }
        if (!networkMonitor.isOnline.value) return cached()
        return when (
            val result = executeApi {
                api.getMyRequests(pageSize = 100, roleContext = roleContext)
            }
        ) {
            is AppResult.Success -> {
                val items = result.data.items.map(ApiMappers::toRequest).filter(filter)
                dao.cacheRequests(items)
                AppResult.Success(items)
            }

            is AppResult.Failure -> result.error.onNetworkFailure(cached)
        }
    }

    private suspend fun cachedRequest(requestId: String): DonationRequest? =
        dao.getRequest(requestId)?.let(RoomEntityMapper::toDomain)

    private suspend fun cacheRemote(dto: ApiRequestDto): AppResult<DonationRequest> {
        val request = ApiMappers.toRequest(dto)
        dao.cacheRequests(listOf(request))
        return AppResult.Success(request)
    }

    private suspend fun mutateLocally(
        requestId: String,
        status: DonationRequestStatus,
        type: SyncOperationType,
        transform: (DonationRequest) -> DonationRequest
    ): AppResult<DonationRequest> {
        val current = cachedRequest(requestId)
            ?: return AppResult.Failure(AppError.NotFound("Request is not cached."))
        val local = transform(current).copy(
            status = status,
            updatedAt = System.currentTimeMillis(),
            syncPending = true
        )
        dao.cacheDirtyRequest(local)
        dao.enqueueRequestOperation(local, type)
        return AppResult.Success(local)
    }
}
