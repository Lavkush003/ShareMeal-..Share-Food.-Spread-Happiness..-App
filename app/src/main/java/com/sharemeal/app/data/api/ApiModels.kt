package com.sharemeal.app.data.api

import com.sharemeal.app.core.media.ImageReference
import com.sharemeal.app.core.validation.AuthValidator
import com.sharemeal.app.domain.model.AccountStatus
import com.sharemeal.app.domain.model.Address
import com.sharemeal.app.domain.model.AppNotification
import com.sharemeal.app.domain.model.AppNotificationType
import com.sharemeal.app.domain.model.DistributionInput
import com.sharemeal.app.domain.model.DistributionRecord
import com.sharemeal.app.domain.model.DonationDraft
import com.sharemeal.app.domain.model.DonationQuantityUnit
import com.sharemeal.app.domain.model.DonationRequest
import com.sharemeal.app.domain.model.DonationRequestStatus
import com.sharemeal.app.domain.model.DonationStatus
import com.sharemeal.app.domain.model.DonorCategory
import com.sharemeal.app.domain.model.DonorProfile
import com.sharemeal.app.domain.model.DonorRegistrationRequest
import com.sharemeal.app.domain.model.DonorVerificationCategory
import com.sharemeal.app.domain.model.DonorVerificationStatus
import com.sharemeal.app.domain.model.FoodCategory
import com.sharemeal.app.domain.model.FoodClassification
import com.sharemeal.app.domain.model.FoodDonation
import com.sharemeal.app.domain.model.GeoPoint
import com.sharemeal.app.domain.model.NgoProfile
import com.sharemeal.app.domain.model.NgoRegistrationRequest
import com.sharemeal.app.domain.model.NgoVerificationSnapshot
import com.sharemeal.app.domain.model.NgoVerificationStatus
import com.sharemeal.app.domain.model.PickupExceptionReason
import com.sharemeal.app.domain.model.PickupRecord
import com.sharemeal.app.domain.model.PickupSchedule
import com.sharemeal.app.domain.model.PickupWorkflowStatus
import com.sharemeal.app.domain.model.SafetyReport
import com.sharemeal.app.domain.model.SafetyReportAuditEntry
import com.sharemeal.app.domain.model.SafetyReportReason
import com.sharemeal.app.domain.model.SafetyReportStatus
import com.sharemeal.app.domain.model.User
import com.sharemeal.app.domain.model.UserRole
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
data class ApiUser(
    val id: String,
    val email: String,
    val phone: String,
    val displayName: String,
    val role: String,
    val accountStatus: String,
    val createdAt: String,
    val updatedAt: String? = null,
    val lastLoginAt: String? = null
)

@Serializable
data class ApiTokenPair(
    val accessToken: String,
    val refreshToken: String,
    val expiresIn: Long? = null
)

@Serializable
data class ApiAuthResponse(
    val user: ApiUser,
    val tokens: ApiTokenPair
)

@Serializable
data class AuthMeResponse(
    val user: ApiUser,
    val profile: JsonObject? = null,
    val verification: JsonObject? = null
)

@Serializable
data class ApiPaginated<T>(
    val items: List<T>,
    val page: Int,
    val pageSize: Int,
    val total: Int
)

@Serializable
data class ApiDonationDto(
    val id: String,
    val donorId: String,
    val title: String,
    val description: String,
    val category: String,
    val images: List<String> = emptyList(),
    val quantity: Int,
    val quantityUnit: String,
    val customQuantityUnit: String? = null,
    val remainingQuantity: Int,
    val classification: String,
    val preparedAt: String,
    val pickupWindowStart: String,
    val pickupDeadline: String,
    val storageConditions: String,
    val packaging: String,
    val allergenInformation: String,
    val foodConditionDeclared: Boolean,
    val address: ApiAddress,
    val contactPerson: String,
    val contactPhone: String,
    val specialInstructions: String? = null,
    val status: String,
    val safetyHold: Boolean = false,
    val isUrgent: Boolean = false,
    val location: ApiGeoLocation? = null,
    val createdAt: String,
    val updatedAt: String? = null
)

@Serializable
data class ApiAddress(
    val line1: String,
    val city: String,
    val state: String,
    val pinCode: String,
    val latitude: Double? = null,
    val longitude: Double? = null
)

