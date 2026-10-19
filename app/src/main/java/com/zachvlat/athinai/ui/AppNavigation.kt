package com.zachvlat.athinai.ui

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.zachvlat.athinai.R
import com.zachvlat.athinai.ui.favorites.FavoritesScreen
import com.zachvlat.athinai.ui.lines.LineDetailScreen
import com.zachvlat.athinai.ui.lines.LinesScreen
import com.zachvlat.athinai.ui.lines.RouteDetailScreen
import com.zachvlat.athinai.ui.map.MapScreen
import com.zachvlat.athinai.ui.stops.StopDetailScreen
import com.zachvlat.athinai.ui.stops.StopsScreen

private data class TopLevelDestination(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
)

private val topLevelDestinations = listOf(
    TopLevelDestination("map", R.string.nav_map, Icons.Default.Map),
    TopLevelDestination("lines", R.string.nav_lines, Icons.Default.DirectionsBus),
    TopLevelDestination("stops", R.string.nav_stops, Icons.Default.NearMe),
    TopLevelDestination("favorites", R.string.nav_favorites, Icons.Default.Star),
)

@Composable
fun AthinaiAppRoot(
    navController: NavHostController = rememberNavController(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val onTopLevel = currentRoute in topLevelDestinations.map { it.route }

    Scaffold(
        bottomBar = {
            if (onTopLevel) {
                NavigationBar {
                    topLevelDestinations.forEach { destination ->
                        NavigationBarItem(
                            selected = currentRoute == destination.route,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    destination.icon,
                                    contentDescription = stringResource(destination.labelRes),
                                )
                            },
                            label = { Text(stringResource(destination.labelRes)) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "map",
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            composable("map") {
                MapScreen(
                    onOpenStop = { stopCode -> navController.navigate("stop/$stopCode") },
                    onOpenLine = { lineCode -> navController.navigate("line/$lineCode") },
                )
            }
            composable("lines") {
                LinesScreen(
                    onLineClick = { lineCode -> navController.navigate("line/$lineCode") },
                )
            }
            composable("stops") {
                StopsScreen(
                    onStopClick = { stopCode -> navController.navigate("stop/$stopCode") },
                )
            }
            composable("favorites") {
                FavoritesScreen(
                    onLineClick = { lineCode -> navController.navigate("line/$lineCode") },
                    onStopClick = { stopCode -> navController.navigate("stop/$stopCode") },
                )
            }
            composable("line/{lineCode}") { entry ->
                val lineCode = entry.arguments?.getString("lineCode").orEmpty()
                LineDetailScreen(
                    lineCode = lineCode,
                    onBack = { navController.popBackStack() },
                    onRouteClick = { routeCode ->
                        navController.navigate("route/$lineCode/$routeCode")
                    },
                    onTrackOnMap = {
                        navController.navigate("map") {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable("route/{lineCode}/{routeCode}") { entry ->
                RouteDetailScreen(
                    lineCode = entry.arguments?.getString("lineCode").orEmpty(),
                    routeCode = entry.arguments?.getString("routeCode").orEmpty(),
                    onBack = { navController.popBackStack() },
                    onStopClick = { stopCode -> navController.navigate("stop/$stopCode") },
                )
            }
            composable("stop/{stopCode}") { entry ->
                StopDetailScreen(
                    stopCode = entry.arguments?.getString("stopCode").orEmpty(),
                    onBack = { navController.popBackStack() },
                    onRouteClick = { lineCode, routeCode ->
                        navController.navigate("route/$lineCode/$routeCode")
                    },
                )
            }
        }
    }
}
