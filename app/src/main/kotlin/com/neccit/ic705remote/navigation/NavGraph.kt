package com.neccit.ic705remote.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.neccit.ic705remote.ui.screens.ConnectionScreen
import com.neccit.ic705remote.ui.screens.LogScreen
import com.neccit.ic705remote.ui.screens.MainControlScreen
import com.neccit.ic705remote.ui.screens.MemoryScreen
import com.neccit.ic705remote.ui.screens.SettingsScreen
import com.neccit.ic705remote.ui.screens.SpectrumScreen

sealed class Screen(val route: String) {
    data object Connection : Screen("connection")
    data object MainControl : Screen("main_control")
    data object Spectrum : Screen("spectrum")
    data object Memory : Screen("memory")
    data object Log : Screen("log")
    data object Settings : Screen("settings")
}

@Composable
fun Ic705NavGraph(navController: NavHostController) {
    NavHost(navController = navController, startDestination = Screen.Connection.route) {
        composable(Screen.Connection.route) {
            ConnectionScreen(
                onConnected = { navController.navigate(Screen.MainControl.route) { launchSingleTop = true } }
            )
        }
        composable(Screen.MainControl.route) {
            MainControlScreen(
                onNavigateSpectrum = { navController.navigate(Screen.Spectrum.route) },
                onNavigateMemory = { navController.navigate(Screen.Memory.route) },
                onNavigateLog = { navController.navigate(Screen.Log.route) },
                onNavigateSettings = { navController.navigate(Screen.Settings.route) },
                onDisconnected = { navController.popBackStack(Screen.Connection.route, false) },
            )
        }
        composable(Screen.Spectrum.route) {
            SpectrumScreen(onBack = { navController.popBackStack() })
        }
        composable(Screen.Memory.route) {
            MemoryScreen(onBack = { navController.popBackStack() })
        }
        composable(Screen.Log.route) {
            LogScreen(onBack = { navController.popBackStack() })
        }
        composable(Screen.Settings.route) {
            SettingsScreen(onBack = { navController.popBackStack() })
        }
    }
}
