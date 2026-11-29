package com.sharemeal.app.testutil

import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.location.LocationPermissionChecker
import com.sharemeal.app.data.admin.MockAdminAuthorizationVerifier
import com.sharemeal.app.domain.admin.AdminAccessToken
import com.sharemeal.app.domain.location.SearchLocation
import com.sharemeal.app.domain.location.SearchLocationSource
import com.sharemeal.app.domain.model.AccountStatus
import com.sharemeal.app.domain.model.AppNotification
import com.sharemeal.app.domain.model.AppNotificationType
import com.sharemeal.app.domain.model.FoodDiscoveryItem
import com.sharemeal.app.domain.model.FoodDiscoveryQuery
import com.sharemeal.app.domain.model.GeoPoint
import com.sharemeal.app.domain.model.NgoVerificationStatus
import com.sharemeal.app.domain.model.NgoVerificationSubmission
import com.sharemeal.app.domain.model.ProfileUpdate
import com.sharemeal.app.domain.model.User
import com.sharemeal.app.domain.model.UserRole
import com.sharemeal.app.domain.notification.NotificationPreferences
import com.sharemeal.app.domain.repository.FoodDiscoveryRepository
import com.sharemeal.app.domain.repository.NotificationPreferencesRepository
import com.sharemeal.app.domain.repository.NotificationRepository
import com.sharemeal.app.domain.repository.SearchLocationRepository
import com.sharemeal.app.domain.repository.UserRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeSearchLocationRepository : SearchLocationRepository {
    private val _selectedLocation = MutableStateFlow<SearchLocation?>(null)
    override val selectedLocation = _selectedLocation.asStateFlow()
    private val _searchRadiusKm = MutableStateFlow(10.0)
    override val searchRadiusKm = _searchRadiusKm.asStateFlow()

    var currentLocationResult: AppResult<SearchLocation> = AppResult.Failure(AppError.LocationUnavailable())
    var searchResult: AppResult<SearchLocation> = AppResult.Failure(AppError.NotFound())
    var mapPointResult: AppResult<SearchLocation> = AppResult.Failure(AppError.LocationUnavailable())
    var savedLocation: SearchLocation? = null
        private set
    var savedRadiusKm: Double? = null
        private set

    override suspend fun useCurrentLocation(): AppResult<SearchLocation> {
        val result = currentLocationResult
        if (result is AppResult.Success) selectLocation(result.data)
        return result
    }

    override suspend fun searchLocation(
        query: String,
        source: SearchLocationSource
    ): AppResult<SearchLocation> {
        val result = searchResult
        if (result is AppResult.Success) selectLocation(result.data)
        return result
    }

    override suspend fun selectMapPoint(point: GeoPoint, label: String?): AppResult<SearchLocation> {
        val result = mapPointResult
        if (result is AppResult.Success) selectLocation(result.data)
        return result
    }

    override suspend fun selectLocation(location: SearchLocation): AppResult<Unit> {
        savedLocation = location
        _selectedLocation.value = location
        return AppResult.Success(Unit)
    }

    override suspend fun updateRadius(radiusKm: Double): AppResult<Unit> {
        savedRadiusKm = radiusKm
        _searchRadiusKm.value = radiusKm
        return AppResult.Success(Unit)
    }
}

class FakeLocationPermissionChecker(
    private val granted: Boolean = true
) : LocationPermissionChecker {
    override fun hasLocationPermission(): Boolean = granted
}

class FakeNotificationPreferencesRepository : NotificationPreferencesRepository {
    private val _preferences = MutableStateFlow(NotificationPreferences())
    override val preferences = _preferences.asStateFlow()

    override suspend fun setLocalNotificationsEnabled(enabled: Boolean) {
        _preferences.value = _preferences.value.copy(localNotificationsEnabled = enabled)
    }

    override suspend fun setCategoryEnabled(type: AppNotificationType, enabled: Boolean) {
        _preferences.value = _preferences.value.withCategory(type, enabled)
    }
}

class FakeNotificationRepository : NotificationRepository {
    private val _notifications = MutableStateFlow<List<AppNotification>>(emptyList())
    override val notifications = _notifications.asStateFlow()

    fun add(notification: AppNotification) {
        _notifications.value = _notifications.value + notification
    }

    override suspend fun getNotificationsFor(userId: String): AppResult<List<AppNotification>> =
        AppResult.Success(_notifications.value.filter { it.recipientId == userId })

