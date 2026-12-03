package com.sharemeal.app.feature.donation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sharemeal.app.R
import com.sharemeal.app.core.ui.Spacing
import com.sharemeal.app.core.ui.components.EmptyState
import com.sharemeal.app.core.ui.components.ShareMealTopAppBar
import com.sharemeal.app.domain.model.FoodDiscoveryItem
import com.sharemeal.app.feature.discovery.components.FoodCard

@Composable
fun DonorDonationsScreen(
    onBack: () -> Unit,
    onAddDonation: () -> Unit,
    onDonationSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DonorDonationsViewModel = hiltViewModel()
) {
    val donations by viewModel.donations.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            ShareMealTopAppBar(
                title = stringResource(R.string.donor_action_donations_title),
                onBack = onBack
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddDonation) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.donor_action_add_title)
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (donations.isEmpty()) {
                EmptyState(
                    title = stringResource(R.string.donor_requests_empty_title),
                    message = stringResource(R.string.donor_requests_empty_body),
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md)
                ) {
                    items(items = donations, key = { it.id }) { donation ->
                        val item = FoodDiscoveryItem(
                            donation = donation,
                            donorName = "",
                            distanceKm = null
                        )
                        FoodCard(
                            item = item,
                            onClick = { onDonationSelected(donation.id) }
                        )
                    }
                }
            }
        }
    }
}
