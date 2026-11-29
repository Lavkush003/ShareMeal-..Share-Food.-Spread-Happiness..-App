package com.sharemeal.app.data.api

import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.core.network.NetworkMonitor
import com.sharemeal.app.core.session.SessionManager
import com.sharemeal.app.data.local.database.RoomEntityMapper
import com.sharemeal.app.data.local.database.ShareMealDao
import com.sharemeal.app.domain.model.DistributionInput
import com.sharemeal.app.domain.model.DistributionRecord
import com.sharemeal.app.domain.model.PickupExceptionReason
import com.sharemeal.app.domain.model.PickupRecord
import com.sharemeal.app.domain.model.PickupSchedule
import com.sharemeal.app.domain.model.PickupWorkflowStatus
import com.sharemeal.app.domain.model.SyncOperationType
import com.sharemeal.app.domain.model.UserRole
import com.sharemeal.app.domain.model.WorkflowEvent
import com.sharemeal.app.domain.model.WorkflowStage
import com.sharemeal.app.domain.repository.PickupRepository
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import retrofit2.Response

@Singleton
class ApiPickupRepository @Inject constructor(
    private val api: ShareMealApi,
    private val dao: ShareMealDao,
    private val sessionManager: SessionManager,
    private val networkMonitor: NetworkMonitor
) : PickupRepository {

    private val _pickups = MutableStateFlow<List<PickupRecord>>(emptyList())
    override val pickups: StateFlow<List<PickupRecord>> = _pickups.asStateFlow()

    private val _distributions = MutableStateFlow<List<DistributionRecord>>(emptyList())
    override val distributions: StateFlow<List<DistributionRecord>> = _distributions.asStateFlow()

    private val _events = MutableStateFlow<List<WorkflowEvent>>(emptyList())
    override val events: StateFlow<List<WorkflowEvent>> = _events.asStateFlow()

    init {
        repositoryScope.launch {
            dao.observeRequests().collect { requests ->
                val pickupEntities = requests.mapNotNull { dao.getPickup(it.id) }
                val records = pickupEntities
                    .map(RoomEntityMapper::toDomain)
                    .sortedBy { it.createdAt }
                _pickups.value = records
                _distributions.value = pickupEntities.mapNotNull(RoomEntityMapper::toDistributionRecord)
            }
        }
        repositoryScope.launch {
            dao.observeAllHistory().collect { entities ->
                _events.value = entities.map(RoomEntityMapper::toDomain)
            }
        }
    }

    override suspend fun getPickup(requestId: String): AppResult<PickupRecord> {
        val cached: suspend () -> AppResult<PickupRecord> = {
            cachedPickup(requestId)?.let { AppResult.Success(it) }
                ?: AppResult.Failure(AppError.NotFound("Pickup is not cached."))
        }
        if (!networkMonitor.isOnline.value) return cached()
        return when (val idResult = findPickupId(requestId)) {
            is AppResult.Failure -> if (idResult.error is AppError.Network) {
                cached()
            } else {
                AppResult.Failure(idResult.error)
            }

            is AppResult.Success -> when (val result = executeApi { api.getPickup(idResult.data) }) {
                is AppResult.Success -> cacheRemote(result.data)
                is AppResult.Failure -> result.error.onNetworkFailure(cached)
            }
        }
    }

    override suspend fun getDistribution(requestId: String): AppResult<DistributionRecord> {
        val cached: suspend () -> AppResult<DistributionRecord> = {
            dao.getPickup(requestId)?.let(RoomEntityMapper::toDistributionRecord)
                ?.let { AppResult.Success(it) }
                ?: AppResult.Failure(AppError.NotFound("Distribution is not cached."))
        }
        if (!networkMonitor.isOnline.value) return cached()
        return when (val idResult = findPickupId(requestId)) {
            is AppResult.Failure -> if (idResult.error is AppError.Network) {
                cached()
            } else {
                AppResult.Failure(idResult.error)
            }

            is AppResult.Success -> when (val result = executeApi { api.getPickup(idResult.data) }) {
                is AppResult.Success -> {
                    val record = ApiMappers.toPickup(result.data)
                    val distribution = distributionFrom(result.data, record)
                    dao.cachePickup(record)
                    dao.upsertPickup(
                        dao.getPickup(requestId)?.let { RoomEntityMapper.mergeDistribution(it, distribution) }
                            ?: RoomEntityMapper.toEntity(record)
                    )
                    emitDistribution(distribution)
                    AppResult.Success(distribution)
                }

                is AppResult.Failure -> result.error.onNetworkFailure(cached)
            }
        }
    }

    override suspend fun getEvents(requestId: String): AppResult<List<WorkflowEvent>> {
        val cached: suspend () -> AppResult<List<WorkflowEvent>> = {
            val donationId = dao.getPickup(requestId)?.donationId
            if (donationId == null) {
                AppResult.Success(emptyList())
            } else {
                AppResult.Success(
                    dao.observeHistory(donationId).first().map(RoomEntityMapper::toDomain)
                )
            }
        }
        if (!networkMonitor.isOnline.value) return cached()
        return when (val idResult = findPickupId(requestId)) {
            is AppResult.Failure -> if (idResult.error is AppError.Network) {
                cached()
            } else {
                AppResult.Failure(idResult.error)
            }

            is AppResult.Success -> when (val result = executeApi { api.getPickup(idResult.data) }) {
                is AppResult.Success -> {
                    val pickup = result.data
                    val events = pickup.history.mapIndexed { index, event ->
                        WorkflowEvent(
                            id = event._id ?: "evt_${pickup.id}_$index",
                            requestId = pickup.requestId,
                            donationId = pickup.donationId,
                            stage = stageFrom(event.stage ?: event.status),
                            actorId = event.actorId.orEmpty(),
                            actorRole = event.actorRole?.let { role ->
                                runCatching { UserRole.valueOf(role.trim().uppercase(Locale.US)) }
                                    .getOrNull()
                            } ?: UserRole.DONOR,
                            title = (event.stage ?: event.status)
                                .replace('_', ' ')
                                .replaceFirstChar { it.uppercase() },
                            note = event.note,
                            quantity = event.quantity,
                            createdAt = ApiMappers.isoToMillis(event.at)
                        )
                    }
                    dao.replaceHistoryForDonation(
                        pickup.donationId,
                        events.map(RoomEntityMapper::toEntity)
                    )
                    _events.value = (_events.value.filterNot { it.requestId == requestId } + events)
                        .sortedByDescending { it.createdAt }
                    AppResult.Success(events)
                }

                is AppResult.Failure -> result.error.onNetworkFailure(cached)
            }
        }
    }

    override suspend fun schedulePickup(
        requestId: String,
        schedule: PickupSchedule
    ): AppResult<PickupRecord> {
        val current = cachedPickup(requestId)
        val offline = suspend {
            val donationId = current?.donationId ?: dao.getRequest(requestId)?.donationId
            if (donationId == null) {
                AppResult.Failure(AppError.NotFound("Pickup context is not cached."))
            } else {
                val now = System.currentTimeMillis()
                val local = (current ?: PickupRecord(
                    requestId = requestId,
                    donationId = donationId,
                    schedule = schedule,
                    status = PickupWorkflowStatus.SCHEDULED,
                    createdAt = now,
                    updatedAt = now
                )).copy(
                    schedule = schedule,
                    status = PickupWorkflowStatus.SCHEDULED,
                    updatedAt = now
                )
                saveDirty(local, SyncOperationType.SCHEDULE_PICKUP)
            }
        }
        if (!networkMonitor.isOnline.value) return offline()
        val body = ApiMappers.toPickupBody(requestId, schedule)
        return when (val result = executeApi { api.createPickup(body) }) {
            is AppResult.Success -> cacheRemote(result.data)
            is AppResult.Failure -> result.error.onNetworkFailure(offline)
        }
    }

    override suspend fun confirmNgoReady(
        requestId: String,
        volunteerName: String,
        volunteerPhone: String,
        note: String?
    ): AppResult<PickupRecord> {
        val body = buildJsonObject {
            put("volunteerName", volunteerName)
            put("volunteerPhone", volunteerPhone)
            note?.let { put("note", it) }
        }
        val offline = suspend {
            updateCached(requestId, SyncOperationType.NGO_READY) { record ->
                record.copy(
                    status = PickupWorkflowStatus.NGO_READY,
                    ngoReadyAt = System.currentTimeMillis(),
                    schedule = record.schedule.copy(
                        volunteerName = volunteerName,
                        volunteerPhone = volunteerPhone
                    )
                )
            }
        }
        return patchPickup(requestId, { id -> api.confirmPickup(id, body) }, offline)
    }

    override suspend fun confirmDonorReady(
        requestId: String,
        contactPerson: String,
        collectionInstructions: String,
        note: String?
    ): AppResult<PickupRecord> {
        val body = buildJsonObject {
            put("contactPerson", contactPerson)
            put("collectionInstructions", collectionInstructions)
            note?.let { put("note", it) }
        }
        val offline = suspend {
            updateCached(requestId, SyncOperationType.DONOR_READY) { record ->
                record.copy(
                    status = PickupWorkflowStatus.DONOR_READY,
                    donorReadyAt = System.currentTimeMillis(),
                    schedule = record.schedule.copy(
                        contactPerson = contactPerson,
                        collectionInstructions = collectionInstructions
                    )
                )
            }
        }
        return patchPickup(requestId, { id -> api.confirmPickup(id, body) }, offline)
    }

    override suspend fun confirmCollection(
        requestId: String,
        actualCollectedQuantity: Int,
        discrepancyReason: String?,
        note: String?
    ): AppResult<PickupRecord> {
        val body = buildJsonObject {
            put("actualCollectedQuantity", actualCollectedQuantity)
            discrepancyReason?.let { put("discrepancyReason", it) }
            note?.let { put("note", it) }
        }
        val offline = suspend {
            updateCached(requestId, SyncOperationType.COLLECT) { record ->
                record.copy(
                    status = PickupWorkflowStatus.COLLECTED,
                    collectedAt = System.currentTimeMillis(),
                    actualCollectedQuantity = actualCollectedQuantity,
                    discrepancyReason = discrepancyReason,
                    quantityDiscrepancy = record.schedule.expectedQuantity - actualCollectedQuantity
                )
            }
        }
        return patchPickup(requestId, { id -> api.collectPickup(id, body) }, offline)
    }

    override suspend fun confirmDistribution(
        requestId: String,
        input: DistributionInput
    ): AppResult<PickupRecord> {
        val offline = suspend {
            val current = cachedPickup(requestId)
            if (current == null) {
                AppResult.Failure(AppError.NotFound("Pickup is not cached."))
            } else {
                val distribution = DistributionRecord(
                    id = "local_${UUID.randomUUID()}",
                    requestId = requestId,
                    donationId = current.donationId,
                    actualReceivedQuantity = input.actualReceivedQuantity,
                    actualDistributedQuantity = input.actualDistributedQuantity,
                    beneficiariesServed = input.beneficiariesServed,
                    distributedAt = input.distributedAt,
                    location = input.location,
                    remainingQuantity = input.remainingQuantity,
                    notes = input.notes,
                    evidenceRefs = input.evidenceRefs,
                    createdAt = System.currentTimeMillis()
                )
                val local = current.copy(
                    status = PickupWorkflowStatus.DISTRIBUTED,
                    distributionConfirmedAt = input.distributedAt,
                    actualCollectedQuantity = input.actualReceivedQuantity,
                    updatedAt = System.currentTimeMillis()
                )
                dao.cacheDirtyPickup(local)
                dao.upsertPickup(
                    dao.getPickup(requestId)
                        ?.let { RoomEntityMapper.mergeDistribution(it, distribution) }
                        ?: RoomEntityMapper.toEntity(local)
                )
                dao.enqueuePickupOperation(local, SyncOperationType.DISTRIBUTE)
                emitPickup(local)
                emitDistribution(distribution)
                AppResult.Success(local)
            }
        }
        if (!networkMonitor.isOnline.value) return offline()
        return when (val idResult = findPickupId(requestId)) {
            is AppResult.Failure -> if (idResult.error is AppError.Network) {
                offline()
            } else {
                AppResult.Failure(idResult.error)
            }

            is AppResult.Success -> {
                val body = ApiMappers.toDistributionBody(idResult.data, input)
                when (val result = executeApi { api.createDistribution(body) }) {
                    is AppResult.Success -> {
                        val distribution = ApiMappers.toDistribution(result.data.distribution)
                        val pickupDto = result.data.pickup ?: flattenedPickup(result.data)
                        val record = ApiMappers.toPickup(pickupDto)
                        dao.cachePickup(record)
                        dao.upsertPickup(
                            dao.getPickup(requestId)
                                ?.let { RoomEntityMapper.mergeDistribution(it, distribution) }
                                ?: RoomEntityMapper.toEntity(record)
                        )
                        emitPickup(
                            record.copy(
                                status = PickupWorkflowStatus.DISTRIBUTED,
                                distributionConfirmedAt = distribution.distributedAt
                            )
                        )
                        emitDistribution(distribution)
                        AppResult.Success(record)
                    }

                    is AppResult.Failure -> result.error.onNetworkFailure(offline)
                }
            }
        }
    }

    override suspend fun complete(requestId: String): AppResult<PickupRecord> {
        val offline = suspend {
            updateCached(requestId, SyncOperationType.COMPLETE_PICKUP) { record ->
                record.copy(
                    status = PickupWorkflowStatus.COMPLETED,
                    completedAt = System.currentTimeMillis()
                )
            }
        }
        val body = buildJsonObject { }
        return patchPickup(requestId, { id -> api.completePickup(id, body) }, offline)
    }

    override suspend fun recordException(
        requestId: String,
        reason: PickupExceptionReason,
        note: String?
    ): AppResult<PickupRecord> {
        val body = buildJsonObject {
            put("reason", reason.name)
            note?.let { put("note", it) }
        }
        val offline = suspend {
            updateCached(requestId, SyncOperationType.RECORD_EXCEPTION) { record ->
                record.copy(
                    status = statusForException(reason),
                    exceptionReason = reason,
                    exceptionNote = note,
                    updatedAt = System.currentTimeMillis()
                )
            }
        }
        return patchPickup(requestId, { id -> api.recordPickupException(id, body) }, offline)
    }

    private suspend fun findPickupId(requestId: String): AppResult<String> {
        val cached: suspend () -> AppResult<String> = {
            if (dao.getPickup(requestId) != null) {
                AppResult.Success(requestId)
            } else {
                AppResult.Failure(AppError.NotFound("Pickup is not cached."))
            }
        }
        if (!networkMonitor.isOnline.value) return cached()
        return when (val result = executeApi { api.getMyPickups(pageSize = 100) }) {
            is AppResult.Success -> {
                result.data.items.map(ApiMappers::toPickup).forEach { record ->
                    dao.cachePickup(record)
                }
                result.data.items.firstOrNull { it.requestId == requestId }
                    ?.id?.let { AppResult.Success(it) } ?: cached()
            }

            is AppResult.Failure -> result.error.onNetworkFailure(cached)
        }
    }

    private suspend fun patchPickup(
        requestId: String,
        call: suspend (String) -> Response<ApiPickupDto>,
        offline: suspend () -> AppResult<PickupRecord>
    ): AppResult<PickupRecord> {
        if (!networkMonitor.isOnline.value) return offline()
        return when (val idResult = findPickupId(requestId)) {
            is AppResult.Failure -> if (idResult.error is AppError.Network) {
                offline()
            } else {
                AppResult.Failure(idResult.error)
            }

            is AppResult.Success -> when (val result = executeApi { call(idResult.data) }) {
                is AppResult.Success -> cacheRemote(result.data)
                is AppResult.Failure -> result.error.onNetworkFailure(offline)
            }
        }
    }

    private suspend fun cacheRemote(dto: ApiPickupDto): AppResult<PickupRecord> {
        val record = ApiMappers.toPickup(dto)
        dao.cachePickup(record)
        emitPickup(record)
        return AppResult.Success(record)
    }

    private suspend fun updateCached(
        requestId: String,
        type: SyncOperationType,
        transform: (PickupRecord) -> PickupRecord
    ): AppResult<PickupRecord> {
        val current = cachedPickup(requestId)
            ?: return AppResult.Failure(AppError.NotFound("Pickup is not cached."))
        return saveDirty(transform(current).copy(updatedAt = System.currentTimeMillis()), type)
    }

    private suspend fun saveDirty(
        record: PickupRecord,
        type: SyncOperationType
    ): AppResult<PickupRecord> {
        dao.cacheDirtyPickup(record)
        dao.enqueuePickupOperation(record, type)
        emitPickup(record)
        return AppResult.Success(record)
    }

    private suspend fun cachedPickup(requestId: String): PickupRecord? =
        dao.getPickup(requestId)?.let(RoomEntityMapper::toDomain)

    private fun emitPickup(record: PickupRecord) {
        _pickups.value = (_pickups.value.filterNot { it.requestId == record.requestId } + record)
            .sortedBy { it.createdAt }
    }

    private fun emitDistribution(record: DistributionRecord) {
        _distributions.value =
            (_distributions.value.filterNot { it.requestId == record.requestId } + record)
                .sortedByDescending { it.distributedAt }
    }

    private fun distributionFrom(dto: ApiPickupDto, record: PickupRecord): DistributionRecord =
        ApiMappers.toDistribution(
            ApiDistributionDto(
                id = "dist_${dto.id}",
                requestId = dto.requestId,
                donationId = dto.donationId,
                ngoId = dto.ngoId.orEmpty(),
                actualReceivedQuantity = dto.actualReceivedQuantity
                    ?: dto.actualCollectedQuantity ?: 0,
                actualDistributedQuantity = dto.actualDistributedQuantity ?: 0,
                beneficiariesServed = dto.beneficiariesServed ?: 0,
                remainingQuantity = dto.remainingDistributionQuantity ?: 0,
                location = dto.distributionLocation.orEmpty(),
                notes = dto.distributionNotes,
                evidenceRefs = dto.evidenceRefs,
                distributedAt = dto.distributionConfirmedAt ?: dto.completedAt
                    ?: "1970-01-01T00:00:00Z",
                createdAt = dto.createdAt
            )
        ).copy(requestId = record.requestId, donationId = record.donationId)

    private fun flattenedPickup(response: ApiDistributionResponse): ApiPickupDto {
        val distribution = response.distribution
        return ApiPickupDto(
            id = response.pickupId ?: "pickup_${distribution.id}",
            requestId = response.requestId ?: distribution.requestId,
            donationId = response.donationId ?: distribution.donationId,
            donorId = response.donorId,
            ngoId = response.ngoId ?: distribution.ngoId,
            scheduledAt = response.scheduledAt ?: response.createdAt ?: "1970-01-01T00:00:00Z",
            contactPerson = response.contactPerson.orEmpty(),
            collectionInstructions = response.collectionInstructions.orEmpty(),
            volunteerName = response.volunteerName,
            volunteerPhone = response.volunteerPhone,
            expectedQuantity = response.expectedQuantity,
            status = response.pickupStatus ?: response.status,
            ngoReadyAt = response.ngoReadyAt,
            donorReadyAt = response.donorReadyAt,
            collectedAt = response.collectedAt,
            actualCollectedQuantity = response.actualCollectedQuantity,
            quantityDiscrepancy = response.quantityDiscrepancy,
            discrepancyReason = response.discrepancyReason,
            exceptionReason = response.exceptionReason,
            exceptionNote = response.exceptionNote,
            distributionConfirmedAt = response.distributionConfirmedAt ?: distribution.distributedAt,
            actualReceivedQuantity = response.actualReceivedQuantity
                ?: distribution.actualReceivedQuantity,
            actualDistributedQuantity = response.actualDistributedQuantity
                ?: distribution.actualDistributedQuantity,
            beneficiariesServed = response.beneficiariesServed ?: distribution.beneficiariesServed,
            distributionLocation = response.distributionLocation ?: distribution.location,
            distributionNotes = response.distributionNotes ?: distribution.notes,
            remainingDistributionQuantity = response.remainingDistributionQuantity
                ?: distribution.remainingQuantity,
            evidenceRefs = response.evidenceRefs.ifEmpty { distribution.evidenceRefs },
            completedAt = response.completedAt,
            history = response.history,
            createdAt = response.createdAt ?: distribution.createdAt,
            updatedAt = response.updatedAt
        )
    }

    private fun statusForException(reason: PickupExceptionReason): PickupWorkflowStatus =
        when (reason) {
            PickupExceptionReason.MISSED_PICKUP -> PickupWorkflowStatus.MISSED
            PickupExceptionReason.CANCELLED_PICKUP -> PickupWorkflowStatus.CANCELLED
            PickupExceptionReason.DONOR_UNAVAILABLE -> PickupWorkflowStatus.DONOR_UNAVAILABLE
            PickupExceptionReason.NGO_UNABLE_TO_COLLECT -> PickupWorkflowStatus.NGO_UNABLE_TO_COLLECT
            PickupExceptionReason.SAFETY_REJECTED -> PickupWorkflowStatus.SAFETY_REJECTED
        }

    private fun stageFrom(value: String): WorkflowStage {
        val normalized = value.trim().uppercase(Locale.US)
        return runCatching { WorkflowStage.valueOf(normalized) }.getOrElse {
            when (normalized) {
                "COLLECTED" -> WorkflowStage.FOOD_COLLECTED
                "DISTRIBUTED" -> WorkflowStage.DISTRIBUTION_CONFIRMED
                "SCHEDULED" -> WorkflowStage.PICKUP_SCHEDULED
                else -> WorkflowStage.PICKUP_SCHEDULED
            }
        }
    }
}
