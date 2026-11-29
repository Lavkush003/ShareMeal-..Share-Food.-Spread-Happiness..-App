package com.sharemeal.app.data.api

import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.core.network.NetworkMonitor
import com.sharemeal.app.data.local.database.ShareMealDao
import com.sharemeal.app.data.offline.CachedFoodDiscoveryRepository
import com.sharemeal.app.domain.location.NearbyDiscovery
import com.sharemeal.app.domain.model.FoodDiscoveryItem
import com.sharemeal.app.domain.model.FoodDiscoveryQuery
import com.sharemeal.app.domain.model.FoodDonation
import com.sharemeal.app.domain.repository.FoodDiscoveryRepository
import com.sharemeal.app.domain.repository.SearchLocationRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.StateFlow

@Singleton
class ApiFoodDiscoveryRepository @Inject constructor(
    private val api: ShareMealApi,
    private val cached: CachedFoodDiscoveryRepository,
    private val searchLocationRepository: SearchLocationRepository,
    private val networkMonitor: NetworkMonitor,
    private val dao: ShareMealDao
) : FoodDiscoveryRepository {

    override val discoveryItems: StateFlow<List<FoodDiscoveryItem>> = cached.discoveryItems

    override suspend fun refresh(): AppResult<Unit> {
        val location = searchLocationRepository.selectedLocation.value
        if (!networkMonitor.isOnline.value || location == null) return cached.refresh()
        val radiusKm = searchLocationRepository.searchRadiusKm.value
            .takeIf { it > 0.0 } ?: location.radiusKm
        return when (
            val result = executeApi {
                api.getNearbyDonations(
                    latitude = location.point.latitude,
                    longitude = location.point.longitude,
                    radiusKm = radiusKm,
                    pageSize = 100
                )
            }
        ) {
            is AppResult.Success -> {
                dao.cacheDonations(result.data.items.map(ApiMappers::toDonation))
                AppResult.Success(Unit)
            }

            is AppResult.Failure -> when (result.error) {
                is AppError.Network -> cached.refresh()
                else -> AppResult.Failure(result.error)
            }
        }
    }

    override suspend fun getDonationById(donationId: String): AppResult<FoodDiscoveryItem> {
        if (!networkMonitor.isOnline.value) return cached.getDonationById(donationId)
        return when (val result = executeApi { api.getDonation(donationId) }) {
            is AppResult.Success -> {
                val donation = ApiMappers.toDonation(result.data)
                dao.cacheDonations(listOf(donation))
                AppResult.Success(toItem(donation))
            }

            is AppResult.Failure -> when (result.error) {
                is AppError.Network -> cached.getDonationById(donationId)
                else -> AppResult.Failure(result.error)
            }
        }
    }

    override suspend fun filterDonations(query: FoodDiscoveryQuery): List<FoodDiscoveryItem> =
        cached.filterDonations(query)

    private suspend fun toItem(donation: FoodDonation): FoodDiscoveryItem = FoodDiscoveryItem(
        donation = donation,
        donorName = dao.getUser(donation.donorId)?.displayName
            ?: donation.contactPerson.ifBlank { "Cached Donor" },
        distanceKm = NearbyDiscovery.distanceKm(
            donation,
            searchLocationRepository.selectedLocation.value?.point
        ),
        mapLocation = NearbyDiscovery.mapLocation(donation)
    )
}