@Serializable
data class ApiGeoLocation(
    val type: String? = null,
    val coordinates: List<Double> = emptyList()
)

@Serializable
data class ApiRequestDto(
    val id: String,
    val donationId: String,
    val ngoId: String,
    val donorId: String? = null,
    val requestedQuantity: Int,
    val approvedQuantity: Int? = null,
    val peopleToServe: Int? = null,
    val expectedPickupAt: String? = null,
    val notes: String? = null,
    val status: String,
    val rejectionReason: String? = null,
    val idempotencyKey: String? = null,
    val pickupScheduledTime: String? = null,
    val completedAt: String? = null,
    val createdAt: String,
    val updatedAt: String? = null
)

@Serializable
data class ApiPickupDto(
    val id: String,
    val requestId: String,
    val donationId: String,
    val donorId: String? = null,
    val ngoId: String? = null,
    val scheduledAt: String,
    val contactPerson: String,
    val collectionInstructions: String,
    val volunteerName: String? = null,
    val volunteerPhone: String? = null,
    val expectedQuantity: Int? = null,
    val status: String,
    val ngoReadyAt: String? = null,
    val donorReadyAt: String? = null,
    val collectedAt: String? = null,
    val actualCollectedQuantity: Int? = null,
    val quantityDiscrepancy: Int? = null,
    val discrepancyReason: String? = null,
    val exceptionReason: String? = null,
    val exceptionNote: String? = null,
    val distributionConfirmedAt: String? = null,
    val actualReceivedQuantity: Int? = null,
    val actualDistributedQuantity: Int? = null,
    val beneficiariesServed: Int? = null,
    val distributionLocation: String? = null,
    val distributionNotes: String? = null,
    val remainingDistributionQuantity: Int? = null,
    val evidenceRefs: List<String> = emptyList(),
    val completedAt: String? = null,
    val history: List<ApiPickupEventDto> = emptyList(),
    val createdAt: String,
    val updatedAt: String? = null
)

@Serializable
data class ApiPickupEventDto(
    val _id: String? = null,
    val status: String,
    val stage: String? = null,
    val actorId: String? = null,
    val actorRole: String? = null,
    val note: String? = null,
    val quantity: Int? = null,
    val at: String
)

@Serializable
data class ApiDistributionDto(
    val id: String,
    val requestId: String,
    val donationId: String,
    val ngoId: String,
    val actualReceivedQuantity: Int,
    val actualDistributedQuantity: Int,
    val beneficiariesServed: Int,
    val remainingQuantity: Int,
    val location: String,
    val notes: String? = null,
    val evidenceRefs: List<String> = emptyList(),
    val distributedAt: String,
    val createdAt: String,
    val updatedAt: String? = null
)

@Serializable
data class ApiDistributionResponse(
    val status: String,
    val distribution: ApiDistributionDto,
    val pickup: ApiPickupDto? = null,
    val id: String? = null,
    val pickupId: String? = null,
    val pickupStatus: String? = null,
    val requestId: String? = null,
    val donationId: String? = null,
    val donorId: String? = null,
    val ngoId: String? = null,
    val scheduledAt: String? = null,
    val contactPerson: String? = null,
    val collectionInstructions: String? = null,
    val volunteerName: String? = null,
    val volunteerPhone: String? = null,
    val expectedQuantity: Int? = null,
    val ngoReadyAt: String? = null,
    val donorReadyAt: String? = null,
    val collectedAt: String? = null,
    val actualCollectedQuantity: Int? = null,
    val quantityDiscrepancy: Int? = null,
    val discrepancyReason: String? = null,
    val exceptionReason: String? = null,
    val exceptionNote: String? = null,
    val distributionConfirmedAt: String? = null,
    val completedAt: String? = null,
    val actualReceivedQuantity: Int? = null,
    val actualDistributedQuantity: Int? = null,
    val beneficiariesServed: Int? = null,
    val distributionLocation: String? = null,
    val distributionNotes: String? = null,
    val remainingDistributionQuantity: Int? = null,
    val evidenceRefs: List<String> = emptyList(),
    val history: List<ApiPickupEventDto> = emptyList(),
    val createdAt: String? = null,
    val updatedAt: String? = null
)

