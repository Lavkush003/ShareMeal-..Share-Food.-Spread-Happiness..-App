package com.sharemeal.app.domain.safety

enum class FoodSafetyWarningCode {
    MISSING_PREPARATION_INFO,
    MISSING_STORAGE_INFO,
    MISSING_PACKAGING_INFO,
    COMPLETE_DECLARATION_REQUIRED,
    ALLERGEN_INFORMATION_MISSING,
    EXPIRED_COLLECTION_DEADLINE,
    UNSAFE_FOOD_REPORTED,
    DAMAGED_PACKAGING_REPORTED,
    ADMINISTRATIVE_BLOCK,
    WITHDRAWN,
    CONFIGURED_DURATION_EXCEEDED,
    BLOCKED_STORAGE_CONDITION
}

data class FoodSafetyWarning(
    val code: FoodSafetyWarningCode,
    val message: String
)

data class FoodSafetyAssessment(
    val warnings: List<FoodSafetyWarning>,
    val isRequestBlocked: Boolean,
    val ruleSource: String
) {
    val hasWarnings: Boolean get() = warnings.isNotEmpty()
}
