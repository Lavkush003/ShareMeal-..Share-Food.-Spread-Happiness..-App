package com.sharemeal.app.data.location

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.core.common.DispatcherProvider
import com.sharemeal.app.core.location.LocationProvider
import com.sharemeal.app.domain.location.SearchLocationSource
import com.sharemeal.app.domain.model.GeoPoint
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class DataStoreSearchLocationRepositoryTest {

    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var scope: CoroutineScope
    private lateinit var locationProvider: RecordingLocationProvider
    private val point = GeoPoint(18.5204, 73.8567)

    @Before
    fun setUp() {
        val dispatcher = UnconfinedTestDispatcher()
        scope = CoroutineScope(dispatcher + SupervisorJob())
        val directory = Files.createTempDirectory("sharemeal-location-test")
        val file = directory.resolve("settings.preferences_pb").toFile()
        dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { file }
        )
        locationProvider = RecordingLocationProvider()
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun repository(): DataStoreSearchLocationRepository {
        val dispatcher = UnconfinedTestDispatcher()
        return DataStoreSearchLocationRepository(
            dataStore = dataStore,
            locationProvider = locationProvider,
            dispatchers = DispatcherProvider(dispatcher, dispatcher, dispatcher)
        )
    }

    @Test
    fun `current location requires permission`() = runTest {
        locationProvider.permissionGranted = false
        val result = repository().useCurrentLocation()
        assertTrue(result is AppResult.Failure && result.error is AppError.LocationPermissionDenied)
    }

    @Test
    fun `current location requires device availability`() = runTest {
        locationProvider.locationAvailable = false
        val result = repository().useCurrentLocation()
        assertTrue(result is AppResult.Failure && result.error is AppError.LocationUnavailable)
    }

    @Test
    fun `current location is reverse geocoded and persisted`() = runTest {
        locationProvider.current = point
        locationProvider.reverseLabel = "Pune, Maharashtra"
        val repository = repository()

        val result = repository.useCurrentLocation()

        assertTrue(result is AppResult.Success)
        assertEquals("Pune, Maharashtra", (result as AppResult.Success).data.label)
        assertEquals(SearchLocationSource.CURRENT_DEVICE, repository.selectedLocation.value?.source)
        assertEquals(point, repository.selectedLocation.value?.point)
    }

    @Test
    fun `manual search uses geocoding and keeps source`() = runTest {
        locationProvider.geocoded = point
        val repository = repository()

        val result = repository.searchLocation("  MG Road, Pune  ", SearchLocationSource.MANUAL_ADDRESS)

        assertTrue(result is AppResult.Success)
        assertEquals(point, (result as AppResult.Success).data.point)
        assertEquals(SearchLocationSource.MANUAL_ADDRESS, repository.selectedLocation.value?.source)
        assertEquals("MG Road, Pune", locationProvider.lastGeocodeQuery)
    }

    @Test
    fun `blank and unknown searches fail without persistence`() = runTest {
        val repository = repository()
        assertTrue(repository.searchLocation("  ", SearchLocationSource.CITY) is AppResult.Failure)

        val result = repository.searchLocation("Nowhere", SearchLocationSource.PIN_CODE)
        assertTrue(result is AppResult.Failure && result.error is AppError.NotFound)
        assertEquals(null, repository.selectedLocation.value)
    }

    @Test
    fun `map point uses reverse geocoding with fallback label`() = runTest {
        locationProvider.reverseLabel = null
        val repository = repository()

        val result = repository.selectMapPoint(point)

        assertTrue(result is AppResult.Success)
        assertEquals("Selected map location", (result as AppResult.Success).data.label)
        assertEquals(SearchLocationSource.MAP, result.data.source)
    }

    @Test
    fun `radius is clamped before persistence`() = runTest {
        val repository = repository()
        repository.updateRadius(500.0)
        assertEquals(100.0, repository.searchRadiusKm.value, 0.0)
    }

    private class RecordingLocationProvider : LocationProvider {
        var permissionGranted = true
        var locationAvailable = true
        var current: GeoPoint? = null
        var geocoded: GeoPoint? = null
        var reverseLabel: String? = "Pune"
        var lastGeocodeQuery: String? = null
            private set

        override suspend fun hasPermission(): Boolean = permissionGranted

        override suspend fun isLocationAvailable(): Boolean = locationAvailable

        override suspend fun currentLocation(): GeoPoint? = current

        override suspend fun geocode(address: String): GeoPoint? {
            lastGeocodeQuery = address
            return geocoded
        }

        override suspend fun reverseGeocode(point: GeoPoint): String? = reverseLabel
    }
}
