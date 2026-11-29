package com.sharemeal.app.feature.notifications

import com.sharemeal.app.domain.model.AppNotificationType
import com.sharemeal.app.testutil.FakeNotificationPreferencesRepository
import com.sharemeal.app.testutil.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class NotificationPreferencesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `master switch is persisted through repository`() = runTest(mainDispatcherRule.testDispatcher) {
        val repository = FakeNotificationPreferencesRepository()
        val vm = NotificationPreferencesViewModel(repository)

        vm.setLocalEnabled(false)
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(vm.preferences.value.localNotificationsEnabled)
    }

    @Test
    fun `category switch updates only that category`() = runTest(mainDispatcherRule.testDispatcher) {
        val repository = FakeNotificationPreferencesRepository()
        val vm = NotificationPreferencesViewModel(repository)

        vm.setCategoryEnabled(AppNotificationType.PICKUP_REMINDER, false)
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(vm.preferences.value.isEnabled(AppNotificationType.PICKUP_REMINDER))
        assertTrue(vm.preferences.value.isEnabled(AppNotificationType.PICKUP_SCHEDULED))
    }
}
