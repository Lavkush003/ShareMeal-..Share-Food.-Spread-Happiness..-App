package com.sharemeal.app.data.api

import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.core.network.NetworkMonitor
import com.sharemeal.app.core.session.SessionManager
import com.sharemeal.app.data.local.database.RoomEntityMapper
import com.sharemeal.app.data.local.database.ShareMealDao
import com.sharemeal.app.domain.model.DonationDraft
import com.sharemeal.app.domain.model.DonationStatus
import com.sharemeal.app.domain.model.FoodDonation
import com.sharemeal.app.domain.repository.DonationRepository
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Singleton
class ApiDonationRepository @Inject constructor(
    private val api: ShareMealApi,
    private val dao: ShareMealDao,
    private val sessionManager: SessionManager,
    private val networkMonitor: NetworkMonitor
) : DonationRepository {

    override val donations: StateFlow<List<FoodDonation>> = dao.observeDonations()
        .map { entities -> entities.map(RoomEntityMapper::toDomain) }
        .stateIn(repositoryScope, SharingStarted.Eagerly, emptyList())

    override suspend fun publishDonation(draft: DonationDraft): AppResult<FoodDonation> {
        val session = when (val result = requireSession(sessionManager)) {
            is AppResult.Success -> result.data
            is AppResult.Failure -> return result
        }
        val offline: suspend () -> AppResult<FoodDonation> = {
            val local = RoomEntityMapper.toDomain(
                draft = draft,
                donorId = session.userId,
                id = "local_${UUID.randomUUID()}"
            )
            dao.cacheDirtyDonation(local)
            dao.enqueueDonationCreated(local)
            AppResult.Success(local)
        }
        if (!networkMonitor.isOnline.value) return offline()
        return when (val result = executeApi { api.createDonation(ApiMappers.toDonationBody(draft)) }) {
            is AppResult.Success -> {
                val donation = ApiMappers.toDonation(result.data)
                dao.cacheDonations(listOf(donation))
                AppResult.Success(donation)
            }

            is AppResult.Failure -> result.error.onNetworkFailure(offline)
        }
    }

    override suspend fun getDonationById(donationId: String): AppResult<FoodDonation> {
        val cached: suspend () -> AppResult<FoodDonation> = {
            dao.getDonation(donationId)?.let(RoomEntityMapper::toDomain)
                ?.let { AppResult.Success(it) }
                ?: AppResult.Failure(AppError.NotFound("Donation is not cached."))
        }
        if (!networkMonitor.isOnline.value) return cached()
        return when (val result = executeApi { api.getDonation(donationId) }) {
            is AppResult.Success -> {
                val donation = ApiMappers.toDonation(result.data)
                dao.cacheDonations(listOf(donation))
                AppResult.Success(donation)
            }

            is AppResult.Failure -> result.error.onNetworkFailure(cached)
        }
    }

    override suspend fun updateDonationAllocation(
        donationId: String,
        remainingQuantity: Int,
        status: DonationStatus
    ): AppResult<FoodDonation> {
        val offline: suspend () -> AppResult<FoodDonation> = {
            val current = dao.getDonation(donationId)?.let(RoomEntityMapper::toDomain)
            if (current == null) {
                AppResult.Failure(AppError.NotFound("Donation is not cached."))
            } else {
                val local = current.copy(remainingQuantity = remainingQuantity, status = status)
                dao.cacheDirtyDonation(local)
                dao.enqueueDonationUpdate(local)
                AppResult.Success(local)
            }
        }
        if (!networkMonitor.isOnline.value) return offline()
        val body = buildJsonObject {
            put("remainingQuantity", remainingQuantity)
            put("status", status.name)
        }
        return when (val result = executeApi { api.updateDonation(donationId, body) }) {
            is AppResult.Success -> {
                val donation = ApiMappers.toDonation(result.data)
                dao.cacheDonations(listOf(donation))
                AppResult.Success(donation)
            }

            is AppResult.Failure -> result.error.onNetworkFailure(offline)
        }
    }

    override suspend fun refreshDonations(): AppResult<Unit> {
        if (!networkMonitor.isOnline.value) return AppResult.Success(Unit)
        return when (val result = executeApi { api.getMyDonations(pageSize = 100) }) {
            is AppResult.Success -> {
                dao.cacheDonations(result.data.items.map(ApiMappers::toDonation))
                AppResult.Success(Unit)
            }

            is AppResult.Failure -> when (result.error) {
                is AppError.Network -> AppResult.Success(Unit)
                else -> AppResult.Failure(result.error)
            }
        }
    }
}