@Serializable
data class ApiComplaintDto(
    val id: String,
    val reporterId: String,
    val donationId: String? = null,
    val ngoId: String? = null,
    val requestId: String? = null,
    val reason: String,
    val description: String,
    val evidenceRefs: List<String> = emptyList(),
    val status: String,
    val resolution: String? = null,
    val auditHistory: List<ApiComplaintAuditDto> = emptyList(),
    val createdAt: String,
    val updatedAt: String? = null
)

@Serializable
data class ApiComplaintAuditDto(
    val _id: String? = null,
    val status: String,
    val actorId: String? = null,
    val actorRole: String? = null,
    val note: String? = null,
    val at: String
)

@Serializable
data class ApiNotificationDto(
    val id: String,
    val recipientId: String,
    val type: String,
    val title: String,
    val body: String,
    val requestId: String? = null,
    val donationId: String? = null,
    val isRead: Boolean = false,
    val readAt: String? = null,
    val createdAt: String
)

@Serializable
data class ApiNgoProfileDto(
    val _id: String? = null,
    val id: String? = null,
    val userId: String,
    val ngoName: String,
    val registrationNumber: String? = null,
    val contactPersonName: String,
    val address: ApiAddress,
    val operatingArea: String,
    val estimatedDistributionCapacity: String,
    val verificationDocumentInfo: String,
    val verificationStatus: String,
    val verificationRejectionReason: String? = null,
    val verificationSubmittedAt: String? = null,
    val verificationReviewedAt: String? = null
)

@Serializable
data class ApiDonorProfileDto(
    val fullName: String,
    val organizationName: String? = null,
    val category: String,
    val address: ApiAddress,
    val verificationCategory: String? = null,
    val verificationStatus: String? = null,
    val verificationDocumentInfo: String? = null,
    val verificationRejectionReason: String? = null,
    val verificationSubmittedAt: String? = null,
    val verificationReviewedAt: String? = null
)

@Serializable
data class ApiVerificationSnapshotDto(
    val status: String,
    val rejectionReason: String? = null,
    val documentInfo: String,
    val documentCount: Int,
    val submittedAt: String? = null,
    val reviewedAt: String? = null,
    val accountStatus: String = "ACTIVE",
    val verificationStatus: String? = null
)

@Serializable
data class ApiFoodSafetyConfigDto(
    val ruleSource: String,
    val ruleVersion: String,
    val maxHoursByStorageCondition: Map<String, Int> = emptyMap(),
    val blockedStorageTerms: List<String> = emptyList(),
    val generatedAt: String
)

@Serializable
data class ApiUploadDto(
    val storageKey: String,
    val url: String? = null,
    val mimeType: String,
    val size: Int,
    val originalName: String
)

@Serializable
data class ApiErrorDto(
    val code: String,
    val message: String,
    val details: List<ApiErrorDetailDto>? = null
)

@Serializable(with = ApiErrorDetailDtoSerializer::class)
data class ApiErrorDetailDto(
    val path: String? = null,
    val message: String? = null
)

object ApiErrorDetailDtoSerializer : KSerializer<ApiErrorDetailDto> {
    override val descriptor: kotlinx.serialization.descriptors.SerialDescriptor = buildClassSerialDescriptor("ApiErrorDetailDto")

    override fun serialize(encoder: kotlinx.serialization.encoding.Encoder, value: ApiErrorDetailDto) {
        val composite = encoder.beginStructure(descriptor)
        value.path?.let { composite.encodeStringElement(descriptor, 0, it) }
        value.message?.let { composite.encodeStringElement(descriptor, 1, it) }
        composite.endStructure(descriptor)
    }

    override fun deserialize(decoder: kotlinx.serialization.encoding.Decoder): ApiErrorDetailDto {
        val jsonInput = decoder as? JsonDecoder ?: return ApiErrorDetailDto()
        val element = jsonInput.decodeJsonElement() as? JsonObject ?: return ApiErrorDetailDto()
        val rawPath = element["path"]
        val pathStr = when (rawPath) {
            is JsonArray -> rawPath.firstOrNull()?.let { (it as? JsonPrimitive)?.content ?: it.toString() }
            is JsonPrimitive -> rawPath.content
            else -> rawPath?.toString()
        }
        val messageStr = (element["message"] as? JsonPrimitive)?.content
        return ApiErrorDetailDto(path = pathStr, message = messageStr)
    }
}

