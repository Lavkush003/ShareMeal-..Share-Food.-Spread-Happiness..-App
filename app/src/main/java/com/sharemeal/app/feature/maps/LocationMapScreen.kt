package com.sharemeal.app.feature.maps

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.sharemeal.app.R
import com.sharemeal.app.core.ui.components.ShareMealTopAppBar
import com.sharemeal.app.domain.location.MapMarker
import com.sharemeal.app.domain.location.MapMarkerKind
import com.sharemeal.app.domain.model.GeoPoint

@Composable
fun LocationMapScreen(
    onBack: () -> Unit,
    onConfirm: (GeoPoint) -> Unit,
    initialPoint: GeoPoint? = null,
    modifier: Modifier = Modifier,
    viewModel: LocationMapViewModel = hiltViewModel()
) {
    var selectedPoint by remember(initialPoint) { mutableStateOf(initialPoint) }
    val center = selectedPoint ?: DEFAULT_CENTER
    val markerLabel = stringResource(R.string.map_marker_selected_point)
    val markers = remember(selectedPoint, markerLabel) {
        selectedPoint?.let {
            listOf(
                MapMarker(
                    point = it,
                    title = markerLabel,
                    kind = MapMarkerKind.SEARCH_CENTER
                )
            )
        } ?: emptyList()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            ShareMealTopAppBar(
                title = stringResource(R.string.location_map_title),
                onBack = onBack,
                actions = {
                    if (selectedPoint != null) {
                        IconButton(onClick = { onConfirm(selectedPoint!!) }) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = stringResource(R.string.action_confirm)
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            ShareMealMap(
                useMapbox = viewModel.appConfig.useMapbox,
                markers = markers,
                center = center,
                onMapClick = { point -> selectedPoint = point }
            )
        }
    }
}

private val DEFAULT_CENTER = GeoPoint(20.5937, 78.9629)
