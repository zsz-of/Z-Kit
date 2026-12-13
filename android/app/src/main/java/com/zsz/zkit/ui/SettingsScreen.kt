package com.zsz.zkit.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioSectionTitle
import com.zsz.zkit.core.ZKitRepository

/** 设置页：账户入口、关于与更新（Glasmio 组件）。 */
@Composable
fun SettingsScreen(repository: ZKitRepository, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val config = remember { DemoHostConfig.aboutConfig(context) }
    var user by remember { mutableStateOf(repository.currentUser()) }
    var logoutMessage by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { user = repository.currentUser() }

    var showAccountDialog by remember { mutableStateOf(false) }
    var showLoginDialog by remember { mutableStateOf(false) }
    var deviceCode by remember { mutableStateOf<String?>(null) }
    var loginMessage by remember { mutableStateOf("") }

    LaunchedEffect(deviceCode) {
        val code = deviceCode ?: return@LaunchedEffect
        val deadline = System.currentTimeMillis() + 900_000
        while (System.currentTimeMillis() < deadline) {
            val result = runCatching { repository.pollLogin(code, 5L) }.getOrNull() ?: continue
            when (result.state) {
                ZKitRepository.AuthState.AUTHORIZED -> {
                    user = runCatching { repository.fetchUser() }.getOrNull() ?: repository.currentUser()
                    deviceCode = null; showLoginDialog = false
                    return@LaunchedEffect
                }
                ZKitRepository.AuthState.EXPIRED,
                ZKitRepository.AuthState.DENIED,
                ZKitRepository.AuthState.FAILED -> {
                    loginMessage = when (result.state) {
                        ZKitRepository.AuthState.EXPIRED -> "授权已过期，请重新登录"
                        ZKitRepository.AuthState.DENIED -> "你已拒绝授权"
                        else -> "授权失败，请重试"
                    }
                    deviceCode = null
                    return@LaunchedEffect
                }
                else -> Unit
            }
        }
        loginMessage = "授权超时，请重试"; deviceCode = null
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(vertical = zkitSpacing().xs),
        verticalArrangement = Arrangement.spacedBy(zkitSpacing().cardGroup),
    ) {
        Text("设置", style = IosTypography.largeTitle, modifier = Modifier.padding(horizontal = zkitSpacing().sm))

        GlasmioSectionTitle("账户")
        GlasmioGroupedList {
            GlasmioListRow(
                title = user?.name ?: user?.login ?: "未登录",
                subtitle = if (user != null) "@${user!!.login}" else "登录以备份与同步设置",
                systemName = "person.circle.fill",
                onClick = { showAccountDialog = true },
            )
        }

        GlasmioSectionTitle("关于")
        GlasmioGroupedList {
            GlasmioListRow(title = config.appName, subtitle = "版本 ${config.version}", systemName = "app.badge")
            GlasmioListRow(title = "开发者", detail = config.author, systemName = "person")
            GlasmioListRow(title = "简介", detail = config.description, systemName = "info.circle")
            config.links.forEach { link ->
                GlasmioListRow(title = link.label, systemName = "safari", onClick = {
                    runCatching<Unit> { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                })
            }
        }

        AboutUpdateCard(config = config, repository = repository)
        if (logoutMessage.isNotBlank()) StatusText(text = logoutMessage, isError = false,
            modifier = Modifier.padding(horizontal = zkitSpacing().sm))
    }

    if (showAccountDialog && user != null) {
        GlasmioAlertDialog(
            onDismissRequest = { showAccountDialog = false },
            title = "账户",
            message = "当前登录：${user!!.login}\n\n选择「退出登录」清除本地凭据。",
            buttons = listOf(
                GlasmioAlertButtonSpec("退出登录", {
                    repository.logout(); user = null; showAccountDialog = false
                    logoutMessage = "已退出登录"
                }, role = GlasmioAlertButtonRole.Destructive),
                GlasmioAlertButtonSpec("取消", { showAccountDialog = false }, role = GlasmioAlertButtonRole.Cancel),
            ),
        )
    } else if (showAccountDialog) {
        showAccountDialog = false
        showLoginDialog = true
    }

    if (showLoginDialog) {
        LoginDialog(
            repository = repository,
            onDismiss = { showLoginDialog = false; deviceCode = null },
            onDeviceCode = { code, _, _ -> deviceCode = code },
            message = loginMessage,
        )
    }
}


