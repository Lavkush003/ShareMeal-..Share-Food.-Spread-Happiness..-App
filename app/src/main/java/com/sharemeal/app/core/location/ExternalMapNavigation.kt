package com.sharemeal.app.core.location

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.sharemeal.app.domain.model.GeoPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExternalMapNavigation @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun openDirections(point: GeoPoint, label: String? = null) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(MapDirections.geoUri(point, label)))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}
