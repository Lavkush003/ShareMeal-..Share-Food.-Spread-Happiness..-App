package com.sharemeal.app.data.api

import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.core.session.SessionManager
import com.sharemeal.app.data.local.database.FoodDonationEntity
import com.sharemeal.app.data.local.database.RoomEntityMapper
import com.sharemeal.app.data.local.database.ShareMealDao
import com.sharemeal.app.data.local.database.SyncMetadata
import com.sharemeal.app.data.local.database.UserEntity
import com.sharemeal.app.domain.model.AccountStatus
import com.sharemeal.app.domain.model.Address
import com.sharemeal.app.domain.model.AppNotification
import com.sharemeal.app.domain.model.AuthSession
import com.sharemeal.app.domain.model.DonationQuantityUnit
import com.sharemeal.app.domain.model.DonationRequest
import com.sharemeal.app.domain.model.DonationRequestStatus
import com.sharemeal.app.domain.model.DonationStatus
import com.sharemeal.app.domain.model.FoodCategory
import com.sharemeal.app.domain.model.FoodClassification
import com.sharemeal.app.domain.model.FoodDonation
import com.sharemeal.app.domain.model.NgoVerificationSubmission
import com.sharemeal.app.domain.model.PendingOperation
import com.sharemeal.app.domain.model.PickupRecord
import com.sharemeal.app.domain.model.ProfileUpdate
import com.sharemeal.app.domain.model.SyncOperationType
import com.sharemeal.app.domain.model.SyncState
import com.sharemeal.app.domain.model.User
import com.sharemeal.app.domain.model.UserRole
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

internal suspend fun requireSession(sessionManager: SessionManager): AppResult<AuthSession> {
    val session = sessionManager.session.value
        ?: sessionManager.restoreSession()
        ?: return AppResult.Failure(AppError.Unauthorized())
    return AppResult.Success(session)
}

internal suspend fun <T> AppError.onNetworkFailure(
    offline: suspend () -> AppResult<T>
): AppResult<T> = if (this is AppError.Network) offline() else AppResult.Failure(this)

internal fun isUnavailable(error: AppError.Unknown): Boolean {
    val message = error.message.orEmpty().lowercase(Locale.US)
    return message.contains("unavailable") || message.contains("not configured") ||
        message.contains("503")
}

internal fun profileBody(update: ProfileUpdate) = buildJsonObject {
    put("displayName", update.displayName)
    put("mobile", update.mobile)
    update.organizationName?.let {
        put("organizationName", it)
        put("ngoName", it)
    }
    update.donorCategory?.let { put("donorCategory", it.name) }
    put(
        "address",
        buildJsonObject {
            put("line1", update.address.line1)
            put("city", update.address.city)
            put("state", update.address.state)
            put("pinCode", update.address.pinCode)
        }
    )
    update.contactPersonName?.let { put("contactPersonName", it) }
    update.operatingArea?.let { put("operatingArea", it) }
    update.estimatedDistributionCapacity?.let { put("estimatedDistributionCapacity", it) }
}

internal fun verificationBody(submission: NgoVerificationSubmission) = buildJsonObject {
    put("documentInfo", submission.documentInfo)
    put(
        "documentRefs",
        buildJsonArray {
            submission.documents.forEach { document ->
                add(document.remoteUrl ?: document.localUri ?: document.id)
            }
        }
    )
}

internal fun addressBody(address: Address) = buildJsonObject {
    put("line1", address.line1)
    put("city", address.city)
    put("state", address.state)
    put("pinCode", address.pinCode)
}

internal fun dirtySync(): SyncMetadata = SyncMetadata(
    serverId = null,
    serverUpdatedAt = null,
    syncState = SyncState.PENDING.name,
    isDirty = true
)

internal suspend fun ShareMealDao.cacheUser(user: User) {
    upsertUser(RoomEntityMapper.toEntity(user))
    user.donorProfile?.let { upsertDonorProfile(RoomEntityMapper.toEntity(user.id, it)) }
    user.ngoProfile?.let { upsertNgoProfile(RoomEntityMapper.toEntity(user.id, it)) }
}

internal suspend fun ShareMealDao.cacheDonations(donations: List<FoodDonation>) {
    donations.forEach { ensureUser(it.donorId) }
    upsertDonations(donations.map(RoomEntityMapper::toEntity))
}

