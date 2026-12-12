package com.zsz.zkit.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.zsz.zkit.core.AboutIconShape
import com.zsz.zkit.core.Installer
import com.zsz.zkit.core.ZKitRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 设置页：账户入口（头像+名称，弹窗登录/退出）、关于（i 圆圈图标 + 高分辨率深浅色图标）、检查更新。
 * 登录设备码与等待授权进度均为弹窗，主页不再有独立登录页。
 */
@Composable
fun SettingsScreen(repository: ZKitRepository, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val config = remember { DemoHostConfig.aboutConfig(context) }
    var user by remember { mutableStateOf(repository.currentUser()) }

    // 从其它页面切回时刷新账号状态，避免使用导航保存的旧状态导致“登录掉线”假象。
    LaunchedEffect(Unit) { user = repository.currentUser() }

    var showAccountDialog by remember { mutableStateOf(false) }
    var showLoginDialog by remember { mutableStateOf(false) }
    var deviceCode by remember { mutableStateOf<String?>(null) }
    var userCode by remember { mutableStateOf("") }
    var authInterval by remember { mutableStateOf(5L) }
    var authExpiresIn by remember { mutableStateOf(900L) }
    var loginMessage by remember { mutableStateOf("") }

    LaunchedEffect(deviceCode) {
        val code = deviceCode ?: return@LaunchedEffect
        val deadline = System.currentTimeMillis() + authExpiresIn * 1000
        while (System.currentTimeMillis() < deadline) {
            val result = runCatching { repository.pollLogin(code, authInterval) }.getOrNull() ?: continue
            when (result.state) {
                ZKitRepository.AuthState.AUTHORIZED -> {
                    user = runCatching { repository.fetchUser() }.getOrNull() ?: repository.currentUser()
                    deviceCode = null; showLoginDialog = false
                    return@LaunchedEffect
                }
                ZKitRepository.AuthState.EXPIRED, ZKitRepository.AuthState.DENIED, ZKitRepository.AuthState.FAILED -> {
                    loginMessage = "授权失败：${result.state}"; deviceCode = null
                    return@LaunchedEffect
                }
                else -> Unit
            }
        }
        loginMessage = "授权超时，请重试"; deviceCode = null
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = MdSpacing.sm, vertical = MdSpacing.md),
        verticalArrangement = Arrangement.spacedBy(MdSpacing.sm),
    ) {
        Text("设置", style = MaterialTheme.typography.headlineMedium)

        // 账户入口：头像 + 名称
        SurfaceCard {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { showAccountDialog = true }
                    .padding(MdSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MdSpacing.md),
            ) {
                if (user?.avatarUrl?.isNotBlank() == true) {
                    Image(
                        painter = rememberAsyncImagePainter(user!!.avatarUrl),
                        contentDescription = "头像",
                        modifier = Modifier.size(56.dp).clip(CircleShape),
                    )
                } else {
                    Surface(
                        modifier = Modifier.size(56.dp).clip(CircleShape),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        if (user == null) {
                            Icon(
                                Icons.Filled.Person,
                                contentDescription = "未登录用户",
                                modifier = Modifier.padding(14.dp).size(28.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        } else {
                            Text(
                                user!!.login.take(1).uppercase(),
                                modifier = Modifier.padding(16.dp),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(user?.name ?: user?.login ?: "未登录", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (user != null) "@${user!!.login} · 点击管理账户" else "点击登录 GitHub 账户",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // 关于（i 加圆圈）
        SurfaceCard {
            Column(modifier = Modifier.fillMaxWidth().padding(MdSpacing.md),
                verticalArrangement = Arrangement.spacedBy(MdSpacing.sm)) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MdSpacing.xs)) {
                    Icon(Icons.Filled.Info, contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary)
                    Text("关于", style = MaterialTheme.typography.titleMedium)
                }
                config.icon?.let { icon ->
                    val dark = androidx.compose.foundation.isSystemInDarkTheme()
                    val bmp = if (dark) icon.dark else icon.light
                    val shape = when (icon.shape) {
                        AboutIconShape.CIRCLE -> CircleShape
                        AboutIconShape.ROUNDED_SQUARE -> RoundedCornerShape(20.dp)
                        AboutIconShape.NONE -> null
                    }
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "${config.appName} 图标",
                        modifier = Modifier.size(96.dp).align(Alignment.CenterHorizontally)
                            .then(if (shape != null) Modifier.clip(shape) else Modifier),
                    )
                }
                Text(config.appName, style = MaterialTheme.typography.titleLarge)
                Text("版本 ${config.version}", style = MaterialTheme.typography.bodyMedium)
                Text("开发者：${config.author}", style = MaterialTheme.typography.bodyMedium)
                Text(config.description, style = MaterialTheme.typography.bodyMedium)
            }
        }

        // 检查更新入口（复用独立 About 的检查逻辑）
        AboutUpdateCard(config = config, repository = repository)
    }

    // 账户弹窗：已登录 -> 退出选项卡；未登录 -> 触发登录弹窗
    if (showAccountDialog) {
        if (user != null) {
            AlertDialog(
                onDismissRequest = { showAccountDialog = false },
                title = { Text("账户") },
                text = { Text("当前登录：${user!!.login}\n\n选择「退出登录」清除本地凭据。") },
                confirmButton = {
                    TextButton(onClick = {
                        repository.logout(); user = null; showAccountDialog = false
                        Toast.makeText(context, "已退出登录", Toast.LENGTH_SHORT).show()
                    }) { Text("退出登录") }
                },
                dismissButton = { TextButton(onClick = { showAccountDialog = false }) { Text("取消") } },
            )
        } else {
            showAccountDialog = false
            showLoginDialog = true
        }
    }

    if (showLoginDialog) {
        LoginDialog(
            repository = repository,
            onDismiss = { showLoginDialog = false; deviceCode = null },
            onDeviceCode = { code, interval, expires ->
                deviceCode = code; authInterval = interval; authExpiresIn = expires
            },
            message = loginMessage,
        )
    }
}
