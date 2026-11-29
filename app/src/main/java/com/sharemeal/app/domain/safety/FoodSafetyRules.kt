package com.sharemeal.app.domain.safety

import com.sharemeal.app.domain.model.DonationDraft
import com.sharemeal.app.domain.model.DonationStatus
import com.sharemeal.app.domain.model.FoodDonation
import com.sharemeal.app.domain.model.SafetyReport
import com.sharemeal.app.domain.model.SafetyReportReason
import com.sharemeal.app.domain.model.SafetyReportStatus

object FoodSafetyRules {

    private val REQUESTABLE_STATUSES = setOf(
        DonationStatus.PUBLISHED,
        DonationStatus.PARTIALLY_ALLOCATED
    )

    fun assess(
        donation: FoodDonation,
        reports: List<SafetyReport> = emptyList(),
        config: FoodSafetyConfig = FoodSafetyConfig(),
        nowMillis: Long = System.currentTimeMillis()
    ): FoodSafetyAssessment {
        val warnings = mutableListOf<FoodSafetyWarning>()

        if (donation.preparedAt <= 0L) {
            warnings += FoodSafetyWarning(
                FoodSafetyWarningCode.MISSING_PREPARATION_INFO,
                "Preparation date or time is missing."
            )
        }
        if (donation.storageConditions.isBlank()) {
            warnings += FoodSafetyWarning(
                FoodSafetyWarningCode.MISSING_STORAGE_INFO,
                "Storage conditions are missing."
            )
        }
        if (donation.packaging.isBlank()) {
            warnings += FoodSafetyWarning(
                FoodSafetyWarningCode.MISSING_PACKAGING_INFO,
                "Packaging information is missing."
            )
        }
        if (!donation.foodConditionDeclared) {
            warnings += FoodSafetyWarning(
                FoodSafetyWarningCode.COMPLETE_DECLARATION_REQUIRED,
                "The donor declaration is incomplete."
            )
        }
        if (donation.allergenInformation.isBlank()) {
            warnings += FoodSafetyWarning(
                FoodSafetyWarningCode.ALLERGEN_INFORMATION_MISSING,
                "Allergen information has not been provided."
            )
        }

        val storage = donation.storageConditions.trim()
        val activeReports = reports.filter {
            it.donationId == donation.id &&
                it.status in setOf(SafetyReportStatus.OPEN, SafetyReportStatus.UNDER_REVIEW)
        }
        if (activeReports.any { it.reason == SafetyReportReason.UNSAFE_FOOD }) {
            warnings += FoodSafetyWarning(
                FoodSafetyWarningCode.UNSAFE_FOOD_REPORTED,
                "Unsafe food has been reported and is under review."
            )
        }
        if (activeReports.any { it.reason == SafetyReportReason.DAMAGED_PACKAGING }) {
            warnings += FoodSafetyWarning(
                FoodSafetyWarningCode.DAMAGED_PACKAGING_REPORTED,
                "Damaged or suspicious packaging has been reported."
            )
        }

        val durationExceeded = config.maxHoursByStorageCondition[storage.lowercase()]?.let { maxHours ->
            donation.preparedAt > 0L &&
                donation.pickupDeadline - donation.preparedAt > maxHours * 3_600_000L
        } == true
        if (durationExceeded) {
            warnings += FoodSafetyWarning(
                FoodSafetyWarningCode.CONFIGURED_DURATION_EXCEEDED,
                "The collection window exceeds the configured rule for these storage conditions."
            )
        }

        val blockedStorage = config.blockedStorageTerms.any {
            storage.contains(it, ignoreCase = true)
        }
        if (blockedStorage) {
            warnings += FoodSafetyWarning(
                FoodSafetyWarningCode.BLOCKED_STORAGE_CONDITION,
                "These storage conditions are blocked by the configured rule source."
            )
        }

        val expired = donation.pickupDeadline <= nowMillis
        if (expired) {
            warnings += FoodSafetyWarning(
                FoodSafetyWarningCode.EXPIRED_COLLECTION_DEADLINE,
                "The collection deadline has passed."
            )
        }
        if (donation.status == DonationStatus.WITHDRAWN) {
            warnings += FoodSafetyWarning(
                FoodSafetyWarningCode.WITHDRAWN,
                "This donation was withdrawn by the donor."
            )
        }
        val administrativelyBlocked = donation.status == DonationStatus.SAFETY_HOLD
        if (administrativelyBlocked) {
            warnings += FoodSafetyWarning(
                FoodSafetyWarningCode.ADMINISTRATIVE_BLOCK,
                "This donation is on safety hold and cannot be requested."
            )
        }

        val blocked = donation.status !in REQUESTABLE_STATUSES ||
            expired ||
            activeReports.isNotEmpty() ||
            durationExceeded ||
            blockedStorage

        return FoodSafetyAssessment(
            warnings = warnings,
            isRequestBlocked = blocked,
            ruleSource = config.ruleSource
        )
    }

    fun assessDraft(
        draft: DonationDraft,
        config: FoodSafetyConfig = FoodSafetyConfig(),
        nowMillis: Long = System.currentTimeMillis()
    ): FoodSafetyAssessment = assess(
        donation = FoodDonation(
            id = "draft",
            donorId = "",
            title = draft.title,
            description = draft.description,
            category = draft.category,
            images = draft.images,
            quantity = draft.quantity,
            quantityUnit = draft.quantityUnit,
            customQuantityUnit = draft.customQuantityUnit,
            classification = draft.classification,
            preparedAt = draft.preparedAt,
            pickupWindowStart = draft.pickupWindowStart,
            pickupDeadline = draft.pickupDeadline,
            storageConditions = draft.storageConditions,
            packaging = draft.packaging,
            allergenInformation = draft.allergenInformation,
            foodConditionDeclared = draft.foodConditionDeclared,
            pickupAddress = draft.pickupAddress,
            city = draft.city,
            state = draft.state,
            pinCode = draft.pinCode,
            contactPerson = draft.contactPerson,
            contactPhone = draft.contactPhone,
            specialInstructions = draft.specialInstructions,
            status = DonationStatus.PUBLISHED,
            createdAt = nowMillis
        ),
        config = config,
        nowMillis = nowMillis
    )

    fun canRequest(
        donation: FoodDonation,
        reports: List<SafetyReport> = emptyList(),
        config: FoodSafetyConfig = FoodSafetyConfig(),
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean = !assess(donation, reports, config, nowMillis).isRequestBlocked
}
