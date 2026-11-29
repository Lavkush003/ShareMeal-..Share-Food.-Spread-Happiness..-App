package com.sharemeal.app.core.location

import com.sharemeal.app.domain.model.GeoPoint
import java.net.URLEncoder

object MapDirections {
    fun geoUri(point: GeoPoint, label: String? = null): String {
        val coordinates = "${point.latitude},${point.longitude}"
        val query = if (label.isNullOrBlank()) coordinates else "$coordinates(${encode(label)})"
        return "geo:$coordinates?q=$query"
    }

    private fun encode(value: String): String =
        runCatching { URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20") }
            .getOrDefault(value)
}
