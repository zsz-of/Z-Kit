package com.zsz.zkit.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.zsz.zkit.core.ZKitRepository

private data class Destination(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZKitApp() {
    ZKitTheme {
        val context = LocalContext.current
        val repository = remember { ZKitRepository(context) }
        var selected by remember { mutableIntStateOf(0) }

        val destinations = listOf(
            Destination("账户", Icons.Filled.AccountCircle),
            Destination("备份", Icons.Filled.Settings),
            Destination("更新", Icons.Filled.Refresh),
        )

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            "ZKit",
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                )
            },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    destinations.forEachIndexed { index, dest ->
                        NavigationBarItem(
                            selected = selected == index,
                            onClick = { selected = index },
                            icon = { Icon(dest.icon, contentDescription = null) },
                            label = { Text(dest.label) },
                            alwaysShowLabel = true,
                        )
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.surface,
        ) { padding ->
            when (selected) {
                0 -> LoginScreen(repository, Modifier.padding(padding))
                1 -> BackupScreen(repository, Modifier.padding(padding))
                2 -> UpdateScreen(repository, Modifier.padding(padding))
            }
        }
    }
}
