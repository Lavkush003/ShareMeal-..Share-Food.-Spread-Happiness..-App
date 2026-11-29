package com.sharemeal.app.feature.location

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sharemeal.app.R
import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.core.location.LocationPermissionChecker
import com.sharemeal.app.domain.location.SearchLocation
import com.sharemeal.app.domain.location.SearchLocationSource
import com.sharemeal.app.domain.model.GeoPoint
import com.sharemeal.app.domain.repository.SearchLocationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LocationPickerUiState(
    val query: String = "",
    val source: SearchLocationSource = SearchLocationSource.MANUAL_ADDRESS,
    val selectedLocation: SearchLocation? = null,
    val radiusKm: Double = 10.0,
    val isBusy: Boolean = false,
    @StringRes val messageRes: Int? = null
)

sealed interface LocationPickerEvent {
    data object RequestLocationPermission : LocationPickerEvent
}

@HiltViewModel
class LocationPickerViewModel @Inject constructor(
    private val searchLocationRepository: SearchLocationRepository,
    private val locationPermissionChecker: LocationPermissionChecker
) : ViewModel() {

    private val _uiState = MutableStateFlow(LocationPickerUiState())
    val uiState: StateFlow<LocationPickerUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<LocationPickerEvent>()
    val events: SharedFlow<LocationPickerEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            searchLocationRepository.selectedLocation.collect { location ->
                _uiState.update { it.copy(selectedLocation = location) }
            }
        }
        viewModelScope.launch {
            searchLocationRepository.searchRadiusKm.collect { radius ->
                _uiState.update { it.copy(radiusKm = radius) }
            }
        }
    }

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query, messageRes = null) }
    }

    fun onSourceChange(source: SearchLocationSource) {
        _uiState.update { it.copy(source = source, messageRes = null) }
    }

    fun onRadiusChange(radiusKm: Double) {
        _uiState.update { it.copy(radiusKm = radiusKm) }
    }

    fun commitRadius() {
        viewModelScope.launch {
            searchLocationRepository.updateRadius(_uiState.value.radiusKm)
        }
    }

    fun onPermissionResult(granted: Boolean) {
        if (granted) {
            useCurrentLocation()
        } else {
            _uiState.update { it.copy(messageRes = R.string.location_permission_denied) }
        }
    }

    fun useCurrentLocation() {
        if (!locationPermissionChecker.hasLocationPermission()) {
            viewModelScope.launch { _events.emit(LocationPickerEvent.RequestLocationPermission) }
            return
        }
        runAction(R.string.location_current_success) {
            searchLocationRepository.useCurrentLocation()
        }
    }

    fun search() {
        val state = _uiState.value
        if (state.query.isBlank()) {
            _uiState.update { it.copy(messageRes = R.string.location_search_empty) }
            return
        }
        runAction(R.string.location_search_success) {
            searchLocationRepository.searchLocation(state.query, state.source)
        }
    }

    fun onMapPointSelected(point: GeoPoint, label: String? = null) {
        runAction(R.string.location_map_selected) {
            searchLocationRepository.selectMapPoint(point, label)
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(messageRes = null) }
    }

    private fun runAction(
        @StringRes successMessageRes: Int,
        action: suspend () -> AppResult<*>
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, messageRes = null) }
            val messageRes = when (val result = action()) {
                is AppResult.Success -> successMessageRes
                is AppResult.Failure -> result.error.messageRes()
            }
            _uiState.update { it.copy(isBusy = false, messageRes = messageRes) }
        }
    }

    private fun AppError.messageRes(): Int = when (this) {
        is AppError.LocationPermissionDenied -> R.string.location_permission_denied
        is AppError.LocationUnavailable -> R.string.location_unavailable
        is AppError.NotFound -> R.string.location_search_not_found
        is AppError.Validation -> R.string.location_search_empty
        is AppError.Network -> R.string.error_network
        else -> R.string.error_generic
    }
}
