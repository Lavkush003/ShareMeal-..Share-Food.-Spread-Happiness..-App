package com.sharemeal.app.core.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.sharemeal.app.R
import com.sharemeal.app.core.session.SessionViewModel
import com.sharemeal.app.core.ui.Spacing
import com.sharemeal.app.core.ui.components.FeaturePlaceholderScreen
import com.sharemeal.app.core.ui.components.MockModeBanner
import com.sharemeal.app.core.ui.components.PartnerNgosScreen
import com.sharemeal.app.domain.model.GeoPoint
import com.sharemeal.app.domain.model.UserRole
import com.sharemeal.app.feature.authentication.ForgotPasswordScreen
import com.sharemeal.app.feature.authentication.LoginScreen
import com.sharemeal.app.feature.authentication.RoleSelectionScreen
import com.sharemeal.app.feature.authentication.WelcomeScreen
import com.sharemeal.app.feature.dashboard.DonorDashboardScreen
import com.sharemeal.app.feature.dashboard.NgoDashboardScreen
import com.sharemeal.app.feature.discovery.DonationDetailScreen
import com.sharemeal.app.feature.discovery.FoodDiscoveryScreen
import com.sharemeal.app.feature.donation.DonorDonationsScreen
import com.sharemeal.app.feature.donation.FoodDonationScreen
import com.sharemeal.app.feature.location.LocationPickerScreen
import com.sharemeal.app.feature.maps.DonationMapScreen
import com.sharemeal.app.feature.maps.LocationMapScreen
import com.sharemeal.app.feature.notifications.NotificationPreferencesScreen
import com.sharemeal.app.feature.notifications.NotificationsScreen
import com.sharemeal.app.feature.offline.OfflineSettingsScreen
import com.sharemeal.app.feature.offline.SyncStatusBanner
import com.sharemeal.app.feature.onboarding.OnboardingScreen
import com.sharemeal.app.feature.pickup.PickupActionScreen
import com.sharemeal.app.feature.pickup.PickupActionType
import com.sharemeal.app.feature.pickup.PickupDetailScreen
import com.sharemeal.app.feature.pickup.PickupListMode
import com.sharemeal.app.feature.pickup.PickupListScreen
import com.sharemeal.app.feature.profile.ProfileScreen
import com.sharemeal.app.feature.requests.DonorRequestsScreen
import com.sharemeal.app.feature.requests.NgoRequestsScreen
import com.sharemeal.app.feature.requests.RequestDetailScreen
import com.sharemeal.app.feature.requests.RequestHistoryScreen
import com.sharemeal.app.feature.registration.DonorRegistrationScreen
import com.sharemeal.app.feature.registration.NgoRegistrationScreen
import com.sharemeal.app.feature.safety.ReportSafetyScreen
import com.sharemeal.app.feature.safety.SafetyReportsScreen
import com.sharemeal.app.feature.splash.SplashDestination
import com.sharemeal.app.feature.splash.SplashScreen
import com.sharemeal.app.feature.verification.NgoVerificationScreen

