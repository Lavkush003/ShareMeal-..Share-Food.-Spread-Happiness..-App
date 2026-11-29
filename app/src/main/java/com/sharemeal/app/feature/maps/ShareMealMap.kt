package com.sharemeal.app.feature.maps

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.mapbox.geojson.Point
import com.mapbox.maps.MapboxExperimental
import com.mapbox.maps.extension.compose.MapboxMap
import com.mapbox.maps.extension.compose.animation.viewport.rememberMapViewportState
import com.mapbox.maps.extension.compose.annotation.Marker
import com.mapbox.maps.plugin.gestures.OnMapClickListener
import com.sharemeal.app.R
import com.sharemeal.app.core.ui.Spacing
import com.sharemeal.app.core.ui.components.InfoBanner
import com.sharemeal.app.domain.location.MapMarker
import com.sharemeal.app.domain.location.MapMarkerKind
import com.sharemeal.app.domain.model.GeoPoint

@Composable
fun ShareMealMap(
    useMapbox: Boolean,
    markers: List<MapMarker>,
    center: GeoPoint,
    modifier: Modifier = Modifier,
    onMarkerClick: (MapMarker) -> Unit = {},
    onMapClick: ((GeoPoint) -> Unit)? = null
) {
    if (useMapbox) {
        MapboxMapContent(
            modifier = modifier,
            markers = markers,
            center = center,
            onMarkerClick = onMarkerClick,
            onMapClick = onMapClick
        )
    } else {
        AddressOnlyMap(
            modifier = modifier,
            markers = markers,
            onMarkerClick = onMarkerClick
        )
    }
}

@OptIn(MapboxExperimental::class)
@Composable
private fun MapboxMapContent(
    markers: List<MapMarker>,
    center: GeoPoint,
    modifier: Modifier,
    onMarkerClick: (MapMarker) -> Unit,
    onMapClick: ((GeoPoint) -> Unit)?
) {
    val viewportState = rememberMapViewportState {
        setCameraOptions {
            center(Point.fromLngLat(center.longitude, center.latitude))
            zoom(DEFAULT_ZOOM)
        }
    }
    LaunchedEffect(center) {
        viewportState.setCameraOptions {
            center(Point.fromLngLat(center.longitude, center.latitude))
            zoom(DEFAULT_ZOOM)
        }
    }
    val clickListener = remember(onMapClick) {
        onMapClick?.let { callback ->
            OnMapClickListener { point ->
                callback(GeoPoint(point.latitude(), point.longitude()))
                true
            }
        }
    }
    MapboxMap(
        modifier = modifier.fillMaxSize(),
        mapViewportState = viewportState,
        onMapClickListener = clickListener
    ) {
        markers.forEach { marker ->
            Marker(
                point = Point.fromLngLat(marker.point.longitude, marker.point.latitude),
                color = markerColor(marker.kind),
                text = marker.title,
                onClick = { onMarkerClick(marker) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddressOnlyMap(
    markers: List<MapMarker>,
    modifier: Modifier,
    onMarkerClick: (MapMarker) -> Unit
) {
    Column(
        modifier = modifier.fillMaxSize().padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        InfoBanner(message = stringResource(R.string.map_address_only_notice))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            items(items = markers, key = { it.title + it.kind.name }) { marker ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onMarkerClick(marker) }
                ) {
                    ListItem(
                        headlineContent = { Text(text = marker.title) },
                        supportingContent = {
                            Text(text = marker.subtitle ?: stringResource(marker.kind.labelRes()))
                        },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Rounded.Place,
                                contentDescription = null,
                                tint = markerColor(marker.kind)
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun markerColor(kind: MapMarkerKind): Color = when (kind) {
    MapMarkerKind.DONATION -> MaterialTheme.colorScheme.primary
    MapMarkerKind.NGO -> MaterialTheme.colorScheme.tertiary
    MapMarkerKind.SEARCH_CENTER -> MaterialTheme.colorScheme.error
}

@Composable
private fun MapMarkerKind.labelRes(): Int = when (this) {
    MapMarkerKind.DONATION -> R.string.map_marker_donation
    MapMarkerKind.NGO -> R.string.map_marker_ngo
    MapMarkerKind.SEARCH_CENTER -> R.string.map_marker_center
}

private const val DEFAULT_ZOOM = 12.0
