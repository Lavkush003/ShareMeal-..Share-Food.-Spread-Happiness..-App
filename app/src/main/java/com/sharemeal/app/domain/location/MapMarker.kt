package com.sharemeal.app.domain.location

import com.sharemeal.app.domain.model.GeoPoint

enum class MapMarkerKind {
    DONATION,
    NGO,
    SEARCH_CENTER
}

data class MapMarker(
    val point: GeoPoint,
    val title: String,
    val subtitle: String? = null,
    val kind: MapMarkerKind,
    val donationId: String? = null
)