internal suspend fun ShareMealDao.cacheRequests(requests: List<DonationRequest>) {
    requests.forEach { request ->
        ensureDonation(request.donationId)
        ensureUser(request.ngoId, UserRole.NGO)
    }
    upsertRequests(requests.map(RoomEntityMapper::toEntity))
}

internal suspend fun ShareMealDao.cacheNotifications(notifications: List<AppNotification>) {
    upsertNotifications(notifications.map(RoomEntityMapper::toEntity))
}

internal suspend fun ShareMealDao.cachePickup(record: PickupRecord) {
    ensureRequest(record.requestId, record.donationId, "")
    upsertPickup(RoomEntityMapper.toEntity(record))
}

internal suspend fun ShareMealDao.cacheDirtyDonation(donation: FoodDonation) {
    ensureUser(donation.donorId)
    upsertDonation(RoomEntityMapper.toEntity(donation).copy(sync = dirtySync()))
}

internal suspend fun ShareMealDao.cacheDirtyRequest(request: DonationRequest) {
    ensureDonation(request.donationId)
    ensureUser(request.ngoId, UserRole.NGO)
    upsertRequest(RoomEntityMapper.toEntity(request).copy(sync = dirtySync()))
}

internal suspend fun ShareMealDao.cacheDirtyPickup(record: PickupRecord) {
    ensureRequest(record.requestId, record.donationId, "")
    upsertPickup(RoomEntityMapper.toEntity(record).copy(sync = dirtySync()))
}

internal suspend fun ShareMealDao.enqueueDonationCreated(donation: FoodDonation) {
    insertPendingOperation(
        RoomEntityMapper.toEntity(
            PendingOperation.create(
                type = SyncOperationType.CREATE_DONATION,
                entityType = "donation",
                entityId = donation.id,
                path = "donations",
                method = "POST",
                payloadJson = buildJsonObject {
                    put("id", donation.id)
                    put("title", donation.title)
                    put("quantity", donation.quantity)
                    put("pickupDeadline", donation.pickupDeadline)
                }.toString(),
                idempotencyKey = donation.id
            )
        )
    )
}

internal suspend fun ShareMealDao.enqueueDonationUpdate(donation: FoodDonation) {
    insertPendingOperation(
        RoomEntityMapper.toEntity(
            PendingOperation.create(
                type = SyncOperationType.CREATE_DONATION,
                entityType = "donation",
                entityId = donation.id,
                path = "donations/${donation.id}",
                method = "PUT",
                payloadJson = buildJsonObject {
                    put("id", donation.id)
                    put("remainingQuantity", donation.remainingQuantity)
                    put("status", donation.status.name)
                }.toString(),
                idempotencyKey = "donation_${donation.id}_${donation.remainingQuantity}_${donation.status.name}"
            )
        )
    )
}

internal suspend fun ShareMealDao.enqueueRequestOperation(
    request: DonationRequest,
    type: SyncOperationType
) {
    insertPendingOperation(
        RoomEntityMapper.toEntity(
            PendingOperation.create(
                type = type,
                entityType = "request",
                entityId = request.id,
                path = when (type) {
                    SyncOperationType.SUBMIT_REQUEST -> "requests"
                    SyncOperationType.APPROVE_REQUEST -> "requests/${request.id}/approve"
                    SyncOperationType.REJECT_REQUEST -> "requests/${request.id}/reject"
                    SyncOperationType.CANCEL_REQUEST -> "requests/${request.id}/cancel"
                    SyncOperationType.SCHEDULE_PICKUP -> "requests/${request.id}/schedule"
                    else -> "requests/${request.id}"
                },
                method = if (type == SyncOperationType.SUBMIT_REQUEST) "POST" else "PATCH",
                payloadJson = buildJsonObject {
                    put("id", request.id)
                    put("donationId", request.donationId)
                    put("status", request.status.name)
                    request.approvedQuantity?.let { put("approvedQuantity", it) }
                    request.pickupScheduledTime?.let { put("pickupScheduledTime", it) }
                }.toString(),
                idempotencyKey = request.idempotencyKey ?: request.id
            )
        )
    )
}

