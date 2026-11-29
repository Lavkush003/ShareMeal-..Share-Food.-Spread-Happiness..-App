package com.sharemeal.app.feature.location

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sharemeal.app.R
import com.sharemeal.app.core.location.LocationPermissions
import com.sharemeal.app.core.location.rememberLocationPermissionLauncher
import com.sharemeal.app.core.ui.Spacing
import com.sharemeal.app.core.ui.components.FeedbackBanner
import com.sharemeal.app.core.ui.components.FeedbackType
import com.sharemeal.app.core.ui.components.InfoBanner
import com.sharemeal.app.core.ui.components.ShareMealButton
import com.sharemeal.app.core.ui.components.ShareMealOutlinedButton
import com.sharemeal.app.core.ui.components.ShareMealTopAppBar
import com.sharemeal.app.domain.location.SearchLocationSource
import com.sharemeal.app.domain.model.GeoPoint

@Composable
fun LocationPickerScreen(
    onBack: () -> Unit,
    onOpenMap: () -> Unit,
    mapPoint: GeoPoint? = null,
    onMapPointConsumed: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: LocationPickerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showPermissionRationale by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLocationPermissionLauncher { granted ->
        viewModel.onPermissionResult(granted)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            if (event is LocationPickerEvent.RequestLocationPermission) {
                showPermissionRationale = true
            }
        }
    }

    LaunchedEffect(mapPoint) {
        if (mapPoint != null) {
            viewModel.onMapPointSelected(mapPoint)
            onMapPointConsumed()
        }
    }

    if (showPermissionRationale) {
        BackHandler { showPermissionRationale = false }
        AlertDialog(
            onDismissRequest = { showPermissionRationale = false },
            title = { Text(text = stringResource(R.string.location_permission_title)) },
            text = { Text(text = stringResource(R.string.location_permission_rationale)) },
            confirmButton = {
                TextButton(onClick = {
                    showPermissionRationale = false
                    permissionLauncher.launch(LocationPermissions.REQUIRED)
                }) {
                    Text(text = stringResource(R.string.location_permission_allow))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showPermissionRationale = false
                    viewModel.onPermissionResult(false)
                }) {
                    Text(text = stringResource(R.string.location_permission_deny))
                }
            }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            ShareMealTopAppBar(
                title = stringResource(R.string.location_picker_title),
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
            InfoBanner(message = stringResource(R.string.location_privacy_notice))

            ShareMealButton(
                text = stringResource(R.string.location_use_current),
                onClick = viewModel::useCurrentLocation,
                isLoading = state.isBusy,
                icon = Icons.Rounded.MyLocation
            )

            Text(
                text = stringResource(R.string.location_manual_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                LocationSearchSource.entries.forEach { entry ->
                    FilterChip(
                        selected = state.source == entry.source,
                        onClick = { viewModel.onSourceChange(entry.source) },
                        label = { Text(text = stringResource(entry.labelRes)) }
                    )
                }
            }

            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(text = stringResource(sourceLabelRes(state.source))) },
                singleLine = true,
                leadingIcon = {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null
                    )
                }
            )

            ShareMealButton(
                text = stringResource(R.string.location_search_action),
                onClick = viewModel::search,
                isLoading = state.isBusy
            )

            ShareMealOutlinedButton(
                text = stringResource(R.string.location_open_map),
                onClick = onOpenMap,
                icon = Icons.Rounded.Map
            )

            Text(
                text = stringResource(
                    R.string.location_radius_label,
                    state.radiusKm
                ),
                style = MaterialTheme.typography.titleMedium
            )
            Slider(
                value = state.radiusKm.toFloat(),
                onValueChange = { viewModel.onRadiusChange(it.toDouble()) },
                onValueChangeFinished = viewModel::commitRadius,
                valueRange = MIN_RADIUS..MAX_RADIUS,
                steps = 19
            )

            state.selectedLocation?.let { location ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(Spacing.md)) {
                        Text(
                            text = stringResource(R.string.location_selected_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = location.label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(
                                R.string.location_coordinates,
                                location.point.latitude,
                                location.point.longitude
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            state.messageRes?.let { messageRes ->
                FeedbackBanner(
                    message = stringResource(messageRes),
                    type = if (state.selectedLocation != null &&
                        messageRes in setOf(
                            R.string.location_current_success,
                            R.string.location_search_success,
                            R.string.location_map_selected
                        )
                    ) FeedbackType.SUCCESS else FeedbackType.ERROR
                )
            }

            Spacer(modifier = Modifier.height(Spacing.xl))
        }
    }
}

private enum class LocationSearchSource(val source: SearchLocationSource, val labelRes: Int) {
    ADDRESS(SearchLocationSource.MANUAL_ADDRESS, R.string.location_source_address),
    CITY(SearchLocationSource.CITY, R.string.location_source_city),
    PIN_CODE(SearchLocationSource.PIN_CODE, R.string.location_source_pin)
}

private fun sourceLabelRes(source: SearchLocationSource): Int = when (source) {
    SearchLocationSource.CITY -> R.string.location_search_city_hint
    SearchLocationSource.PIN_CODE -> R.string.location_search_pin_hint
    else -> R.string.location_search_address_hint
}

private val MIN_RADIUS = 0.5f
private val MAX_RADIUS = 100f
