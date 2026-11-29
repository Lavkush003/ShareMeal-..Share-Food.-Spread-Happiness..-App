package com.sharemeal.app.feature.discovery

import com.sharemeal.app.R
import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.domain.location.SearchLocation
import com.sharemeal.app.domain.location.SearchLocationSource
import com.sharemeal.app.domain.model.GeoPoint
import com.sharemeal.app.testutil.FakeFoodDiscoveryRepository
import com.sharemeal.app.testutil.FakeSearchLocationRepository
import com.sharemeal.app.testutil.MainDispatcherRule
import com.sharemeal.app.testutil.testDiscoveryItem
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class FoodDiscoveryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val point = GeoPoint(18.5204, 73.8567)
    private val location = SearchLocation(
        point = point,
        label = "Pune",
        source = SearchLocationSource.CITY,
        radiusKm = 12.0
    )

    @Test
    fun `selected location updates discovery query and displayed radius`() = runTest(
        mainDispatcherRule.testDispatcher
    ) {
        val searchRepository = FakeSearchLocationRepository()
        val discoveryRepository = FakeFoodDiscoveryRepository()
        val vm = FoodDiscoveryViewModel(discoveryRepository, searchRepository)
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        searchRepository.selectLocation(location)
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("Pune", vm.uiState.value.locationLabel)
        assertEquals(12.0, vm.uiState.value.radiusKm, 0.0)
        assertEquals(point, vm.uiState.value.query.center)
        assertEquals(12.0, vm.uiState.value.query.maxDistanceKm)
        assertEquals(point, discoveryRepository.lastQuery?.center)
    }

    @Test
    fun `refresh location failure is shown in discovery state`() = runTest(
        mainDispatcherRule.testDispatcher
    ) {
        val searchRepository = FakeSearchLocationRepository()
        searchRepository.currentLocationResult =
            AppResult.Failure(AppError.LocationPermissionDenied())
        val vm = FoodDiscoveryViewModel(FakeFoodDiscoveryRepository(), searchRepository)
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        vm.refreshLocation()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(R.string.location_permission_denied, vm.uiState.value.errorMessageRes)
        assertEquals(false, vm.uiState.value.isRefreshing)
    }

    @Test
    fun `discovery items are refreshed into the ui state`() = runTest(
        mainDispatcherRule.testDispatcher
    ) {
        val discoveryRepository = FakeFoodDiscoveryRepository()
        val vm = FoodDiscoveryViewModel(discoveryRepository, FakeSearchLocationRepository())
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        discoveryRepository.add(listOf(testDiscoveryItem("d1")))
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf("d1"), vm.uiState.value.items.map { it.donation.id })
        assertNull(vm.uiState.value.errorMessageRes)
    }
}
