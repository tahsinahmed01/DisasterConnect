package com.disasterconnect.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.disasterconnect.core.notifications.NotificationDeepLink
import com.disasterconnect.ui.admin.AdminReportsScreen
import com.disasterconnect.ui.admin.AdminStatsScreen
import com.disasterconnect.ui.announcements.AnnouncementsScreen
import com.disasterconnect.ui.auth.LoginScreen
import com.disasterconnect.ui.auth.RegisterScreen
import com.disasterconnect.ui.components.OfflineBanner
import com.disasterconnect.ui.facilities.NearbyFacilitiesScreen
import com.disasterconnect.ui.about.AboutScreen
import com.disasterconnect.ui.home.HomeScreen
import com.disasterconnect.ui.profile.ProfileScreen
import com.disasterconnect.ui.reports.CreateReportScreen
import com.disasterconnect.ui.reports.MyReportsScreen
import com.disasterconnect.ui.reports.ReportDetailScreen
import com.disasterconnect.ui.responder.PendingApprovalScreen
import com.disasterconnect.ui.responder.ResponderHomeScreen
import com.disasterconnect.ui.responder.ResponderMapScreen
import kotlinx.coroutines.launch

private object Routes {
    const val SPLASH = "splash"
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val HOME = "home"
    const val RESPONDER_HOME = "responder_home"
    const val RESPONDER_MAP = "responder_map"
    const val VOLUNTEER_PENDING = "volunteer_pending"
    const val ADMIN_REPORTS = "admin_reports"
    const val ADMIN_STATS = "admin_stats"
    const val PROFILE = "profile"
    const val ABOUT = "about"
    const val CREATE_REPORT = "create_report"
    const val MY_REPORTS = "my_reports"
    const val FACILITIES = "facilities"
    const val ANNOUNCEMENTS = "announcements"
    const val REPORT_DETAIL = "report_detail/{localId}"

    fun reportDetail(localId: Long): String = "report_detail/$localId"

    fun routeForDestination(destination: StartupDestination): String = when (destination) {
        StartupDestination.CitizenHome -> HOME
        StartupDestination.ResponderHome -> RESPONDER_HOME
        StartupDestination.VolunteerPending -> VOLUNTEER_PENDING
        StartupDestination.AdminHome -> ADMIN_REPORTS
        StartupDestination.Login, StartupDestination.Loading -> LOGIN
    }
}