@Composable
fun ShareMealApp(
    isMockMode: Boolean,
    deepLinkRoute: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController()
) {
    val sessionViewModel: SessionViewModel = hiltViewModel()
    val isSessionRestored by sessionViewModel.isSessionRestored.collectAsStateWithLifecycle()
    val currentSession by sessionViewModel.session.collectAsStateWithLifecycle()

    LaunchedEffect(deepLinkRoute, isSessionRestored) {
        if (deepLinkRoute == null || !isSessionRestored) return@LaunchedEffect
        if (navController.currentDestination?.route != deepLinkRoute) {
            navController.navigate(deepLinkRoute) { launchSingleTop = true }
        }
        onDeepLinkConsumed()
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = deepLinkRoute ?: Routes.SPLASH,
                modifier = Modifier.fillMaxSize()
            ) {
                composable(Routes.SPLASH) {
                    SplashScreen(
                        onDestination = { destination ->
                            val route = when (destination) {
                                SplashDestination.ONBOARDING -> Routes.ONBOARDING
                                SplashDestination.WELCOME -> Routes.WELCOME
                                SplashDestination.DONOR_DASHBOARD -> Routes.DONOR_DASHBOARD
                                SplashDestination.NGO_DASHBOARD -> Routes.NGO_DASHBOARD
                            }
                            navController.navigate(route) {
                                popUpTo(Routes.SPLASH) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    )
                }

                composable(Routes.ONBOARDING) {
                    OnboardingScreen(
                        onFinished = {
                            navController.navigate(Routes.WELCOME) {
                                popUpTo(Routes.ONBOARDING) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    )
                }

                composable(Routes.WELCOME) {
                    WelcomeScreen(
                        onLogin = { navController.navigate(Routes.LOGIN) },
                        onRegister = { navController.navigate(Routes.REGISTER) },
                        onExploreNgos = { navController.navigate(Routes.PARTNER_NGOS) }
                    )
                }

                composable(Routes.LOGIN) {
                    LoginScreen(
                        onLoggedIn = { role -> navController.navigateToDashboard(role) },
                        onForgotPassword = {
                            navController.navigate(Routes.FORGOT_PASSWORD)
                        },
                        onRegister = { navController.navigate(Routes.REGISTER) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.FORGOT_PASSWORD) {
                    ForgotPasswordScreen(
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.REGISTER) {
                    RoleSelectionScreen(
                        onContinue = { role ->
                            val route = if (role == UserRole.DONOR) {
                                Routes.REGISTER_DONOR
                            } else {
                                Routes.REGISTER_NGO
                            }
                            navController.navigate(route)
                        },
                        onLogin = { navController.navigateToLoginFromRegistration() },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.REGISTER_DONOR) {
                    DonorRegistrationScreen(
                        onRegistered = {
                            navController.navigateToDashboard(UserRole.DONOR)
                        },
                        onLogin = { navController.navigateToLoginFromRegistration() },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.REGISTER_NGO) {
                    NgoRegistrationScreen(
                        onRegistered = {
                            navController.navigateToDashboard(UserRole.NGO)
                        },
                        onLogin = { navController.navigateToLoginFromRegistration() },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.DONOR_DASHBOARD) {
                    SessionRoute(
                        requiredRole = UserRole.DONOR,
                        navController = navController
                    ) {
                        DonorDashboardScreen(
                            onAddDonation = { navController.navigate(Routes.DONOR_ADD_DONATION) },
                            onMyDonations = { navController.navigate(Routes.DONOR_DONATIONS) },
                            onRequests = { navController.navigate(Routes.DONOR_REQUESTS) },
                            onPickups = { navController.navigate(Routes.DONOR_PICKUPS) },
                            onCompleted = { navController.navigate(Routes.DONOR_COMPLETED) },
                            onHistory = { navController.navigate(Routes.DONOR_HISTORY) },
                            onNotifications = { navController.navigate(Routes.NOTIFICATIONS) },
                            onProfile = { navController.navigate(Routes.PROFILE) },
                            onSettings = { navController.navigate(Routes.SETTINGS) },
                            onExploreNgos = { navController.navigate(Routes.PARTNER_NGOS) }
                        )
                    }
                }

                composable(Routes.NGO_DASHBOARD) {
                    SessionRoute(
                        requiredRole = UserRole.NGO,
                        navController = navController
                    ) {
                        NgoDashboardScreen(
                            onDiscovery = { navController.navigate(Routes.NGO_DISCOVERY) },
                            onRequests = { navController.navigate(Routes.NGO_REQUESTS) },
                            onPickups = { navController.navigate(Routes.NGO_PICKUPS) },
                            onCompleted = { navController.navigate(Routes.NGO_COMPLETED) },
                            onHistory = { navController.navigate(Routes.NGO_HISTORY) },
                            onNotifications = { navController.navigate(Routes.NOTIFICATIONS) },
                            onProfile = { navController.navigate(Routes.PROFILE) },
                            onSettings = { navController.navigate(Routes.SETTINGS) },
                            onExploreNgos = { navController.navigate(Routes.PARTNER_NGOS) }
                        )
                    }
                }

                composable(Routes.DONOR_ADD_DONATION) {
                    SessionRoute(
                        requiredRole = UserRole.DONOR,
                        navController = navController
                    ) {
                        FoodDonationScreen(
                            onBack = { navController.popBackStack() },
                            onPublished = {
                                navController.popBackStack()
                                navController.navigate(Routes.DONOR_DONATIONS)
                            }
                        )
                    }
                }

                composable(Routes.DONOR_DONATIONS) {
                    SessionRoute(
                        requiredRole = UserRole.DONOR,
                        navController = navController
                    ) {
                        DonorDonationsScreen(
                            onBack = { navController.popBackStack() },
                            onAddDonation = { navController.navigate(Routes.DONOR_ADD_DONATION) },
                            onDonationSelected = { donationId ->
                                navController.navigate(Routes.donationDetailRoute(donationId))
                            }
                        )
                    }
                }

                composable(Routes.DONOR_REQUESTS) {
                    SessionRoute(
                        requiredRole = UserRole.DONOR,
                        navController = navController
                    ) {
                        DonorRequestsScreen(
                            onBack = { navController.popBackStack() },
                            onRequestSelected = {
                                navController.navigate(Routes.requestDetailRoute(it))
                            },
                            onHistory = { navController.navigate(Routes.REQUEST_HISTORY) }
                        )
                    }
                }

                composable(Routes.NGO_DISCOVERY) {
                    SessionRoute(
                        requiredRole = UserRole.NGO,
                        navController = navController
                    ) {
                        FoodDiscoveryScreen(
                            onBack = { navController.popBackStack() },
                            onDonationSelected = {
                                navController.navigate(Routes.donationDetailRoute(it))
                            },
                            onChangeLocation = { navController.navigate(Routes.LOCATION_PICKER) },
                            onOpenMap = { navController.navigate(Routes.DONATION_MAP) }
                        )
                    }
                }

                composable(Routes.DONATION_MAP) {
                    SessionRoute(
                        requiredRole = UserRole.NGO,
                        navController = navController
                    ) {
                        DonationMapScreen(
                            onBack = { navController.popBackStack() },
                            onDonationSelected = {
                                navController.navigate(Routes.donationDetailRoute(it))
                            },
                            onChangeLocation = { navController.navigate(Routes.LOCATION_PICKER) }
                        )
                    }
                }

                composable(Routes.DONATION_DETAIL) {
                    SessionRoute(
                        requiredRole = UserRole.NGO,
                        navController = navController
                    ) {
                        DonationDetailScreen(
                            onBack = { navController.popBackStack() },
                            onViewRequests = { navController.navigate(Routes.NGO_REQUESTS) },
                            onReportSafety = {
                                navController.navigate(Routes.safetyReportAddRoute(it))
                            }
                        )
                    }
                }

                composable(Routes.NGO_REQUESTS) {
                    SessionRoute(
                        requiredRole = UserRole.NGO,
                        navController = navController
                    ) {
                        NgoRequestsScreen(
                            onBack = { navController.popBackStack() },
                            onDiscovery = { navController.navigate(Routes.NGO_DISCOVERY) },
                            onRequestSelected = {
                                navController.navigate(Routes.requestDetailRoute(it))
                            }
                        )
                    }
                }

                composable(Routes.NGO_PICKUPS) {
                    SessionRoute(
                        requiredRole = UserRole.NGO,
                        navController = navController
                    ) {
                        PickupListScreen(
                            mode = PickupListMode.UPCOMING,
                            onBack = { navController.popBackStack() },
                            onPickupSelected = {
                                navController.navigate(Routes.pickupDetailRoute(it))
                            }
                        )
                    }
                }

                composable(Routes.DONOR_PICKUPS) {
                    SessionRoute(
                        requiredRole = UserRole.DONOR,
                        navController = navController
                    ) {
                        PickupListScreen(
                            mode = PickupListMode.UPCOMING,
                            onBack = { navController.popBackStack() },
                            onPickupSelected = {
                                navController.navigate(Routes.pickupDetailRoute(it))
                            }
                        )
                    }
                }

                composable(Routes.DONOR_COMPLETED) {
                    SessionRoute(
                        requiredRole = UserRole.DONOR,
                        navController = navController
                    ) {
                        PickupListScreen(
                            mode = PickupListMode.COMPLETED,
                            onBack = { navController.popBackStack() },
                            onPickupSelected = {
                                navController.navigate(Routes.pickupDetailRoute(it))
                            }
                        )
                    }
                }

                composable(Routes.NGO_COMPLETED) {
                    SessionRoute(
                        requiredRole = UserRole.NGO,
                        navController = navController
                    ) {
                        PickupListScreen(
                            mode = PickupListMode.COMPLETED,
                            onBack = { navController.popBackStack() },
                            onPickupSelected = {
                                navController.navigate(Routes.pickupDetailRoute(it))
                            }
                        )
                    }
                }

                composable(Routes.DONOR_HISTORY) {
                    SessionRoute(
                        requiredRole = UserRole.DONOR,
                        navController = navController
                    ) {
                        RequestHistoryScreen(
                            onBack = { navController.popBackStack() },
                            onRequestSelected = {
                                navController.navigate(Routes.requestDetailRoute(it))
                            }
                        )
                    }
                }

                composable(Routes.NGO_HISTORY) {
                    SessionRoute(
                        requiredRole = UserRole.NGO,
                        navController = navController
                    ) {
                        RequestHistoryScreen(
                            onBack = { navController.popBackStack() },
                            onRequestSelected = {
                                navController.navigate(Routes.requestDetailRoute(it))
                            }
                        )
                    }
                }

                composable(Routes.REQUEST_HISTORY) {
                    SessionRoute(
                        requiredRole = null,
                        navController = navController
                    ) {
                        RequestHistoryScreen(
                            onBack = { navController.popBackStack() },
                            onRequestSelected = {
                                navController.navigate(Routes.requestDetailRoute(it))
                            }
                        )
                    }
                }

                composable(Routes.REQUEST_DETAIL) { backStackEntry ->
                    val requestId = backStackEntry.arguments?.getString(Routes.ARG_REQUEST_ID).orEmpty()
                    SessionRoute(
                        requiredRole = null,
                        navController = navController
                    ) {
                        RequestDetailScreen(
                            onBack = { navController.popBackStack() },
                            onOpenPickup = {
                                navController.navigate(Routes.pickupDetailRoute(requestId))
                            }
                        )
                    }
                }

                composable(Routes.PICKUP_HISTORY) {
                    SessionRoute(
                        requiredRole = null,
                        navController = navController
                    ) {
                        PickupListScreen(
                            mode = PickupListMode.HISTORY,
                            onBack = { navController.popBackStack() },
                            onPickupSelected = {
                                navController.navigate(Routes.pickupDetailRoute(it))
                            }
                        )
                    }
                }

                composable(Routes.PICKUP_DETAIL) { backStackEntry ->
                    val requestId = backStackEntry.arguments?.getString(Routes.ARG_REQUEST_ID).orEmpty()
                    SessionRoute(
                        requiredRole = null,
                        navController = navController
                    ) {
                        PickupDetailScreen(
                            onBack = { navController.popBackStack() },
                            onAction = { action ->
                                navController.navigate(Routes.pickupActionRoute(action.name, requestId))
                            }
                        )
                    }
                }

                composable(Routes.PICKUP_ACTION) { backStackEntry ->
                    val action = PickupActionType.from(
                        backStackEntry.arguments?.getString(Routes.ARG_PICKUP_ACTION)
                    )
                    SessionRoute(
                        requiredRole = null,
                        navController = navController
                    ) {
                        if (action != null) {
                            PickupActionScreen(
                                action = action,
                                onBack = { navController.popBackStack() },
                                onDone = { navController.popBackStack() }
                            )
                        }
                    }
                }

                composable(Routes.NOTIFICATIONS) {
                    SessionRoute(
                        requiredRole = null,
                        navController = navController
                    ) {
                        NotificationsScreen(
                            onBack = { navController.popBackStack() },
                            onNotificationSelected = {
                                navController.navigate(Routes.requestDetailRoute(it))
                            },
                            onOpenPreferences = {
                                navController.navigate(Routes.NOTIFICATION_PREFERENCES)
                            }
                        )
                    }
                }

                composable(Routes.NOTIFICATION_PREFERENCES) {
                    SessionRoute(
                        requiredRole = null,
                        navController = navController
                    ) {
                        NotificationPreferencesScreen(
                            onBack = { navController.popBackStack() }
                        )
                    }
                }

                composable(Routes.PROFILE) {
                    SessionRoute(
                        requiredRole = null,
                        navController = navController
                    ) {
                        ProfileScreen(
                            onBack = { navController.popBackStack() },
                            onLoggedOut = {
                                navController.navigateToLoginAndClear()
                            },
                            onOpenVerification = {
                                navController.navigate(Routes.NGO_VERIFICATION)
                            },
                            onOpenSafetyReports = {
                                navController.navigate(Routes.SAFETY_REPORTS)
                            }
                        )
                    }
                }

                composable(Routes.NGO_VERIFICATION) {
                    SessionRoute(
                        requiredRole = UserRole.NGO,
                        navController = navController
                    ) {
                        NgoVerificationScreen(onBack = { navController.popBackStack() })
                    }
                }

                composable(Routes.PARTNER_NGOS) {
                    PartnerNgosScreen(onBack = { navController.popBackStack() })
                }

                composable(Routes.SAFETY_REPORTS) {
                    SessionRoute(
                        requiredRole = null,
                        navController = navController
                    ) {
                        SafetyReportsScreen(
                            onBack = { navController.popBackStack() },
                            onAddReport = {
                                navController.navigate(Routes.safetyReportAddRoute())
                            }
                        )
                    }
                }

                composable(Routes.SAFETY_REPORT_ADD) { backStackEntry ->
                    SessionRoute(
                        requiredRole = null,
                        navController = navController
                    ) {
                        ReportSafetyScreen(
                            onBack = { navController.popBackStack() },
                            donationId = backStackEntry.arguments
                                ?.getString(Routes.ARG_REPORT_DONATION_ID)
                                ?.takeIf { it.isNotBlank() }
                        )
                    }
                }

                composable(Routes.SETTINGS) {
                    SessionRoute(
                        requiredRole = null,
                        navController = navController
                    ) {
                        OfflineSettingsScreen(
                            onBack = { navController.popBackStack() }
                        )
                    }
                }

                composable(Routes.LOCATION_PICKER) { backStackEntry ->
                    SessionRoute(
                        requiredRole = null,
                        navController = navController
                    ) {
                        val latitude by backStackEntry.savedStateHandle
                            .getStateFlow<Double?>(Routes.ARG_MAP_POINT_LAT, null)
                            .collectAsStateWithLifecycle()
                        val longitude by backStackEntry.savedStateHandle
                            .getStateFlow<Double?>(Routes.ARG_MAP_POINT_LNG, null)
                            .collectAsStateWithLifecycle()
                        val mapPoint = if (latitude != null && longitude != null) {
                            GeoPoint(latitude!!, longitude!!)
                        } else {
                            null
                        }
                        LocationPickerScreen(
                            onBack = { navController.popBackStack() },
                            onOpenMap = { navController.navigate(Routes.LOCATION_MAP) },
                            mapPoint = mapPoint,
                            onMapPointConsumed = {
                                backStackEntry.savedStateHandle.remove<Double>(Routes.ARG_MAP_POINT_LAT)
                                backStackEntry.savedStateHandle.remove<Double>(Routes.ARG_MAP_POINT_LNG)
                            }
                        )
                    }
                }

                composable(Routes.LOCATION_MAP) {
                    SessionRoute(
                        requiredRole = null,
                        navController = navController
                    ) {
                        LocationMapScreen(
                            onBack = { navController.popBackStack() },
                            onConfirm = { point ->
                                navController.previousBackStackEntry
                                    ?.savedStateHandle
                                    ?.set(Routes.ARG_MAP_POINT_LAT, point.latitude)
                                navController.previousBackStackEntry
                                    ?.savedStateHandle
                                    ?.set(Routes.ARG_MAP_POINT_LNG, point.longitude)
                                navController.popBackStack()
                            }
                        )
                    }
                }
            }

            if (currentSession != null) {
                SyncStatusBanner(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = Spacing.sm)
                )
            }

            if (isMockMode) {
                MockModeBanner(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = Spacing.lg)
                )
            }
        }
    }
}

@Composable
private fun SessionRoute(
    requiredRole: UserRole?,
    navController: NavHostController,
    sessionViewModel: SessionViewModel = hiltViewModel(),
    content: @Composable () -> Unit
) {
    val session by sessionViewModel.session.collectAsStateWithLifecycle()
    val isRestored by sessionViewModel.isSessionRestored.collectAsStateWithLifecycle()
    val currentSession = session
    val isAuthorized = isRestored &&
        currentSession != null &&
        (requiredRole == null || currentSession.role == requiredRole)

    LaunchedEffect(isRestored, currentSession, requiredRole) {
        if (!isRestored) return@LaunchedEffect
        when {
            currentSession == null -> navController.navigateToLoginAndClear()
            requiredRole != null && currentSession.role != requiredRole -> {
                navController.navigateToDashboard(currentSession.role)
            }
        }
    }

    if (isAuthorized) {
        content()
    }
}

private fun dashboardRoute(role: UserRole): String = when (role) {
    UserRole.DONOR -> Routes.DONOR_DASHBOARD
    UserRole.NGO -> Routes.NGO_DASHBOARD
}

private fun NavHostController.navigateToDashboard(role: UserRole) {
    navigate(dashboardRoute(role)) {
        popUpTo(Routes.WELCOME) { inclusive = true }
        launchSingleTop = true
    }
}

private fun NavHostController.navigateToLoginFromRegistration() {
    navigate(Routes.LOGIN) {
        popUpTo(Routes.WELCOME) { inclusive = false }
        launchSingleTop = true
    }
}

private fun NavHostController.navigateToLoginAndClear() {
    navigate(Routes.LOGIN) {
        popUpTo(0) { inclusive = true }
        launchSingleTop = true
    }
}

private fun NavHostController.navigateToWelcomeAndClear() {
    navigate(Routes.WELCOME) {
        popUpTo(0) { inclusive = true }
        launchSingleTop = true
    }
}
