package com.sharemeal.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sharemeal.app.core.config.AppConfig
import com.sharemeal.app.core.navigation.NotificationDeepLink
import com.sharemeal.app.core.navigation.ShareMealApp
import com.sharemeal.app.ui.theme.ShareMealTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var appConfig: AppConfig

    private var pendingDeepLink by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingDeepLink = NotificationDeepLink.routeFromUriString(intent.dataString)
        setContent {
            ShareMealTheme {
                ShareMealApp(
                    isMockMode = appConfig.isMockMode,
                    deepLinkRoute = pendingDeepLink,
                    onDeepLinkConsumed = { pendingDeepLink = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingDeepLink = NotificationDeepLink.routeFromUriString(intent.dataString)
    }
}