@Serializable
data class ApiErrorEnvelope(val error: ApiErrorDto)

object ApiMappers {

    fun toUser(dto: ApiUser): User = User(
        id = dto.id,
        email = dto.email,
        mobile = dto.phone,
        role = enumValue(dto.role, UserRole.DONOR),
        displayName = dto.displayName,
        createdAt = isoToMillis(dto.createdAt)
    )

    fun toUser(response: AuthMeResponse): User {
        val user = toUser(response.user)
        val verification = response.verification?.let { json ->
            runCatching { apiJson.decodeFromJsonElement<ApiVerificationSnapshotDto>(json) }.getOrNull()
        }
        return when (user.role) {
            UserRole.NGO -> user.copy(
                ngoProfile = response.profile?.let { json ->
                    runCatching { apiJson.decodeFromJsonElement<ApiNgoProfileDto>(json) }.getOrNull()
                }?.let { toNgoProfile(it, verification) }
            )

            UserRole.DONOR -> user.copy(
                donorProfile = response.profile?.let { json ->
                    runCatching { apiJson.decodeFromJsonElement<ApiDonorProfileDto>(json) }.getOrNull()
                }?.let { toDonorProfile(it, verification) }
            )
        }
    }

    fun toDonorProfile(
        dto: ApiDonorProfileDto,
        verification: ApiVerificationSnapshotDto? = null
    ): DonorProfile = DonorProfile(
        fullName = dto.fullName,
        organizationName = dto.organizationName,
        category = enumValue(dto.category, DonorCategory.OTHER),
        address = Address(
            line1 = dto.address.line1,
            city = dto.address.city,
            state = dto.address.state,
            pinCode = dto.address.pinCode
        ),
        verificationCategory = dto.verificationCategory?.let {
            enumValue<DonorVerificationCategory>(it, DonorVerificationCategory.RESTAURANT)
        },
        verificationStatus = enumValue(
            verification?.status ?: dto.verificationStatus
            ?: DonorVerificationStatus.NOT_SUBMITTED.name,
            DonorVerificationStatus.NOT_SUBMITTED
        ),
        verificationDocumentInfo = verification?.documentInfo ?: dto.verificationDocumentInfo
    )

    fun toNgoProfile(
        dto: ApiNgoProfileDto,
        verification: ApiVerificationSnapshotDto? = null
    ): NgoProfile = NgoProfile(
        ngoName = dto.ngoName,
        registrationNumber = dto.registrationNumber,
        contactPersonName = dto.contactPersonName,
        address = Address(
            line1 = dto.address.line1,
            city = dto.address.city,
            state = dto.address.state,
            pinCode = dto.address.pinCode
        ),
        operatingArea = dto.operatingArea,
        estimatedDistributionCapacity = dto.estimatedDistributionCapacity,
        verificationDocumentInfo = verification?.documentInfo ?: dto.verificationDocumentInfo,
        verificationStatus = enumValue(
            verification?.status ?: verification?.verificationStatus ?: dto.verificationStatus,
            NgoVerificationStatus.PENDING
        ),
        verificationRejectionReason = verification?.rejectionReason ?: dto.verificationRejectionReason,
        verificationSubmittedAt = (verification?.submittedAt ?: dto.verificationSubmittedAt)
            ?.let(::isoToMillis),
        verificationReviewedAt = (verification?.reviewedAt ?: dto.verificationReviewedAt)
            ?.let(::isoToMillis),
        accountStatus = enumValue(
            verification?.accountStatus ?: AccountStatus.ACTIVE.name,
            AccountStatus.ACTIVE
        )
    )

