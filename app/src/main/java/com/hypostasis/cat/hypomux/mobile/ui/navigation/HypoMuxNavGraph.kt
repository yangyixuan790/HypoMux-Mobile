package com.hypostasis.cat.hypomux.mobile.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.hypostasis.cat.hypomux.mobile.ui.screens.AboutScreen
import com.hypostasis.cat.hypomux.mobile.ui.screens.AdaptersScreen
import com.hypostasis.cat.hypomux.mobile.ui.screens.ConnectionsScreen
import com.hypostasis.cat.hypomux.mobile.ui.screens.HomeScreen
import com.hypostasis.cat.hypomux.mobile.ui.screens.RoutingScreen
import com.hypostasis.cat.hypomux.mobile.ui.screens.SettingsScreen
import com.hypostasis.cat.hypomux.mobile.ui.state.EngineViewModel

@Composable
fun HypoMuxApp(viewModel: EngineViewModel) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    val showBottomBar = currentRoute in topLevelRoutes

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    TopLevelDestination.entries.forEach { dest ->
                        NavigationBarItem(
                            selected = currentRoute == dest.route,
                            onClick = { navController.navigateTo(dest.route) },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) },
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopLevelDestination.HOME.route,
            modifier = Modifier.fillMaxSize(),
        ) {
            composable(TopLevelDestination.HOME.route) {
                HomeScreen(
                    viewModel = viewModel,
                    onNavigateToAdapters = { navController.navigateTo(TopLevelDestination.ADAPTERS.route) },
                    contentPadding = innerPadding,
                )
            }
            composable(TopLevelDestination.ADAPTERS.route) {
                AdaptersScreen(viewModel = viewModel, contentPadding = innerPadding)
            }
            composable(TopLevelDestination.ROUTING.route) {
                RoutingScreen(viewModel = viewModel, contentPadding = innerPadding)
            }
            composable(TopLevelDestination.CONNECTIONS.route) {
                ConnectionsScreen(viewModel = viewModel, contentPadding = innerPadding)
            }
            composable(TopLevelDestination.SETTINGS.route) {
                SettingsScreen(
                    viewModel = viewModel,
                    contentPadding = innerPadding,
                    onNavigateToAbout = { navController.navigate(ABOUT_ROUTE) },
                )
            }
            composable(ABOUT_ROUTE) {
                AboutScreen(contentPadding = innerPadding)
            }
        }
    }
}

private const val ABOUT_ROUTE = "about"

private fun NavHostController.navigateTo(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
