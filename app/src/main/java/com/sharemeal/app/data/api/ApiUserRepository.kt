package com.sharemeal.app.data.api

import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.core.network.NetworkMonitor
import com.sharemeal.app.core.session.SessionManager
import com.sharemeal.app.data.local.database.RoomEntityMapper
import com.sharemeal.app.data.local.database.ShareMealDao
import com.sharemeal.app.domain.admin.AdminAccessToken
import com.sharemeal.app.domain.model.AccountStatus
import com.sharemeal.app.domain.model.Address
import com.sharemeal.app.domain.model.NgoVerificationStatus
import com.sharemeal.app.domain.model.NgoVerificationSubmission
import com.sharemeal.app.domain.model.ProfileUpdate
import com.sharemeal.app.domain.model.User
import com.sharemeal.app.domain.repository.UserRepository
import com.sharemeal.app.data.user.MockUserRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import retrofit2.Response

@Singleton
class ApiUserRepository @Inject constructor(
    private val api: ShareMealApi,
    private val dao: ShareMealDao,
    private val sessionManager: SessionManager,
    private val networkMonitor: NetworkMonitor,
    private val mockUserRepository: MockUserRepository
) : UserRepository {

    private val _currentUser = MutableStateFlow<User?>(null)
    override val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    init {
        repositoryScope.launch {
            sessionManager.session.collect { session ->
                _currentUser.value = session?.let { cachedUser(it.userId) }
                    ?: mockUserRepository.currentUser.value
            }
        }
    }

    override suspend fun getCurrentUser(): AppResult<User> {
        val session = when (val result = requireSession(sessionManager)) {
            is AppResult.Success -> result.data
            is AppResult.Failure -> {
                return when (val mockResult = mockUserRepository.getCurrentUser()) {
                    is AppResult.Success -> mockResult
                    is AppResult.Failure -> result
                }
            }
        }
        val cached: suspend () -> AppResult<User> = {
            cachedUser(session.userId)?.let { AppResult.Success(it) }
                ?: when (val mockResult = mockUserRepository.getCurrentUser()) {
                    is AppResult.Success -> {
                        runCatching { dao.cacheUser(mockResult.data) }
                        _currentUser.value = mockResult.data
                        mockResult
                    }
                    is AppResult.Failure -> mockResult
                }
        }
        if (!networkMonitor.isOnline.value) return cached()
        return when (val result = executeApi { api.getMe() }) {
            is AppResult.Success -> {
                val user = ApiMappers.toUser(result.data)
                dao.cacheUser(user)
                _currentUser.value = user
                AppResult.Success(user)
            }

            is AppResult.Failure -> {
                if (result.error is AppError.Network || result.error is AppError.NotFound || result.error is AppError.Unknown) {
                    cached()
                } else {
                    AppResult.Failure(result.error)
                }
            }
        }
    }

    override suspend fun getUser(userId: String): AppResult<User> {
        val session = sessionManager.session.value
        if (session?.userId == userId) return getCurrentUser()
        return cachedUser(userId)?.let { AppResult.Success(publicUser(it)) }
            ?: AppResult.Failure(AppError.NotFound("User profile is not cached."))
    }

    private fun publicUser(user: User): User {
        val ngoProfile = user.ngoProfile?.let { profile ->
            profile.copy(
                registrationNumber = null,
                contactPersonName = "",
                address = Address(
                    line1 = "",
                    city = profile.address.city,
                    state = profile.address.state,
                    pinCode = ""
                ),
                verificationDocumentInfo = "",
                verificationDocuments = emptyList(),
                verificationRejectionReason = null,
                verificationSubmittedAt = null,
                verificationReviewedAt = null
            )
        }
        return user.copy(
            email = "",
            mobile = "",
            donorProfile = null,
            ngoProfile = ngoProfile
        )
    }

    override suspend fun updateProfile(update: ProfileUpdate): AppResult<User> {
        val session = when (val result = requireSession(sessionManager)) {
            is AppResult.Success -> result.data
            is AppResult.Failure -> return result
        }
        val base = _currentUser.value ?: cachedUser(session.userId)
        ?: return AppResult.Failure(AppError.NotFound("User profile is not cached."))

        val local = base.copy(
            displayName = update.displayName,
            mobile = update.mobile,
            donorProfile = base.donorProfile?.let { donorProfile ->
                donorProfile.copy(
                    fullName = update.displayName,
                    organizationName = update.organizationName ?: donorProfile.organizationName,
                    category = update.donorCategory ?: donorProfile.category,
                    address = update.address
                )
            },
            ngoProfile = base.ngoProfile?.let { ngoProfile ->
                ngoProfile.copy(
                    ngoName = update.organizationName ?: ngoProfile.ngoName,
                    contactPersonName = update.contactPersonName ?: ngoProfile.contactPersonName,
                    address = update.address,
                    operatingArea = update.operatingArea ?: ngoProfile.operatingArea,
                    estimatedDistributionCapacity = update.estimatedDistributionCapacity
                        ?: ngoProfile.estimatedDistributionCapacity
                )
            }
        )

        val offline: suspend () -> AppResult<User> = {
            dao.upsertUser(RoomEntityMapper.toEntity(local).copy(sync = dirtySync()))
            dao.enqueueProfileOperation(local)
            _currentUser.value = local
            AppResult.Success(local)
        }
        if (!networkMonitor.isOnline.value) return offline()
        return when (
            val result = executeApi { api.updateProfile(profileBody(update)) }
        ) {
            is AppResult.Success -> getCurrentUser()
            is AppResult.Failure -> result.error.onNetworkFailure(offline)
        }
    }

    override suspend fun submitNgoVerification(
        userId: String,
        submission: NgoVerificationSubmission
    ): AppResult<User> {
        val session = when (val result = requireSession(sessionManager)) {
            is AppResult.Success -> result.data
            is AppResult.Failure -> return result
        }
        val profile = cachedUser(userId) ?: _currentUser.value
        ?: return AppResult.Failure(AppError.NotFound("User profile is not cached."))
        val ngoProfile = profile.ngoProfile
            ?: return AppResult.Failure(AppError.Validation(message = "Current user is not an NGO."))

        val local = profile.copy(
            ngoProfile = ngoProfile.copy(
                verificationStatus = NgoVerificationStatus.PENDING,
                verificationDocumentInfo = submission.documentInfo,
                verificationDocuments = submission.documents,
                verificationSubmittedAt = System.currentTimeMillis(),
                verificationRejectionReason = null
            )
        )
        val offline: suspend () -> AppResult<User> = {
            dao.upsertNgoProfile(
                RoomEntityMapper.toEntity(local.id, local.ngoProfile!!).copy(sync = dirtySync())
            )
            dao.enqueueProfileOperation(local)
            _currentUser.value = local
            AppResult.Success(local)
        }
        if (!networkMonitor.isOnline.value || session.userId != userId) return offline()
        return when (
            val result = executeApi { api.submitVerification(verificationBody(submission)) }
        ) {
            is AppResult.Success -> getCurrentUser()
            is AppResult.Failure -> result.error.onNetworkFailure(offline)
        }
    }

    override suspend fun setNgoVerificationStatus(
        adminToken: AdminAccessToken?,
        userId: String,
        status: NgoVerificationStatus,
        rejectionReason: String?,
        accountStatus: AccountStatus?,
        reviewedAt: Long?
    ): AppResult<User> {
        val token = adminToken ?: return AppResult.Failure(AppError.Unauthorized())
        val authorization = "Bearer ${token.value}"
        val body = decisionBody(rejectionReason, accountStatus, reviewedAt)
        val call: suspend () -> Response<JsonObject> = when (status) {
            NgoVerificationStatus.VERIFIED -> {
                { api.approveNgo(authorization, userId, body) }
            }

            NgoVerificationStatus.REJECTED -> {
                { api.rejectNgo(authorization, userId, body) }
            }

            NgoVerificationStatus.SUSPENDED -> {
                { api.suspendNgo(authorization, userId, body) }
            }

            NgoVerificationStatus.UNDER_REVIEW -> {
                { api.markNgoUnderReview(authorization, userId, body) }
            }

            else -> {
                { api.markNgoUnderReview(authorization, userId, body) }
            }
        }
        val isCurrentUser = sessionManager.session.value?.userId == userId
        val result = executeApi { call() }
        if (result is AppResult.Failure && result.error !is AppError.Network) {
            return AppResult.Failure(result.error)
        }
        if (isCurrentUser && result is AppResult.Success) {
            when (val refreshed = getCurrentUser()) {
                is AppResult.Success -> return refreshed
                is AppResult.Failure -> if (refreshed.error !is AppError.Network) {
                    return refreshed
                }
            }
        }
        val cached = cachedUser(userId)
            ?: return AppResult.Failure(AppError.NotFound("User profile is not cached."))
        val updated = cached.copy(
            ngoProfile = cached.ngoProfile?.let { profile ->
                profile.copy(
                    verificationStatus = status,
                    verificationRejectionReason = rejectionReason,
                    verificationReviewedAt = reviewedAt ?: profile.verificationReviewedAt,
                    accountStatus = accountStatus ?: profile.accountStatus
                )
            }
        )
        dao.cacheUser(updated)
        if (isCurrentUser) _currentUser.value = updated
        return AppResult.Success(updated)
    }

    private suspend fun cachedUser(userId: String): User? =
        dao.getUserWithProfiles(userId)?.let(RoomEntityMapper::toDomain)

    private fun decisionBody(
        reason: String?,
        status: AccountStatus?,
        reviewedAt: Long?
    ): JsonObject = buildJsonObject {
        reason?.let {
            put("reason", it)
            put("rejectionReason", it)
            put("note", it)
        }
        status?.let { put("accountStatus", it.name) }
        reviewedAt?.let { put("reviewedAt", it) }
    }
}
