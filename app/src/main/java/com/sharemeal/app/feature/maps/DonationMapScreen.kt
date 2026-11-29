package com.sharemeal.app.feature.maps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sharemeal.app.R
import com.sharemeal.app.core.ui.Spacing
import com.sharemeal.app.core.ui.components.ShareMealTopAppBar
import com.sharemeal.app.domain.location.MapMarker

@Composable
fun DonationMapScreen(
    onBack: () -> Unit,
    onDonationSelected: (String) -> Unit,
    onChangeLocation: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DonationMapViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            ShareMealTopAppBar(
                title = stringResource(R.string.donation_map_title),
                onBack = onBack,
                actions = {
                    IconButton(onClick = onChangeLocation) {
                        Icon(
                            imageVector = Icons.Rounded.Place,
                            contentDescription = stringResource(R.string.discovery_change_location)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            ShareMealMap(
                useMapbox = state.useMapbox,
                markers = state.markers,
                center = state.center,
                onMarkerClick = viewModel::onMarkerSelected
            )

            state.selectedMarker?.let { marker ->
                SelectedMarkerCard(
                    marker = marker,
                    onViewDetails = { marker.donationId?.let(onDonationSelected) },
                    onDirections = viewModel::openDirections,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(Spacing.lg)
                )
            }
        }
    }
}

@Composable
private fun SelectedMarkerCard(
    marker: MapMarker,
    onViewDetails: () -> Unit,
    onDirections: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Text(
                text = marker.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            marker.subtitle?.let { subtitle ->
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                if (marker.donationId != null) {
                    Button(onClick = onViewDetails, modifier = Modifier.weight(1f)) {
                        Text(text = stringResource(R.string.donation_map_view_details))
                    }
                }
                Button(onClick = onDirections, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Rounded.Navigation,
                        contentDescription = null
                    )
                    Text(text = stringResource(R.string.donation_map_directions))
                }
            }
        }
    }
}
