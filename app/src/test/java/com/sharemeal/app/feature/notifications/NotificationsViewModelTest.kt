package com.sharemeal.app.feature.notifications

import com.sharemeal.app.domain.model.AppNotification
import com.sharemeal.app.domain.model.AppNotificationType
import com.sharemeal.app.domain.model.User
import com.sharemeal.app.domain.model.UserRole
import com.sharemeal.app.testutil.FakeNotificationRepository
import com.sharemeal.app.testutil.FakeUserRepository
import com.sharemeal.app.testutil.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class NotificationsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val user = User(
        id = "ngo-1",
        email = "ngo@test.dev",
        mobile = "9000000001",
        role = UserRole.NGO,
        displayName = "Test NGO",
        createdAt = 0L
    )

    private fun notification(id: String, createdAt: Long) = AppNotification(
        id = id,
        recipientId = user.id,
        type = AppNotificationType.NEW_REQUEST,
        title = "New request",
        body = "A donor submitted surplus food",
        requestId = "req-1",
        createdAt = createdAt
    )

    @Test
    fun `notifications are filtered by current user and sorted newest first`() = runTest(
        mainDispatcherRule.testDispatcher
    ) {
        val repository = FakeNotificationRepository()
        repository.add(notification("old", 100L))
        repository.add(notification("new", 200L))
        repository.add(notification("other", 300L).copy(recipientId = "ngo-2"))
        val vm = NotificationsViewModel(repository, FakeUserRepository(user))
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf("new", "old"), vm.uiState.value.notifications.map { it.id })
        assertEquals(false, vm.uiState.value.isLoading)
    }

    @Test
    fun `mark read updates the selected notification`() = runTest(mainDispatcherRule.testDispatcher) {
        val repository = FakeNotificationRepository()
        repository.add(notification("n1", 100L))
        val vm = NotificationsViewModel(repository, FakeUserRepository(user))
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        vm.markRead("n1")
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(vm.uiState.value.notifications.first { it.id == "n1" }.isRead)
    }

    @Test
    fun `mark all read updates every notification for current user`() = runTest(
        mainDispatcherRule.testDispatcher
    ) {
        val repository = FakeNotificationRepository()
        repository.add(notification("n1", 100L))
        repository.add(notification("n2", 200L))
        val vm = NotificationsViewModel(repository, FakeUserRepository(user))
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        vm.markAllRead()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(vm.uiState.value.notifications.all { it.isRead })
    }
}