    fun toDonation(dto: ApiDonationDto): FoodDonation {
        val status = if (dto.safetyHold) {
            DonationStatus.SAFETY_HOLD
        } else {
            enumValue(dto.status, DonationStatus.PUBLISHED)
        }
        val location = dto.location?.coordinates?.let { coordinates ->
            if (coordinates.size >= 2) {
                runCatching { GeoPoint(latitude = coordinates[1], longitude = coordinates[0]) }.getOrNull()
            } else {
                null
            }
        }
        return FoodDonation(
            id = dto.id,
            donorId = dto.donorId,
            title = dto.title,
            description = dto.description,
            category = enumValue(dto.category, FoodCategory.OTHER),
            images = dto.images.map { url -> ImageReference(id = url, remoteUrl = url) },
            quantity = dto.quantity,
            quantityUnit = when (dto.quantityUnit.trim().uppercase(Locale.US)) {
                "MEALS" -> DonationQuantityUnit.MEALS
                "KG" -> DonationQuantityUnit.KILOGRAMS
                "LITRES" -> DonationQuantityUnit.LITRES
                "PACKETS" -> DonationQuantityUnit.PACKETS
                "PIECES" -> DonationQuantityUnit.PLATES
                else -> DonationQuantityUnit.OTHER
            },
            customQuantityUnit = dto.customQuantityUnit,
            classification = when (dto.classification.trim().uppercase(Locale.US)) {
                "VEGETARIAN" -> FoodClassification.VEGETARIAN
                "NON_VEGETARIAN", "EGGITARIAN" -> FoodClassification.NON_VEGETARIAN
                "VEGAN" -> FoodClassification.VEGAN
                else -> FoodClassification.OTHER
            },
            preparedAt = isoToMillis(dto.preparedAt),
            pickupWindowStart = isoToMillis(dto.pickupWindowStart),
            pickupDeadline = isoToMillis(dto.pickupDeadline),
            storageConditions = dto.storageConditions,
            packaging = dto.packaging,
            allergenInformation = dto.allergenInformation,
            foodConditionDeclared = dto.foodConditionDeclared,
            pickupAddress = dto.address.line1,
            city = dto.address.city,
            state = dto.address.state,
            pinCode = dto.address.pinCode,
            contactPerson = dto.contactPerson,
            contactPhone = dto.contactPhone,
            specialInstructions = dto.specialInstructions,
            location = location,
            status = status,
            remainingQuantity = dto.remainingQuantity,
            isUrgent = dto.isUrgent,
            createdAt = isoToMillis(dto.createdAt)
        )
    }

    fun toRequest(dto: ApiRequestDto): DonationRequest = DonationRequest(
        id = dto.id,
        donationId = dto.donationId,
        ngoId = dto.ngoId,
        ngoName = "",
        requestedQuantity = dto.requestedQuantity,
        status = enumValue(dto.status, DonationRequestStatus.PENDING),
        requestedAt = isoToMillis(dto.createdAt),
        pickupScheduledTime = dto.pickupScheduledTime?.let(::isoToMillis),
        completedAt = dto.completedAt?.let(::isoToMillis),
        notes = dto.notes,
        approvedQuantity = dto.approvedQuantity,
        peopleToServe = dto.peopleToServe,
        expectedPickupAt = dto.expectedPickupAt?.let(::isoToMillis),
        donorId = dto.donorId,
        donationTitle = null,
        rejectionReason = dto.rejectionReason,
        idempotencyKey = dto.idempotencyKey,
        updatedAt = dto.updatedAt?.let(::isoToMillis)
    )

    fun toPickup(dto: ApiPickupDto): PickupRecord = PickupRecord(
        requestId = dto.requestId,
        donationId = dto.donationId,
        schedule = PickupSchedule(
            scheduledAt = isoToMillis(dto.scheduledAt),
            contactPerson = dto.contactPerson,
            collectionInstructions = dto.collectionInstructions,
            volunteerName = dto.volunteerName.orEmpty(),
            volunteerPhone = dto.volunteerPhone.orEmpty(),
            expectedQuantity = dto.expectedQuantity ?: 0
        ),
        status = pickupStatus(dto.status),
        ngoReadyAt = dto.ngoReadyAt?.let(::isoToMillis),
        donorReadyAt = dto.donorReadyAt?.let(::isoToMillis),
        collectedAt = dto.collectedAt?.let(::isoToMillis),
        actualCollectedQuantity = dto.actualCollectedQuantity,
        quantityDiscrepancy = dto.quantityDiscrepancy,
        discrepancyReason = dto.discrepancyReason,
        exceptionReason = pickupExceptionReason(dto.exceptionReason),
        exceptionNote = dto.exceptionNote,
        distributionConfirmedAt = dto.distributionConfirmedAt?.let(::isoToMillis),
        completedAt = dto.completedAt?.let(::isoToMillis),
        createdAt = isoToMillis(dto.createdAt),
        updatedAt = isoToMillis(dto.updatedAt ?: dto.createdAt)
    )

