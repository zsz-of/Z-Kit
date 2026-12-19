package com.zsz.zkit.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.zsz.zkit.core.ZKitRepository

/**
 * Z-Kit MD3 应用外壳：Scaffold + 底部导航（备份 / 设置）。
 * 六个界面：备份、设置、设备码登录、关于、赞助、检查更新。
 * 全部业务仍走 ZKitRepository（Rust core via JNI）。
 *
 * 修复：
 * - 真返回栈（back stack），返回到来源页而非硬编码设置页；系统返回键由 BackHandler 处理。
 * - Crossfade + 弹簧转场，消除硬切。
 * - 导航/返回/关键操作加 MD3 haptic 反馈（LongPress / TextHandleMove）。
 */
@Composable
fun ZKitApp(repository: ZKitRepository) {
    ZKitTheme {
        val haptic = LocalHapticFeedback.current
        var tab by remember { mutableIntStateOf(0) }
        // 返回栈：栈底是主外壳 "shell"，详情页 push/pop。
        val stack = remember { mutableStateListOf("shell") }

        fun navigate(key: String) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            stack.add(key)
            if (key == "backup" || key == "settings") tab = if (key == "backup") 0 else 1
        }

        fun goBack() {
            if (stack.size > 1) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                stack.removeAt(stack.lastIndex)
                val top = stack.last()
                if (top == "backup" || top == "settings") tab = if (top == "backup") 0 else 1
            }
        }

        fun switchTab(index: Int) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            tab = index
            // 主外壳切页：清掉详情栈，保留 shell。
            while (stack.size > 1) stack.removeAt(stack.lastIndex)
        }

        androidx.activity.compose.BackHandler(enabled = stack.size > 1) { goBack() }

        Crossfade(
            targetState = stack.last(),
            animationSpec = spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMedium),
            label = "screen-transition",
        ) { screen ->
            when (screen) {
                "login" -> LoginScreen(repository, onBack = { goBack() })
                "about" -> AboutScreen(repository, onBack = { goBack() }, onUpdate = { navigate("update") })
                "sponsor" -> SponsorScreen(repository, onBack = { goBack() })
                "update" -> UpdateScreen(repository, onBack = { goBack() })
                else -> Scaffold(
                    containerColor = MaterialTheme.colorScheme.surface,
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = tab == 0,
                                onClick = { switchTab(0) },
                                icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                                label = { Text("备份") },
                            )
                            NavigationBarItem(
                                selected = tab == 1,
                                onClick = { switchTab(1) },
                                icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                                label = { Text("设置") },
                            )
                        }
                    },
                ) { innerPadding ->
                    if (tab == 0) {
                        BackupScreen(repository,
                            onLogin = { navigate("login") },
                            modifier = Modifier.padding(innerPadding))
                    } else {
                        SettingsScreen(repository,
                            onLogin = { navigate("login") },
                            onAbout = { navigate("about") },
                            onSponsor = { navigate("sponsor") },
                            onUpdate = { navigate("update") },
                            modifier = Modifier.padding(innerPadding))
                    }
                }
            }
        }
    }
}
