package com.sharemeal.app.feature.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sharemeal.app.domain.model.AppNotificationType
import com.sharemeal.app.domain.repository.NotificationPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class NotificationPreferencesViewModel @Inject constructor(
    private val repository: NotificationPreferencesRepository
) : ViewModel() {

    val preferences: StateFlow<com.sharemeal.app.domain.notification.NotificationPreferences> =
        repository.preferences

    fun setLocalEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setLocalNotificationsEnabled(enabled) }
    }

    fun setCategoryEnabled(type: AppNotificationType, enabled: Boolean) {
        viewModelScope.launch { repository.setCategoryEnabled(type, enabled) }
    }
}