    override suspend fun markRead(notificationId: String): AppResult<Unit> {
        _notifications.value = _notifications.value.map {
            if (it.id == notificationId) it.copy(isRead = true) else it
        }
        return AppResult.Success(Unit)
    }

    override suspend fun markAllRead(userId: String): AppResult<Unit> {
        _notifications.value = _notifications.value.map {
            if (it.recipientId == userId) it.copy(isRead = true) else it
        }
        return AppResult.Success(Unit)
    }

    override suspend fun postLocalNotification(
        recipientId: String,
        type: AppNotificationType,
        title: String,
        body: String,
        requestId: String?,
        donationId: String?
    ): AppResult<AppNotification> = AppResult.Success(
        AppNotification(
            id = "created-${_notifications.value.size}",
            recipientId = recipientId,
            type = type,
            title = title,
            body = body,
            requestId = requestId,
            donationId = donationId,
            createdAt = 0L
        )
    )
}

class FakeUserRepository(
    user: User? = null,
    val adminVerifier: MockAdminAuthorizationVerifier = MockAdminAuthorizationVerifier()
) : UserRepository {
    private val _currentUser = MutableStateFlow(user)
    override val currentUser = _currentUser.asStateFlow()

    fun setUser(value: User?) {
        _currentUser.value = value
    }

    override suspend fun getCurrentUser(): AppResult<User> =
        _currentUser.value?.let { AppResult.Success(it) } ?: AppResult.Failure(AppError.Unauthorized())

    override suspend fun getUser(userId: String): AppResult<User> = getCurrentUser()

    override suspend fun updateProfile(update: ProfileUpdate): AppResult<User> = getCurrentUser()

    override suspend fun submitNgoVerification(
        userId: String,
        submission: NgoVerificationSubmission
    ): AppResult<User> {
        val user = _currentUser.value ?: return AppResult.Failure(AppError.Unauthorized())
        val profile = user.ngoProfile ?: return AppResult.Failure(AppError.NotFound())
        val updated = user.copy(
            ngoProfile = profile.copy(
                verificationDocumentInfo = submission.documentInfo,
                verificationDocuments = submission.documents,
                verificationStatus = NgoVerificationStatus.PENDING,
                verificationRejectionReason = null,
                verificationSubmittedAt = System.currentTimeMillis(),
                verificationReviewedAt = null
            )
        )
        _currentUser.value = updated
        return AppResult.Success(updated)
    }

    override suspend fun setNgoVerificationStatus(
        adminToken: AdminAccessToken?,
        userId: String,
        status: NgoVerificationStatus,
        rejectionReason: String?,
        accountStatus: AccountStatus?,
        reviewedAt: Long?
    ): AppResult<User> {
        val verification = adminVerifier.verify(adminToken)
        if (verification is AppResult.Failure) return verification
        val user = _currentUser.value ?: return AppResult.Failure(AppError.Unauthorized())
        val profile = user.ngoProfile ?: return AppResult.Failure(AppError.NotFound())
        val updated = user.copy(
            ngoProfile = profile.copy(
                verificationStatus = status,
                verificationRejectionReason = rejectionReason,
                verificationReviewedAt = reviewedAt ?: System.currentTimeMillis(),
                accountStatus = accountStatus ?: profile.accountStatus
            )
        )
        _currentUser.value = updated
        return AppResult.Success(updated)
    }
}

class FakeFoodDiscoveryRepository : FoodDiscoveryRepository {
    private val _discoveryItems = MutableStateFlow<List<FoodDiscoveryItem>>(emptyList())
    override val discoveryItems = _discoveryItems.asStateFlow()

    var lastQuery: FoodDiscoveryQuery? = null
        private set

    fun add(items: List<FoodDiscoveryItem>) {
        _discoveryItems.value = _discoveryItems.value + items
    }

    override suspend fun getDonationById(donationId: String): AppResult<FoodDiscoveryItem> =
        _discoveryItems.value.firstOrNull { it.donation.id == donationId }
            ?.let { AppResult.Success(it) }
            ?: AppResult.Failure(AppError.NotFound())

    override suspend fun filterDonations(query: FoodDiscoveryQuery): List<FoodDiscoveryItem> {
        lastQuery = query
        return _discoveryItems.value
    }

    override suspend fun refresh(): AppResult<Unit> = AppResult.Success(Unit)
}
