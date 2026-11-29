package com.sharemeal.app.feature.notifications

import android.Manifest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sharemeal.app.R
import com.sharemeal.app.core.notification.NotificationPermissions
import com.sharemeal.app.core.notification.rememberNotificationPermissionLauncher
import com.sharemeal.app.core.ui.Spacing
import com.sharemeal.app.core.ui.components.FeedbackBanner
import com.sharemeal.app.core.ui.components.FeedbackType
import com.sharemeal.app.core.ui.components.InfoBanner
import com.sharemeal.app.core.ui.components.ShareMealTopAppBar
import com.sharemeal.app.domain.model.AppNotificationType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationPreferencesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NotificationPreferencesViewModel = hiltViewModel()
) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showPermissionRationale by remember { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }
    val permissionLauncher = rememberNotificationPermissionLauncher { granted ->
        if (granted) {
            viewModel.setLocalEnabled(true)
        } else {
            permissionDenied = true
        }
    }

    if (showPermissionRationale) {
        AlertDialog(
            onDismissRequest = { showPermissionRationale = false },
            title = { Text(text = stringResource(R.string.notification_permission_title)) },
            text = { Text(text = stringResource(R.string.notification_permission_rationale)) },
            confirmButton = {
                TextButton(onClick = {
                    showPermissionRationale = false
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }) {
                    Text(text = stringResource(R.string.location_permission_allow))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionRationale = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            ShareMealTopAppBar(
                title = stringResource(R.string.notification_preferences_title),
                onBack = onBack
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = Spacing.lg, vertical = Spacing.md)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            InfoBanner(message = stringResource(R.string.notification_preferences_notice))

            if (permissionDenied) {
                FeedbackBanner(
                    message = stringResource(R.string.notification_permission_denied),
                    type = FeedbackType.ERROR
                )
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                ListItem(
                    headlineContent = {
                        Text(text = stringResource(R.string.notification_pref_local))
                    },
                    supportingContent = {
                        Text(text = stringResource(R.string.notification_pref_local_body))
                    },
                    trailingContent = {
                        Switch(
                            checked = preferences.localNotificationsEnabled,
                            onCheckedChange = { enabled ->
                                permissionDenied = false
                                if (enabled && !NotificationPermissions.isGranted(context)) {
                                    showPermissionRationale = true
                                } else {
                                    viewModel.setLocalEnabled(enabled)
                                }
                            }
                        )
                    }
                )
            }

            Text(
                text = stringResource(R.string.notification_pref_categories),
                style = MaterialTheme.typography.titleMedium
            )

            NotificationCategory.entries.forEach { category ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    ListItem(
                        headlineContent = { Text(text = stringResource(category.labelRes)) },
                        trailingContent = {
                            Switch(
                                checked = preferences.isEnabled(category.type),
                                onCheckedChange = { enabled ->
                                    viewModel.setCategoryEnabled(category.type, enabled)
                                }
                            )
                        }
                    )
                }
            }
        }
    }
}

private enum class NotificationCategory(
    val type: AppNotificationType,
    val labelRes: Int
) {
    NEW_REQUEST(AppNotificationType.NEW_REQUEST, R.string.notification_pref_new_request),
    REQUEST_APPROVED(AppNotificationType.REQUEST_APPROVED, R.string.notification_pref_request_approved),
    REQUEST_REJECTED(AppNotificationType.REQUEST_REJECTED, R.string.notification_pref_request_rejected),
    PICKUP_REMINDER(AppNotificationType.PICKUP_REMINDER, R.string.notification_pref_pickup_reminder),
    PICKUP_SCHEDULED(AppNotificationType.PICKUP_SCHEDULED, R.string.notification_pref_pickup_scheduled),
    COLLECTION(AppNotificationType.PICKUP_COLLECTED, R.string.notification_pref_collection),
    DISTRIBUTION(AppNotificationType.DISTRIBUTION_CONFIRMED, R.string.notification_pref_distribution),
    VERIFICATION(AppNotificationType.NGO_VERIFICATION_UPDATE, R.string.notification_pref_verification),
    SAFETY(AppNotificationType.SAFETY_ALERT, R.string.notification_pref_safety)
}
