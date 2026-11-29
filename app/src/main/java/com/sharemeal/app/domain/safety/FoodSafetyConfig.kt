package com.sharemeal.app.domain.safety

data class FoodSafetyConfig(
    val ruleSource: String = "NONE_CONFIGURED",
    val maxHoursByStorageCondition: Map<String, Int> = emptyMap(),
    val blockedStorageTerms: List<String> = emptyList()
)