@Composable
fun DisasterConnectNavHost(
    pendingDeepLink: NotificationDeepLink? = null,
    onDeepLinkConsumed: () -> Unit = {},
    startupViewModel: StartupViewModel = hiltViewModel()
) {
    val navController = rememberNavController()
    val startupDestination by startupViewModel.startupDestination.collectAsStateWithLifecycle()
    val isOnline by startupViewModel.isOnline.collectAsStateWithLifecycle()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    LaunchedEffect(Unit) {
        startupViewModel.sessionExpiredEvents.collect {
            navController.navigate(Routes.LOGIN) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    LaunchedEffect(currentRoute, pendingDeepLink) {
        val link = pendingDeepLink ?: return@LaunchedEffect
        val isAuthenticatedRoute = currentRoute != null &&
            currentRoute != Routes.SPLASH &&
            currentRoute != Routes.LOGIN &&
            currentRoute != Routes.REGISTER
        if (!isAuthenticatedRoute) return@LaunchedEffect

        when (link) {
            is NotificationDeepLink.Announcements -> {
                navController.navigate(Routes.ANNOUNCEMENTS) {
                    launchSingleTop = true
                }
            }

            is NotificationDeepLink.ReportDetail -> {
                val localId = startupViewModel.resolveLocalReportId(link.serverId)
                if (localId != null) {
                    navController.navigate(Routes.reportDetail(localId)) {
                        launchSingleTop = true
                    }
                } else {
                    navController.navigate(Routes.MY_REPORTS) {
                        launchSingleTop = true
                    }
                }
            }
        }
        onDeepLinkConsumed()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = !isOnline) {
            OfflineBanner()
        }

        NavHost(
            navController = navController,
            startDestination = Routes.SPLASH,
            modifier = Modifier.weight(1f)
        ) {
        composable(Routes.SPLASH) {
            LaunchedEffect(startupDestination) {
                if (startupDestination != StartupDestination.Loading) {
                    val target = Routes.routeForDestination(startupDestination)
                    navController.navigate(target) {
                        popUpTo(Routes.SPLASH) { inclusive = true }
                    }
                }
            }
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Checking session...",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        composable(Routes.LOGIN) {
            val scope = rememberCoroutineScope()
            LoginScreen(
                onLoginSuccess = {
                    scope.launch {
                        val target = Routes.routeForDestination(startupViewModel.resolveHomeDestination())
                        navController.navigate(target) {
                            popUpTo(Routes.LOGIN) { inclusive = true }
                        }
                    }
                },
                onNavigateToRegister = {
                    navController.navigate(Routes.REGISTER)
                }
            )
        }

        composable(Routes.REGISTER) {
            val scope = rememberCoroutineScope()
            RegisterScreen(
                onRegisterSuccess = {
                    scope.launch {
                        val target = Routes.routeForDestination(startupViewModel.resolveHomeDestination())
                        navController.navigate(target) {
                            popUpTo(Routes.LOGIN) { inclusive = true }
                        }
                    }
                },
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Routes.VOLUNTEER_PENDING) {
            PendingApprovalScreen(
                onOpenFacilities = { navController.navigate(Routes.FACILITIES) },
                onOpenAnnouncements = { navController.navigate(Routes.ANNOUNCEMENTS) },
                onOpenProfile = { navController.navigate(Routes.PROFILE) },
                onApproved = {
                    navController.navigate(Routes.RESPONDER_HOME) {
                        popUpTo(Routes.VOLUNTEER_PENDING) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.RESPONDER_HOME) {
            ResponderHomeScreen(
                onOpenMap = { navController.navigate(Routes.RESPONDER_MAP) },
                onReportClick = { localId ->
                    navController.navigate(Routes.reportDetail(localId))
                },
                onOpenFacilities = { navController.navigate(Routes.FACILITIES) },
                onOpenAnnouncements = { navController.navigate(Routes.ANNOUNCEMENTS) },
                onOpenProfile = { navController.navigate(Routes.PROFILE) }
            )
        }

        composable(Routes.RESPONDER_MAP) {
            ResponderMapScreen(
                onNavigateBack = { navController.popBackStack() },
                onOpenReportDetail = { localId ->
                    navController.navigate(Routes.reportDetail(localId))
                }
            )
        }

        composable(Routes.ADMIN_REPORTS) {
            AdminReportsScreen(
                onOpenStats = { navController.navigate(Routes.ADMIN_STATS) },
                onOpenMap = { navController.navigate(Routes.RESPONDER_MAP) },
                onOpenReportDetail = { localId ->
                    navController.navigate(Routes.reportDetail(localId))
                },
                onOpenProfile = { navController.navigate(Routes.PROFILE) }
            )
        }

        composable(Routes.ADMIN_STATS) {
            AdminStatsScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Routes.HOME) {
            HomeScreen(
                onReportEmergency = { navController.navigate(Routes.CREATE_REPORT) },
                onOpenMyReports = { navController.navigate(Routes.MY_REPORTS) },
                onOpenFacilities = { navController.navigate(Routes.FACILITIES) },
                onOpenAnnouncements = { navController.navigate(Routes.ANNOUNCEMENTS) },
                onOpenProfile = { navController.navigate(Routes.PROFILE) }
            )
        }

        composable(Routes.FACILITIES) {
            NearbyFacilitiesScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Routes.ANNOUNCEMENTS) {
            AnnouncementsScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Routes.PROFILE) {
            ProfileScreen(
                onNavigateBack = { navController.popBackStack() },
                onOpenAbout = { navController.navigate(Routes.ABOUT) },
                onLoggedOut = {
                    navController.navigate(Routes.LOGIN) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.ABOUT) {
            AboutScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Routes.CREATE_REPORT) {
            CreateReportScreen(
                onNavigateBack = { navController.popBackStack() },
                onReportSubmitted = { localId ->
                    navController.navigate(Routes.reportDetail(localId)) {
                        popUpTo(Routes.CREATE_REPORT) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.MY_REPORTS) {
            MyReportsScreen(
                onNavigateBack = { navController.popBackStack() },
                onCreateReport = { navController.navigate(Routes.CREATE_REPORT) },
                onReportClick = { localId ->
                    navController.navigate(Routes.reportDetail(localId))
                }
            )
        }

        composable(
            route = Routes.REPORT_DETAIL,
            arguments = listOf(navArgument("localId") { type = NavType.LongType })
        ) {
            ReportDetailScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
        }
    }
}