    fun toDistribution(dto: ApiDistributionDto): DistributionRecord = DistributionRecord(
        id = dto.id,
        requestId = dto.requestId,
        donationId = dto.donationId,
        actualReceivedQuantity = dto.actualReceivedQuantity,
        actualDistributedQuantity = dto.actualDistributedQuantity,
        beneficiariesServed = dto.beneficiariesServed,
        distributedAt = isoToMillis(dto.distributedAt),
        location = dto.location,
        remainingQuantity = dto.remainingQuantity,
        notes = dto.notes,
        evidenceRefs = dto.evidenceRefs,
        createdAt = isoToMillis(dto.createdAt)
    )

    fun toComplaint(dto: ApiComplaintDto): SafetyReport = SafetyReport(
        id = dto.id,
        reporterId = dto.reporterId,
        donationId = dto.donationId,
        ngoId = dto.ngoId,
        reason = enumValue(dto.reason, SafetyReportReason.UNSAFE_FOOD),
        description = dto.description,
        evidence = dto.evidenceRefs.map { url -> ImageReference(id = url, remoteUrl = url) },
        status = enumValue(dto.status, SafetyReportStatus.OPEN),
        createdAt = isoToMillis(dto.createdAt),
        updatedAt = isoToMillis(dto.updatedAt ?: dto.createdAt),
        auditHistory = dto.auditHistory.map { audit ->
            SafetyReportAuditEntry(
                id = audit._id.orEmpty(),
                status = enumValue(audit.status, SafetyReportStatus.OPEN),
                note = audit.note.orEmpty(),
                actorRole = audit.actorRole.orEmpty(),
                timestamp = isoToMillis(audit.at)
            )
        }
    )

    fun toNotification(dto: ApiNotificationDto): AppNotification = AppNotification(
        id = dto.id,
        recipientId = dto.recipientId,
        type = notificationType(dto.type),
        title = dto.title,
        body = dto.body,
        requestId = dto.requestId,
        donationId = dto.donationId,
        createdAt = isoToMillis(dto.createdAt),
        isRead = dto.isRead
    )

    fun toVerificationSnapshot(dto: ApiVerificationSnapshotDto): NgoVerificationSnapshot =
        NgoVerificationSnapshot(
            status = enumValue(dto.status, NgoVerificationStatus.NOT_SUBMITTED),
            rejectionReason = dto.rejectionReason,
            documentInfo = dto.documentInfo,
            documentCount = dto.documentCount,
            submittedAt = dto.submittedAt?.let(::isoToMillis),
            reviewedAt = dto.reviewedAt?.let(::isoToMillis),
            accountStatus = enumValue(dto.accountStatus, AccountStatus.ACTIVE)
        )

