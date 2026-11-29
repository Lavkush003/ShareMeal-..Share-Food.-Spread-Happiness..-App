package com.sharemeal.app.feature.maps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sharemeal.app.core.config.AppConfig
import com.sharemeal.app.core.location.ExternalMapNavigation
import com.sharemeal.app.domain.location.MapMarker
import com.sharemeal.app.domain.location.MapMarkerKind
import com.sharemeal.app.domain.location.NearbyDiscovery
import com.sharemeal.app.domain.model.FoodDiscoveryQuery
import com.sharemeal.app.domain.model.FoodSortOrder
import com.sharemeal.app.domain.model.GeoPoint
import com.sharemeal.app.domain.repository.FoodDiscoveryRepository
import com.sharemeal.app.domain.repository.SearchLocationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DonationMapUiState(
    val center: GeoPoint = DEFAULT_MAP_CENTER,
    val markers: List<MapMarker> = emptyList(),
    val selectedMarker: MapMarker? = null,
    val useMapbox: Boolean = false
)

@HiltViewModel
class DonationMapViewModel @Inject constructor(
    private val foodDiscoveryRepository: FoodDiscoveryRepository,
    private val searchLocationRepository: SearchLocationRepository,
    private val externalMapNavigation: ExternalMapNavigation,
    appConfig: AppConfig
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        DonationMapUiState(useMapbox = appConfig.useMapbox)
    )
    val uiState: StateFlow<DonationMapUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                foodDiscoveryRepository.discoveryItems,
                searchLocationRepository.selectedLocation
            ) { items, location -> items to location }.collect { (items, location) ->
                val center = location?.point ?: DEFAULT_MAP_CENTER
                val query = FoodDiscoveryQuery(
                    maxDistanceKm = location?.radiusKm,
                    sortBy = FoodSortOrder.NEAREST
                )
                val donationMarkers = NearbyDiscovery.filter(items, query).mapNotNull { item ->
                    item.mapLocation?.let { point ->
                        MapMarker(
                            point = point,
                            title = item.donation.title,
                            subtitle = "${item.donorName} · ${item.distanceKm?.let { km -> "%.1f km".format(km) } ?: item.donation.city}",
                            kind = MapMarkerKind.DONATION,
                            donationId = item.donation.id
                        )
                    }
                }
                val ngoMarkers = location?.let { selected ->
                    listOf(
                        MapMarker(
                            point = selected.point,
                            title = "Your collection area",
                            subtitle = selected.label,
                            kind = MapMarkerKind.NGO
                        )
                    )
                } ?: emptyList()
                _uiState.update { state ->
                    val allMarkers = donationMarkers + ngoMarkers
                    state.copy(
                        center = center,
                        markers = allMarkers,
                        selectedMarker = state.selectedMarker
                            ?.takeIf { marker -> allMarkers.any { it.title == marker.title && it.kind == marker.kind } }
                    )
                }
            }
        }
    }

    fun onMarkerSelected(marker: MapMarker) {
        _uiState.update { it.copy(selectedMarker = marker) }
    }

    fun openDirections() {
        _uiState.value.selectedMarker?.let { marker ->
            externalMapNavigation.openDirections(marker.point, marker.title)
        }
    }
}

val DEFAULT_MAP_CENTER = GeoPoint(20.5937, 78.9629)
