package com.sharemeal.app.core.config

import com.sharemeal.app.BuildConfig
import com.sharemeal.app.domain.safety.FoodSafetyConfig
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

@Singleton
class AppConfig @Inject constructor() {
    val apiBaseUrl: String = BuildConfig.API_BASE_URL
    val isMockMode: Boolean = BuildConfig.USE_MOCK_DATA
    val isDebug: Boolean = BuildConfig.DEBUG
    val mapProvider: String = BuildConfig.MAP_PROVIDER
    val mapboxPublicToken: String = BuildConfig.MAPBOX_PUBLIC_TOKEN
    val useMapbox: Boolean = mapProvider == "MAPBOX" && mapboxPublicToken.isNotBlank()
    val foodSafetyConfig: FoodSafetyConfig = runCatching {
        FoodSafetyConfig(
            ruleSource = BuildConfig.FOOD_SAFETY_RULE_SOURCE,
            maxHoursByStorageCondition = json.decodeFromString<Map<String, Int>>(
                BuildConfig.FOOD_SAFETY_MAX_HOURS_JSON
            ),
            blockedStorageTerms = json.decodeFromString<List<String>>(
                BuildConfig.FOOD_SAFETY_BLOCKED_TERMS_JSON
            )
        )
    }.getOrDefault(FoodSafetyConfig(ruleSource = BuildConfig.FOOD_SAFETY_RULE_SOURCE))

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
