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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import com.zsz.zkit.core.AboutIconShape
import com.zsz.zkit.core.ZKitRepository

/** 设置页：账户入口、关于与更新（Glasmio 组件）。 */
@Composable
fun SettingsScreen(repository: ZKitRepository, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val config = remember { DemoHostConfig.aboutConfig(context) }
    var user by remember { mutableStateOf(repository.currentUser()) }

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
            .padding(horizontal = zkitSpacing().sm, vertical = zkitSpacing().md),
        verticalArrangement = Arrangement.spacedBy(zkitSpacing().sm),
    ) {
        Text("设置", style = IosTypography.largeTitle)

        SurfaceCard {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { showAccountDialog = true }.padding(zkitSpacing().md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(zkitSpacing().md),
            ) {
                if (user?.avatarUrl?.isNotBlank() == true) {
                    Image(
                        painter = rememberAsyncImagePainter(user!!.avatarUrl),
                        contentDescription = "头像",
                        modifier = Modifier.size(zkitSizes().avatar).clip(CircleShape),
                    )
                } else {
                    SfIcon("person.circle.fill", contentDescription = "头像", modifier = Modifier.size(zkitSizes().infoIcon * 2))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(user?.name ?: user?.login ?: "未登录", style = IosTypography.headline)
                    Text(
                        if (user != null) "@${user!!.login} · 点击管理账户" else "点击登录 GitHub 账户",
                        style = IosTypography.footnote, color = LocalGlassColors.current.secondaryContent,
                    )
                }
            }
        }

        SurfaceCard {
            Column(modifier = Modifier.fillMaxWidth().padding(zkitSpacing().md),
                verticalArrangement = Arrangement.spacedBy(zkitSpacing().sm)) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(zkitSpacing().xs)) {
                    SfIcon("info.circle", contentDescription = null, modifier = Modifier.size(zkitSizes().infoIcon))
                    Text("关于", style = IosTypography.headline)
                }
                config.icon?.let { icon ->
                    val dark = androidx.compose.foundation.isSystemInDarkTheme()
                    val bmp = if (dark) icon.dark else icon.light
                    val shape = when (icon.shape) {
                        AboutIconShape.CIRCLE -> CircleShape
                        AboutIconShape.ROUNDED_SQUARE -> zkitShapes().card
                        AboutIconShape.NONE -> null
                    }
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "${config.appName} 图标",
                        modifier = Modifier.size(zkitSizes().appIcon + zkitSizes().infoIcon).align(Alignment.CenterHorizontally)
                            .then(if (shape != null) Modifier.clip(shape) else Modifier),
                    )
                }
                Text(config.appName, style = IosTypography.title1)
                Text("版本 ${config.version}", style = IosTypography.body)
                Text("开发者：${config.author}", style = IosTypography.body)
                Text(config.description, style = IosTypography.body)
            }
        }

        AboutUpdateCard(config = config, repository = repository)
    }

    if (showAccountDialog && user != null) {
        GlasmioAlertDialog(
            onDismissRequest = { showAccountDialog = false },
            title = "账户",
            message = "当前登录：${user!!.login}\n\n选择「退出登录」清除本地凭据。",
            buttons = listOf(
                GlasmioAlertButtonSpec("退出登录", {
                    repository.logout(); user = null; showAccountDialog = false
                    Toast.makeText(context, "已退出登录", Toast.LENGTH_SHORT).show()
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


