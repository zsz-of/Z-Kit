package com.zsz.zkit.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.zsz.zkit.core.ZKitRepository

private data class Destination(val route: String, val label: String, val icon: ImageVector)

private val destinations = listOf(
    Destination("account", "账户", Icons.Filled.AccountCircle),
    Destination("backup", "备份", Icons.Filled.Settings),
    Destination("about", "关于", Icons.Filled.Info),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZKitApp() {
    ZKitTheme {
        val context = LocalContext.current
        val repository = remember { ZKitRepository(context) }
        val navController = rememberNavController()

        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("ZKit", style = MaterialTheme.typography.titleLarge) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                )
            },
            bottomBar = { ZKitBottomBar(navController) },
            containerColor = MaterialTheme.colorScheme.surface,
        ) { padding ->
            ZKitNavHost(navController, repository, padding)
        }
    }
}

@Composable
private fun ZKitBottomBar(navController: NavHostController) {
    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route
    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        destinations.forEach { dest ->
            NavigationBarItem(
                selected = currentRoute == dest.route,
                onClick = {
                    if (currentRoute != dest.route) {
                        navController.navigate(dest.route) {
                            popUpTo(navController.graph.startDestinationId) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                },
                icon = { Icon(dest.icon, contentDescription = null) },
                label = { Text(dest.label) },
                alwaysShowLabel = true,
            )
        }
    }
}

@Composable
private fun ZKitNavHost(
    navController: NavHostController,
    repository: ZKitRepository,
    padding: PaddingValues,
) {
    // MD3 转场：进入 400ms、退出 200ms，水平滑动 + 淡入淡出。
    NavHost(navController = navController, startDestination = "account",
        enterTransition = {
            slideInHorizontally(initialOffsetX = { it / 4 }, animationSpec = tween(400)) + fadeIn(tween(400))
        },
        exitTransition = {
            slideOutHorizontally(targetOffsetX = { -it / 4 }, animationSpec = tween(200)) + fadeOut(tween(200))
        },
        popEnterTransition = {
            slideInHorizontally(initialOffsetX = { -it / 4 }, animationSpec = tween(400)) + fadeIn(tween(400))
        },
        popExitTransition = {
            slideOutHorizontally(targetOffsetX = { it / 4 }, animationSpec = tween(200)) + fadeOut(tween(200))
        },
    ) {
        composable("account") { LoginScreen(repository, Modifier.padding(padding)) }
        composable("backup") { BackupScreen(repository, Modifier.padding(padding)) }
        composable("about") {
            AboutScreen(
                config = DemoHostConfig.aboutConfig(),
                updateSource = DemoHostConfig.updateSource,
                repository = repository,
                modifier = Modifier.padding(padding),
            )
        }
    }
}
