package com.sharemeal.app.domain.safety

import com.sharemeal.app.domain.model.DonationStatus
import com.sharemeal.app.domain.model.FoodCategory
import com.sharemeal.app.domain.model.FoodClassification
import com.sharemeal.app.domain.model.FoodDonation
import com.sharemeal.app.domain.model.DonationQuantityUnit
import com.sharemeal.app.domain.model.SafetyReport
import com.sharemeal.app.domain.model.SafetyReportReason
import com.sharemeal.app.domain.model.SafetyReportStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FoodSafetyRulesTest {

    private val now = 1_700_000_000_000L

    private fun donation(
        preparedAt: Long = now - 3_600_000L,
        deadline: Long = now + 3_600_000L,
        storage: String = "Refrigerated",
        packaging: String = "Sealed container",
        allergens: String = "None reported",
        declared: Boolean = true,
        status: DonationStatus = DonationStatus.PUBLISHED
    ) = FoodDonation(
        id = "don-1",
        donorId = "donor-1",
        title = "Surplus meals",
        description = "Cooked meals",
        category = FoodCategory.COOKED_MEAL,
        images = emptyList(),
        quantity = 10,
        quantityUnit = DonationQuantityUnit.MEALS,
        customQuantityUnit = null,
        classification = FoodClassification.VEGETARIAN,
        preparedAt = preparedAt,
        pickupWindowStart = now - 1_800_000L,
        pickupDeadline = deadline,
        storageConditions = storage,
        packaging = packaging,
        allergenInformation = allergens,
        foodConditionDeclared = declared,
        pickupAddress = "1 Test Road",
        city = "Bengaluru",
        state = "Karnataka",
        pinCode = "560001",
        contactPerson = "Test Donor",
        contactPhone = "9000000001",
        specialInstructions = null,
        status = status,
        createdAt = now - 7_200_000L
    )

    private fun report(reason: SafetyReportReason) = SafetyReport(
        id = "report-1",
        reporterId = "ngo-1",
        donationId = "don-1",
        reason = reason,
        description = "Issue",
        status = SafetyReportStatus.OPEN,
        createdAt = now
    )

    @Test
    fun `missing declaration fields produce warnings`() {
        val assessment = FoodSafetyRules.assess(
            donation = donation(
                preparedAt = 0L,
                storage = "",
                packaging = "",
                allergens = "",
                declared = false
            ),
            nowMillis = now
        )

        val codes = assessment.warnings.map { it.code }
        assertTrue(FoodSafetyWarningCode.MISSING_PREPARATION_INFO in codes)
        assertTrue(FoodSafetyWarningCode.MISSING_STORAGE_INFO in codes)
        assertTrue(FoodSafetyWarningCode.MISSING_PACKAGING_INFO in codes)
        assertTrue(FoodSafetyWarningCode.ALLERGEN_INFORMATION_MISSING in codes)
        assertTrue(FoodSafetyWarningCode.COMPLETE_DECLARATION_REQUIRED in codes)
    }

    @Test
    fun `expired donation blocks requests`() {
        val assessment = FoodSafetyRules.assess(
            donation = donation(deadline = now - 1L),
            nowMillis = now
        )

        assertTrue(assessment.isRequestBlocked)
        assertTrue(assessment.warnings.any {
            it.code == FoodSafetyWarningCode.EXPIRED_COLLECTION_DEADLINE
        })
        assertFalse(FoodSafetyRules.canRequest(donation(deadline = now - 1L), nowMillis = now))
    }

    @Test
    fun `active unsafe reports and safety hold block requests`() {
        val reported = FoodSafetyRules.assess(
            donation = donation(),
            reports = listOf(report(SafetyReportReason.UNSAFE_FOOD)),
            nowMillis = now
        )
        val held = FoodSafetyRules.assess(
            donation = donation(status = DonationStatus.SAFETY_HOLD),
            nowMillis = now
        )

        assertTrue(reported.isRequestBlocked)
        assertTrue(reported.warnings.any {
            it.code == FoodSafetyWarningCode.UNSAFE_FOOD_REPORTED
        })
        assertTrue(held.isRequestBlocked)
        assertTrue(held.warnings.any {
            it.code == FoodSafetyWarningCode.ADMINISTRATIVE_BLOCK
        })
    }

    @Test
    fun `configured rules drive duration and blocked-storage warnings`() {
        val config = FoodSafetyConfig(
            ruleSource = "VERIFIED_REGULATORY_SOURCE",
            maxHoursByStorageCondition = mapOf("refrigerated" to 1),
            blockedStorageTerms = listOf("uncontrolled")
        )
        val durationAssessment = FoodSafetyRules.assess(
            donation = donation(preparedAt = now - 7_200_000L),
            config = config,
            nowMillis = now
        )
        val blockedAssessment = FoodSafetyRules.assess(
            donation = donation(storage = "Uncontrolled ambient"),
            config = config,
            nowMillis = now
        )

        assertTrue(durationAssessment.warnings.any {
            it.code == FoodSafetyWarningCode.CONFIGURED_DURATION_EXCEEDED
        })
        assertTrue(durationAssessment.isRequestBlocked)
        assertTrue(blockedAssessment.warnings.any {
            it.code == FoodSafetyWarningCode.BLOCKED_STORAGE_CONDITION
        })
        assertTrue(blockedAssessment.isRequestBlocked)
        assertTrue(blockedAssessment.ruleSource == "VERIFIED_REGULATORY_SOURCE")
    }

    @Test
    fun `default configuration invents no storage durations or blocked terms`() {
        val assessment = FoodSafetyRules.assess(donation(), nowMillis = now)

        assertEquals("NONE_CONFIGURED", assessment.ruleSource)
        assertFalse(assessment.warnings.any {
            it.code == FoodSafetyWarningCode.CONFIGURED_DURATION_EXCEEDED
        })
        assertFalse(assessment.warnings.any {
            it.code == FoodSafetyWarningCode.BLOCKED_STORAGE_CONDITION
        })
        assertFalse(assessment.isRequestBlocked)
    }

    @Test
    fun `withdrawn and unsafe reports block requests while resolved reports do not`() {
        val withdrawn = FoodSafetyRules.assess(
            donation = donation(status = DonationStatus.WITHDRAWN),
            nowMillis = now
        )
        val unsafe = report(SafetyReportReason.UNSAFE_FOOD)
        val reported = FoodSafetyRules.assess(
            donation = donation(),
            reports = listOf(unsafe),
            nowMillis = now
        )
        val resolved = FoodSafetyRules.assess(
            donation = donation(),
            reports = listOf(
                unsafe.copy(status = SafetyReportStatus.RESOLVED)
            ),
            nowMillis = now
        )

        assertTrue(withdrawn.isRequestBlocked)
        assertTrue(withdrawn.warnings.any { it.code == FoodSafetyWarningCode.WITHDRAWN })
        assertTrue(reported.isRequestBlocked)
        assertFalse(resolved.isRequestBlocked)
    }

    @Test
    fun `incomplete declarations and damaged packaging produce safety warnings`() {
        val assessment = FoodSafetyRules.assess(
            donation = donation(declared = false, allergens = ""),
            reports = listOf(report(SafetyReportReason.DAMAGED_PACKAGING)),
            nowMillis = now
        )
        val codes = assessment.warnings.map { it.code }

        assertTrue(FoodSafetyWarningCode.COMPLETE_DECLARATION_REQUIRED in codes)
        assertTrue(FoodSafetyWarningCode.ALLERGEN_INFORMATION_MISSING in codes)
        assertTrue(FoodSafetyWarningCode.DAMAGED_PACKAGING_REPORTED in codes)
        assertTrue(assessment.isRequestBlocked)
    }

    @Test
    fun `draft safety assessment mirrors published donation rules`() {
        val draft = com.sharemeal.app.domain.model.DonationDraft(
            title = "Draft",
            description = "Cooked meals",
            category = FoodCategory.COOKED_MEAL,
            images = emptyList(),
            quantity = 5,
            quantityUnit = com.sharemeal.app.domain.model.DonationQuantityUnit.MEALS,
            customQuantityUnit = null,
            classification = FoodClassification.VEGETARIAN,
            preparedAt = 0L,
            pickupWindowStart = now,
            pickupDeadline = now + 3_600_000L,
            storageConditions = "",
            packaging = "",
            allergenInformation = "",
            foodConditionDeclared = false,
            pickupAddress = "1 Test Road",
            city = "Bengaluru",
            state = "Karnataka",
            pinCode = "560001",
            contactPerson = "Donor",
            contactPhone = "9000000002",
            specialInstructions = null
        )

        val assessment = FoodSafetyRules.assessDraft(draft, nowMillis = now)

        assertTrue(assessment.warnings.any {
            it.code == FoodSafetyWarningCode.MISSING_PREPARATION_INFO
        })
        assertTrue(assessment.warnings.any {
            it.code == FoodSafetyWarningCode.MISSING_STORAGE_INFO
        })
    }
}
