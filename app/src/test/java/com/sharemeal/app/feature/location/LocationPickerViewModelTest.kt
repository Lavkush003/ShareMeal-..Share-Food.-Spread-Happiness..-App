package com.sharemeal.app.feature.location

import app.cash.turbine.test
import com.sharemeal.app.R
import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.domain.location.SearchLocation
import com.sharemeal.app.domain.location.SearchLocationSource
import com.sharemeal.app.domain.model.GeoPoint
import com.sharemeal.app.testutil.FakeLocationPermissionChecker
import com.sharemeal.app.testutil.FakeSearchLocationRepository
import com.sharemeal.app.testutil.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class LocationPickerViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val point = GeoPoint(18.5204, 73.8567)
    private val location = SearchLocation(
        point = point,
        label = "Pune",
        source = SearchLocationSource.CITY,
        radiusKm = 10.0
    )

    private fun viewModel(
        permissionGranted: Boolean = true,
        repository: FakeSearchLocationRepository = FakeSearchLocationRepository()
    ): Pair<LocationPickerViewModel, FakeSearchLocationRepository> {
        val vm = LocationPickerViewModel(
            searchLocationRepository = repository,
            locationPermissionChecker = FakeLocationPermissionChecker(permissionGranted)
        )
        return vm to repository
    }

    @Test
    fun `missing permission emits request event instead of accessing location`() = runTest(
        mainDispatcherRule.testDispatcher
    ) {
        val repository = FakeSearchLocationRepository()
        repository.currentLocationResult = AppResult.Success(location)
        val (vm, _) = viewModel(permissionGranted = false, repository = repository)

        vm.events.test {
            vm.useCurrentLocation()
            mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
            assertEquals(LocationPickerEvent.RequestLocationPermission, awaitItem())
            cancel()
        }
        assertNull(repository.savedLocation)
    }

    @Test
    fun `denied permission result shows manual fallback message`() = runTest(
        mainDispatcherRule.testDispatcher
    ) {
        val (vm, _) = viewModel()
        vm.onPermissionResult(granted = false)
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(R.string.location_permission_denied, vm.uiState.value.messageRes)
    }

    @Test
    fun `current location success updates selected location`() = runTest(
        mainDispatcherRule.testDispatcher
    ) {
        val repository = FakeSearchLocationRepository()
        repository.currentLocationResult = AppResult.Success(location)
        val (vm, _) = viewModel(repository = repository)

        vm.useCurrentLocation()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(location, vm.uiState.value.selectedLocation)
        assertEquals(R.string.location_current_success, vm.uiState.value.messageRes)
        assertEquals(false, vm.uiState.value.isBusy)
    }

    @Test
    fun `failed search shows not found message`() = runTest(mainDispatcherRule.testDispatcher) {
        val repository = FakeSearchLocationRepository()
        repository.searchResult = AppResult.Failure(AppError.NotFound())
        val (vm, _) = viewModel(repository = repository)

        vm.onQueryChange("unknown place")
        vm.onSourceChange(SearchLocationSource.PIN_CODE)
        vm.search()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(R.string.location_search_not_found, vm.uiState.value.messageRes)
        assertNull(vm.uiState.value.selectedLocation)
    }

    @Test
    fun `blank query is rejected before repository call`() = runTest(mainDispatcherRule.testDispatcher) {
        val (vm, repository) = viewModel()
        vm.search()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(R.string.location_search_empty, vm.uiState.value.messageRes)
        assertNull(repository.savedLocation)
    }

    @Test
    fun `map point and radius are persisted`() = runTest(mainDispatcherRule.testDispatcher) {
        val repository = FakeSearchLocationRepository()
        repository.mapPointResult = AppResult.Success(
            SearchLocation(
                point = point,
                label = "Picked point",
                source = SearchLocationSource.MAP,
                radiusKm = 10.0
            )
        )
        val (vm, _) = viewModel(repository = repository)
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        vm.onMapPointSelected(point, "Picked point")
        vm.onRadiusChange(25.0)
        vm.commitRadius()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(25.0, repository.savedRadiusKm)
        assertEquals(point, repository.savedLocation?.point)
        assertEquals("Picked point", repository.savedLocation?.label)
        assertEquals(R.string.location_map_selected, vm.uiState.value.messageRes)
    }
}