internal suspend fun ShareMealDao.enqueuePickupOperation(
    record: PickupRecord,
    type: SyncOperationType
) {
    insertPendingOperation(
        RoomEntityMapper.toEntity(
            PendingOperation.create(
                type = type,
                entityType = "pickup",
                entityId = record.requestId,
                path = "pickups/${record.requestId}/${pickupPathSegment(type)}",
                method = "POST",
                payloadJson = buildJsonObject {
                    put("requestId", record.requestId)
                    put("status", record.status.name)
                    put("scheduledAt", record.schedule.scheduledAt)
                }.toString(),
                idempotencyKey = "pickup_${record.requestId}_${type.name}"
            )
        )
    )
}

internal suspend fun ShareMealDao.enqueueProfileOperation(user: User) {
    insertPendingOperation(
        RoomEntityMapper.toEntity(
            PendingOperation.create(
                type = SyncOperationType.UPDATE_PROFILE,
                entityType = "profile",
                entityId = user.id,
                path = "users/${user.id}/profile",
                method = "PATCH",
                payloadJson = buildJsonObject {
                    put("id", user.id)
                    put("displayName", user.displayName)
                }.toString(),
                idempotencyKey = "profile_${user.id}_${user.displayName}"
            )
        )
    )
}

private fun pickupPathSegment(type: SyncOperationType): String = when (type) {
    SyncOperationType.SCHEDULE_PICKUP -> "schedule"
    SyncOperationType.NGO_READY -> "ngo-ready"
    SyncOperationType.DONOR_READY -> "donor-ready"
    SyncOperationType.COLLECT -> "collect"
    SyncOperationType.DISTRIBUTE -> "distribute"
    SyncOperationType.COMPLETE_PICKUP -> "complete"
    SyncOperationType.RECORD_EXCEPTION -> "exception"
    else -> "status"
}

private suspend fun ShareMealDao.ensureUser(
    userId: String,
    role: UserRole = UserRole.DONOR
) {
    val id = userId.ifBlank { "unknown_${role.name.lowercase(Locale.US)}" }
    if (getUser(id) != null) return
    upsertUser(
        UserEntity(
            id = id,
            email = "",
            mobile = "",
            role = role.name,
            displayName = "",
            createdAt = 0L
        )
    )
}

private suspend fun ShareMealDao.ensureDonation(donationId: String) {
    val id = donationId.ifBlank { "unknown_donation" }
    if (getDonation(id) != null) return
    val donorId = "unknown_donor"
    ensureUser(donorId)
    upsertDonation(
        FoodDonationEntity(
            id = id,
            donorId = donorId,
            title = "",
            description = "",
            category = FoodCategory.OTHER.name,
            images = emptyList(),
            quantity = 0,
            quantityUnit = DonationQuantityUnit.OTHER.name,
            customQuantityUnit = null,
            classification = FoodClassification.OTHER.name,
            preparedAt = 0L,
            pickupWindowStart = 0L,
            pickupDeadline = 0L,
            storageConditions = "",
            packaging = "",
            allergenInformation = "",
            foodConditionDeclared = false,
            pickupAddress = "",
            city = "",
            state = "",
            pinCode = "",
            contactPerson = "",
            contactPhone = "",
            specialInstructions = null,
            status = DonationStatus.PUBLISHED.name,
            remainingQuantity = 0,
            createdAt = 0L
        )
    )
}

private suspend fun ShareMealDao.ensureRequest(
    requestId: String,
    donationId: String,
    ngoId: String
) {
    val id = requestId.ifBlank { "unknown_request" }
    if (getRequest(id) != null) return
    val donation = donationId.ifBlank { "unknown_donation" }
    val ngo = ngoId.ifBlank { "unknown_ngo" }
    ensureDonation(donation)
    ensureUser(ngo, UserRole.NGO)
    upsertRequest(
        com.sharemeal.app.data.local.database.DonationRequestEntity(
            id = id,
            donationId = donation,
            ngoId = ngo,
            ngoName = "",
            requestedQuantity = 0,
            status = DonationRequestStatus.PENDING.name,
            requestedAt = 0L,
            pickupScheduledTime = null,
            completedAt = null,
            notes = null,
            approvedQuantity = null,
            peopleToServe = null,
            expectedPickupAt = null,
            donorId = null,
            donationTitle = null,
            rejectionReason = null,
            idempotencyKey = null,
            updatedAt = null
        )
    )
}

internal fun accountStatusFrom(value: String?): AccountStatus =
    runCatching { value?.let(AccountStatus::valueOf) }.getOrNull() ?: AccountStatus.ACTIVE
