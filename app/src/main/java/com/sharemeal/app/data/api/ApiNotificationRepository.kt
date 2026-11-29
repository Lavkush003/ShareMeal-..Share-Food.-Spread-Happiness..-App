package com.sharemeal.app.data.api

import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.core.session.SessionManager
import com.sharemeal.app.data.local.database.RoomEntityMapper
import com.sharemeal.app.data.local.database.ShareMealDao
import com.sharemeal.app.domain.model.AppNotification
import com.sharemeal.app.domain.model.AppNotificationType
import com.sharemeal.app.domain.repository.NotificationRepository
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class ApiNotificationRepository @Inject constructor(
    private val api: ShareMealApi,
    private val dao: ShareMealDao,
    private val sessionManager: SessionManager
) : NotificationRepository {

    override val notifications: StateFlow<List<AppNotification>> = sessionManager.session
        .flatMapLatest { session ->
            if (session == null) {
                flowOf(emptyList())
            } else {
                dao.observeNotifications(session.userId).map { entities ->
                    entities.map(RoomEntityMapper::toDomain)
                }
            }
        }
        .stateIn(repositoryScope, SharingStarted.Eagerly, emptyList())

    override suspend fun getNotificationsFor(userId: String): AppResult<List<AppNotification>> {
        val cached: suspend () -> AppResult<List<AppNotification>> = {
            AppResult.Success(
                dao.observeNotifications(userId).first().map(RoomEntityMapper::toDomain)
            )
        }
        return when (val result = executeApi { api.getNotifications(pageSize = 100) }) {
            is AppResult.Success -> {
                val notifications = result.data.items.map(ApiMappers::toNotification)
                dao.cacheNotifications(notifications)
                AppResult.Success(notifications.filter { it.recipientId == userId })
            }

            is AppResult.Failure -> when (result.error) {
                is AppError.Network -> cached()
                else -> AppResult.Failure(result.error)
            }
        }
    }

    override suspend fun markRead(notificationId: String): AppResult<Unit> {
        return when (val result = executeApi { api.markNotificationRead(notificationId) }) {
            is AppResult.Success -> {
                dao.markNotificationRead(notificationId)
                AppResult.Success(Unit)
            }

            is AppResult.Failure -> when (result.error) {
                is AppError.Network -> {
                    dao.markNotificationRead(notificationId)
                    AppResult.Success(Unit)
                }

                else -> AppResult.Failure(result.error)
            }
        }
    }

    override suspend fun markAllRead(userId: String): AppResult<Unit> {
        return when (val result = executeApi { api.markAllNotificationsRead() }) {
            is AppResult.Success -> {
                dao.markAllNotificationsRead(userId)
                AppResult.Success(Unit)
            }

            is AppResult.Failure -> when (result.error) {
                is AppError.Network -> {
                    dao.markAllNotificationsRead(userId)
                    AppResult.Success(Unit)
                }

                else -> AppResult.Failure(result.error)
            }
        }
    }

    override suspend fun postLocalNotification(
        recipientId: String,
        type: AppNotificationType,
        title: String,
        body: String,
        requestId: String?,
        donationId: String?
    ): AppResult<AppNotification> {
        val notification = AppNotification(
            id = "local_${UUID.randomUUID()}",
            recipientId = recipientId,
            type = type,
            title = title,
            body = body,
            requestId = requestId,
            donationId = donationId,
            createdAt = System.currentTimeMillis()
        )
        dao.upsertNotifications(listOf(RoomEntityMapper.toEntity(notification)))
        return AppResult.Success(notification)
    }
}
