package com.sharemeal.app.feature.maps

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.sharemeal.app.core.config.AppConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class LocationMapViewModel @Inject constructor(
    val appConfig: AppConfig
) : ViewModel()
