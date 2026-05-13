package com.douyin.extractor.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.douyin.extractor.ui.NavigationCoordinator
import com.douyin.extractor.data.local.PreferencesDataStore
import com.douyin.extractor.ui.screen.AudioExtractionScreen
import com.douyin.extractor.ui.screen.DownloadManagerScreen
import com.douyin.extractor.ui.screen.HistoryScreen
import com.douyin.extractor.ui.screen.HomeScreen
import com.douyin.extractor.ui.screen.ManualScreen
import com.douyin.extractor.ui.screen.LoginHubScreen
import com.douyin.extractor.ui.screen.SettingsScreen

@Composable
fun NavGraph(
    navController: NavHostController,
    prefs: PreferencesDataStore,
    coordinator: NavigationCoordinator,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = BottomNavItem.Home.route,
        modifier = modifier,
    ) {
        composable(BottomNavItem.Home.route) {
            HomeScreen(coordinator = coordinator)
        }
        composable(BottomNavItem.Downloads.route) {
            DownloadManagerScreen(
                onNavigateToHistory = { navController.navigate("history") },
            )
        }
        composable(BottomNavItem.Audio.route) {
            AudioExtractionScreen()
        }
        composable("history") {
            HistoryScreen(
                coordinator = coordinator,
                onNavigateHome = {
                    navController.navigate(BottomNavItem.Home.route) {
                        popUpTo(BottomNavItem.Home.route) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(BottomNavItem.Settings.route) {
            SettingsScreen(
                prefs = prefs,
                onOpenManual = { navController.navigate("manual") },
                onOpenLoginHub = { navController.navigate("loginHub") },
            )
        }
        composable("manual") {
            ManualScreen(onBack = { navController.popBackStack() })
        }
        composable("loginHub") {
            LoginHubScreen(onBack = { navController.popBackStack() })
        }
    }
}
