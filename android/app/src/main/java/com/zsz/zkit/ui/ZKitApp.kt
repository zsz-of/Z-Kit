package com.zsz.zkit.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.zsz.zkit.core.ZKitRepository

/**
 * Z-Kit MD3 应用外壳：Scaffold + 底部导航（备份 / 设置）。
 * 六个界面：备份、设置、设备码登录、关于、赞助、检查更新。
 * 全部业务仍走 ZKitRepository（Rust core via JNI）。
 */
@Composable
fun ZKitApp(repository: ZKitRepository) {
    ZKitTheme {
        var tab by remember { mutableIntStateOf(0) }
        var screen by remember { mutableStateOf("backup") }

        when (screen) {
            "login" -> LoginScreen(repository, onBack = { screen = "settings" })
            "about" -> AboutScreen(repository, onBack = { screen = "settings" }, onUpdate = { screen = "update" })
            "sponsor" -> SponsorScreen(repository, onBack = { screen = "settings" })
            "update" -> UpdateScreen(repository, onBack = { screen = "settings" })
            else -> Scaffold(
                containerColor = MaterialTheme.colorScheme.surface,
                bottomBar = {
                    NavigationBar {
                        NavigationBarItem(
                            selected = tab == 0,
                            onClick = { tab = 0; screen = "backup" },
                            icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                            label = { Text("备份") },
                        )
                        NavigationBarItem(
                            selected = tab == 1,
                            onClick = { tab = 1; screen = "settings" },
                            icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                            label = { Text("设置") },
                        )
                    }
                },
            ) { innerPadding ->
                if (tab == 0) {
                    BackupScreen(repository,
                        onLogin = { screen = "login" },
                        modifier = Modifier.padding(innerPadding))
                } else {
                    SettingsScreen(repository,
                        onLogin = { screen = "login" },
                        onAbout = { screen = "about" },
                        onSponsor = { screen = "sponsor" },
                        onUpdate = { screen = "update" },
                        modifier = Modifier.padding(innerPadding))
                }
            }
        }
    }
}