    fun isoToMillis(value: String?): Long {
        val text = value?.trim().orEmpty()
        if (text.isBlank()) return 0L
        text.toLongOrNull()?.let { return it }
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSS",
            "yyyy-MM-dd'T'HH:mm:ss"
        )
        for (pattern in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = UTC_TIME_ZONE
                    isLenient = false
                }.parse(text)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return 0L
    }

    fun toDonationBody(draft: DonationDraft): JsonObject = buildJsonObject {
        put("title", draft.title)
        put("description", draft.description)
        put("category", backendCategory(draft.category))
        put("images", buildJsonArray {
            draft.images.forEach { image -> add(imageRef(image)) }
        })
        put("quantity", draft.quantity)
        put("quantityUnit", backendQuantityUnit(draft.quantityUnit))
        draft.customQuantityUnit?.let { put("customQuantityUnit", it) }
        put("classification", backendClassification(draft.classification))
        put("preparedAt", millisToIso(draft.preparedAt))
        put("pickupWindowStart", millisToIso(draft.pickupWindowStart))
        put("pickupDeadline", millisToIso(draft.pickupDeadline))
        put("storageConditions", draft.storageConditions)
        put("packaging", draft.packaging)
        put("allergenInformation", draft.allergenInformation)
        put("foodConditionDeclared", draft.foodConditionDeclared)
        put(
            "address",
            addressBody(
                Address(
                    line1 = draft.pickupAddress,
                    city = draft.city,
                    state = draft.state,
                    pinCode = draft.pinCode
                )
            )
        )
        put("contactPerson", draft.contactPerson)
        put("contactPhone", draft.contactPhone)
        draft.specialInstructions?.let { put("specialInstructions", it) }
        put("isUrgent", draft.isUrgent)
    }

    fun toRequestBody(
        donationId: String,
        requestedQuantity: Int,
        peopleToServe: Int,
        expectedPickupAt: Long,
        notes: String?
    ): JsonObject = buildJsonObject {
        put("donationId", donationId)
        put("requestedQuantity", requestedQuantity)
        put("peopleToServe", peopleToServe)
        put("expectedPickupAt", millisToIso(expectedPickupAt))
        notes?.let { put("notes", it) }
    }

    fun toApprovalBody(approvedQuantity: Int, pickupScheduledTime: Long?): JsonObject =
        buildJsonObject {
            put("approvedQuantity", approvedQuantity)
            pickupScheduledTime?.let { put("pickupScheduledTime", millisToIso(it)) }
        }

    fun toLoginBody(email: String, password: String, rememberSession: Boolean): JsonObject =
        buildJsonObject {
            put("email", email)
            put("password", password)
            put("rememberSession", rememberSession)
        }

    fun toRegisterDonorBody(request: DonorRegistrationRequest): JsonObject = buildJsonObject {
        put("role", "DONOR")
        put("email", request.email)
        put("password", request.password)
        put("displayName", request.fullName)
        put("fullName", request.fullName)
        put("organizationName", request.organizationName ?: "")
        put("phone", AuthValidator.normalizeMobile(request.mobile))
        put("category", backendDonorCategory(request.category))
        put("address", addressBody(request.address))
        request.verificationCategory?.let { put("verificationCategory", it.name) }
        put("verificationDocumentInfo", request.verificationDocumentInfo ?: "")
    }

    fun toRegisterNgoBody(request: NgoRegistrationRequest): JsonObject = buildJsonObject {
        put("role", "NGO")
        put("email", request.email)
        put("password", request.password)
        put("displayName", request.ngoName)
        put("ngoName", request.ngoName)
        put("registrationNumber", request.registrationNumber ?: "")
        put("contactPersonName", request.contactPersonName)
        put("phone", AuthValidator.normalizeMobile(request.mobile))
        put("address", addressBody(request.address))
        put("operatingArea", request.operatingArea)
        put("estimatedDistributionCapacity", request.estimatedDistributionCapacity)
        put("verificationDocumentInfo", request.verificationDocumentInfo)
    }

    fun toComplaintBody(
        reason: SafetyReportReason,
        description: String,
        donationId: String?,
        ngoId: String?,
        evidence: List<ImageReference>
    ): JsonObject = buildJsonObject {
        put("reason", reason.name)
        put("description", description)
        donationId?.let { put("donationId", it) }
        ngoId?.let { put("ngoId", it) }
        put("evidenceRefs", buildJsonArray {
            evidence.forEach { image -> add(imageRef(image)) }
        })
    }

    fun toPickupBody(requestId: String, schedule: PickupSchedule): JsonObject = buildJsonObject {
        put("requestId", requestId)
        put("scheduledAt", millisToIso(schedule.scheduledAt))
        put("contactPerson", schedule.contactPerson)
        put("collectionInstructions", schedule.collectionInstructions)
        put("volunteerName", schedule.volunteerName)
        put("volunteerPhone", schedule.volunteerPhone)
        put("expectedQuantity", schedule.expectedQuantity)
    }

    fun toDistributionBody(pickupId: String, input: DistributionInput): JsonObject =
        buildJsonObject {
            put("pickupId", pickupId)
            put("actualReceivedQuantity", input.actualReceivedQuantity)
            put("actualDistributedQuantity", input.actualDistributedQuantity)
            put("beneficiariesServed", input.beneficiariesServed)
            put("distributedAt", millisToIso(input.distributedAt))
            put("location", input.location)
            put("remainingQuantity", input.remainingQuantity)
            input.notes?.let { put("notes", it) }
            put("evidenceRefs", buildJsonArray {
                input.evidenceRefs.forEach { reference -> add(reference) }
            })
        }

    private val UTC_TIME_ZONE: TimeZone = TimeZone.getTimeZone("UTC")

    private inline fun <reified E : Enum<E>> enumValue(value: String?, fallback: E): E {
        val raw = value?.trim()?.uppercase(Locale.US) ?: return fallback
        return enumValues<E>().firstOrNull { it.name == raw } ?: fallback
    }

    private fun pickupStatus(value: String): PickupWorkflowStatus = when (value.trim().uppercase(Locale.US)) {
        "READY", "IN_PROGRESS" -> PickupWorkflowStatus.DONOR_READY
        "FAILED" -> PickupWorkflowStatus.MISSED
        else -> enumValue(value, PickupWorkflowStatus.SCHEDULED)
    }

    private fun pickupExceptionReason(value: String?): PickupExceptionReason? =
        when (value?.trim()?.uppercase(Locale.US)) {
            "MISSED_PICKUP", "MISSED" -> PickupExceptionReason.MISSED_PICKUP
            "CANCELLED_PICKUP", "CANCELLED", "QUANTITY_MISMATCH" -> PickupExceptionReason.CANCELLED_PICKUP
            "DONOR_UNAVAILABLE" -> PickupExceptionReason.DONOR_UNAVAILABLE
            "NGO_UNABLE_TO_COLLECT", "VEHICLE_FAILURE", "ADDRESS_ISSUE" ->
                PickupExceptionReason.NGO_UNABLE_TO_COLLECT
            "SAFETY_REJECTED", "SAFETY_CONCERN", "QUALITY_CONCERN" -> PickupExceptionReason.SAFETY_REJECTED
            else -> null
        }

    private fun notificationType(value: String): AppNotificationType =
        when (value.trim().uppercase(Locale.US)) {
            "NEW_DONATION_REQUEST" -> AppNotificationType.NEW_REQUEST
            "PICKUP_COLLECTED", "COLLECTION_CONFIRMED" -> AppNotificationType.PICKUP_COLLECTED
            "PICKUP_REMINDER", "DEADLINE_APPROACHING" -> AppNotificationType.PICKUP_REMINDER
            "NGO_VERIFICATION_APPROVED", "NGO_VERIFICATION_REJECTED", "ACCOUNT_SUSPENDED" ->
                AppNotificationType.NGO_VERIFICATION_UPDATE
            "SAFETY_ALERT", "SAFETY_REPORT_UPDATE" -> AppNotificationType.SAFETY_ALERT
            else -> enumValue(value, AppNotificationType.NEW_REQUEST)
        }

    private fun backendCategory(category: FoodCategory): String = when (category) {
        FoodCategory.BEVERAGES, FoodCategory.GRAINS -> FoodCategory.OTHER.name
        else -> category.name
    }

    private fun backendQuantityUnit(unit: DonationQuantityUnit): String = when (unit) {
        DonationQuantityUnit.PLATES -> "PIECES"
        DonationQuantityUnit.KILOGRAMS -> "KG"
        DonationQuantityUnit.OTHER -> "CUSTOM"
        else -> unit.name
    }

    private fun backendClassification(classification: FoodClassification): String = when (classification) {
        FoodClassification.VEGAN -> "VEGETARIAN"
        FoodClassification.OTHER -> "UNSPECIFIED"
        else -> classification.name
    }

    private fun backendDonorCategory(category: DonorCategory): String = when (category) {
        DonorCategory.WEDDING_FUNCTION -> "WEDDING_ORGANIZER"
        DonorCategory.CATERING_SERVICE -> "CATERER"
        DonorCategory.HOSTEL_KITCHEN -> "HOSTEL"
        DonorCategory.FOOD_PROCESSING_UNIT -> "FOOD_PROCESSOR"
        DonorCategory.INDIVIDUAL_DONOR -> "INDIVIDUAL"
        DonorCategory.OTHER -> "EVENT_ORGANIZER"
        else -> category.name
    }

    private fun imageRef(image: ImageReference): String = image.remoteUrl ?: image.localUri ?: image.id

    private fun addressBody(address: Address): JsonObject = buildJsonObject {
        put("line1", address.line1)
        put("city", address.city)
        put("state", address.state)
        put("pinCode", address.pinCode)
    }

    private fun millisToIso(value: Long): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = UTC_TIME_ZONE
        }.format(Date(value))
}
