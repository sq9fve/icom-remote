package com.neccit.ic705remote.navigation

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.neccit.ic705remote.service.RadioService
import com.neccit.ic705remote.ui.screens.ConnectionScreen
import com.neccit.ic705remote.ui.screens.LogScreen
import com.neccit.ic705remote.ui.screens.MainControlScreen
import com.neccit.ic705remote.ui.screens.MemoryScreen
import com.neccit.ic705remote.ui.screens.SettingsScreen
import com.neccit.ic705remote.ui.screens.SpectrumScreen

enum class Screen(val route: String) {
    CONNECTION("connection"),
    MAIN_CONTROL("main_control"),
    SPECTRUM("spectrum"),
    MEMORY("memory"),
    LOG("log"),
    SETTINGS("settings"),
}

@Composable
fun Ic705NavGraph(navController: NavHostController) {
    // singleTop: a double tap must not open the same screen twice
    val open: (Screen) -> Unit = { navController.navigate(it.route) { launchSingleTop = true } }
    // Going back to a named screen, unlike a plain pop, is harmless when tapped twice.
    val backToOpener: () -> Unit = {
        if (!navController.popBackStack(Screen.MAIN_CONTROL.route, false)) {
            navController.popBackStack(Screen.CONNECTION.route, false)
        }
    }

    val activity = LocalContext.current as? Activity
    val exit: () -> Unit = {
        activity?.let {
            RadioService.disconnect(it)
            it.finishAndRemoveTask()
        }
    }

    NavHost(navController = navController, startDestination = Screen.CONNECTION.route) {
        composable(Screen.CONNECTION.route) {
            ConnectionScreen(
                onOpenControls = { open(Screen.MAIN_CONTROL) },
                onOpenLog = { open(Screen.LOG) },
                onOpenSettings = { open(Screen.SETTINGS) },
                onExit = exit,
            )
        }
        composable(Screen.MAIN_CONTROL.route) {
            MainControlScreen(
                onNavigateSpectrum = { open(Screen.SPECTRUM) },
                onNavigateMemory = { open(Screen.MEMORY) },
                onNavigateLog = { open(Screen.LOG) },
                onNavigateSettings = { open(Screen.SETTINGS) },
                onExit = exit,
                onDisconnected = { navController.popBackStack(Screen.CONNECTION.route, false) },
            )
        }
        composable(Screen.SPECTRUM.route) { SpectrumScreen(onBack = backToOpener) }
        composable(Screen.MEMORY.route) { MemoryScreen(onBack = backToOpener) }
        composable(Screen.LOG.route) { LogScreen(onBack = backToOpener) }
        composable(Screen.SETTINGS.route) { SettingsScreen(onBack = backToOpener) }
    }
}
