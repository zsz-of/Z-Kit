package com.zsz.zkit.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import coil.compose.rememberAsyncImagePainter
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.ui.GlasmioTextField
import com.zsz.zkit.core.Installer
import com.zsz.zkit.core.ZKitRepository
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(repository: ZKitRepository, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var user by remember { mutableStateOf(repository.currentUser()) }
    var deviceCode by remember { mutableStateOf<String?>(null) }
    var userCode by remember { mutableStateOf("") }
    var verificationUri by remember { mutableStateOf("") }
    var authInterval by remember { mutableStateOf(5L) }
    var authExpiresIn by remember { mutableStateOf(900L) }
    var message by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var clientIdOverride by remember { mutableStateOf(repository.clientIdOverride) }
    var showSponsor by remember { mutableStateOf(false) }
    val sponsorConfig = remember {
        val h = com.zsz.zkit.core.HostConfig.get(context)
        demoSponsorConfig(wechatLink = h.wechatLink, alipayLink = h.alipayLink)
    }

    LaunchedEffect(deviceCode) {
        val code = deviceCode ?: return@LaunchedEffect
        val deadline = System.currentTimeMillis() + authExpiresIn * 1000
        while (System.currentTimeMillis() < deadline) {
            val result = runCatching { repository.pollLogin(code, authInterval) }.getOrNull() ?: continue
            when (result.state) {
                ZKitRepository.AuthState.AUTHORIZED -> {
                    user = runCatching { repository.fetchUser() }.getOrNull() ?: repository.currentUser()
                    deviceCode = null; message = "登录成功"; isError = false
                    return@LaunchedEffect
                }
                ZKitRepository.AuthState.EXPIRED,
                ZKitRepository.AuthState.DENIED,
                ZKitRepository.AuthState.FAILED -> {
                    message = when (result.state) {
                        ZKitRepository.AuthState.EXPIRED -> "授权已过期，请重新登录"
                        ZKitRepository.AuthState.DENIED -> "你已拒绝授权"
                        else -> "授权失败，请重试"
                    }
                    isError = true; deviceCode = null
                    return@LaunchedEffect
                }
                else -> Unit
            }
        }
        message = "授权超时，请重试"; isError = true; deviceCode = null
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = zkitSpacing().sm, vertical = zkitSpacing().md),
        verticalArrangement = Arrangement.spacedBy(zkitSpacing().sm),
    ) {
        Text("GitHub 账户", style = IosTypography.largeTitle)
        SectionCaption("登录后可将设置与数据备份到你的私有仓库")

        AnimatedVisibility(visible = user != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            user?.let { current ->
                SurfaceCard {
                    Column(Modifier.fillMaxWidth().padding(zkitSpacing().md), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (current.avatarUrl.isNotBlank()) {
                            Image(
                                painter = rememberAsyncImagePainter(current.avatarUrl),
                                contentDescription = "GitHub 头像",
                                modifier = Modifier.size(zkitSizes().appIcon).clip(CircleShape),
                            )
                            Spacer(Modifier.height(zkitSpacing().sm))
                        }
                        Text(current.name ?: current.login, style = IosTypography.title1)
                        Text("@${current.login}", style = IosTypography.body, color = LocalGlassColors.current.secondaryContent)
                        Spacer(Modifier.height(zkitSpacing().xs))
                        InfoRow(label = "登录状态", value = "已授权")
                        Spacer(Modifier.height(zkitSpacing().sm))
                        TonalAction(text = "退出登录", symbol = "rectangle.portrait.and.arrow.right",
                            destructive = true, modifier = Modifier.fillMaxWidth(), onClick = {
                            repository.logout(); user = null; message = "已退出登录"; isError = false
                        })
                    }
                }
            }
        }

        AnimatedVisibility(visible = user == null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            SurfaceCard {
                Column(Modifier.fillMaxWidth().padding(zkitSpacing().md)) {
                    Text("连接 GitHub", style = IosTypography.headline)
                    Spacer(Modifier.height(zkitSpacing().xs))
                    SectionCaption("使用设备码授权，登录后将自动创建一个以你的用户名命名的私有仓库（zkit-backup-…）")
                    Spacer(Modifier.height(zkitSpacing().sm))
                    TonalAction(
                        text = "使用 GitHub 登录",
                        symbol = "person.circle.fill",
                        emphasis = io.github.neoruaa.glasmio.glass.GlassEmphasis.Prominent,
                        size = io.github.neoruaa.glasmio.ui.GlasmioButtonSize.Large,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = deviceCode == null,
                        onClick = {
                            scope.launch {
                                message = "正在请求设备码…"; isError = false
                                runCatching { repository.startLogin() }
                                    .onSuccess { auth ->
                                        deviceCode = auth.deviceCode; userCode = auth.userCode
                                        verificationUri = auth.uri; authInterval = auth.interval; authExpiresIn = auth.expiresIn
                                        val copied = runCatching {
                                            clipboard.setText(AnnotatedString(auth.userCode)); true
                                        }.getOrDefault(false)
                                        message = if (copied) "设备码已复制，请在浏览器粘贴并授权" else "请在浏览器输入设备码完成授权"
                                        Installer.openBrowser(context, auth.uri)
                                    }
                                    .onFailure { message = it.message ?: "登录失败"; isError = true }
                            }
                        },
                    )

                    var showAdvanced by remember { mutableStateOf(false) }
                    TonalAction(
                        text = if (showAdvanced) "隐藏高级设置" else "高级：自定义 Client ID（可选）",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { showAdvanced = !showAdvanced },
                    )
                    AnimatedVisibility(visible = showAdvanced, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                        Column {
                            GlasmioTextField(
                                value = clientIdOverride,
                                onValueChange = { clientIdOverride = it },
                                placeholder = "留空即使用内置 Z-Kit Client ID",
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(zkitSpacing().xs))
                            TonalAction(text = "保存", modifier = Modifier.fillMaxWidth(), onClick = {
                                repository.setClientId(clientIdOverride)
                                message = if (clientIdOverride.isBlank()) "已恢复使用内置 Client ID" else "已保存自定义 Client ID"
                                isError = false
                            })
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = deviceCode != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            deviceCode?.let {
                SurfaceCard {
                    Column(Modifier.fillMaxWidth().padding(zkitSpacing().md), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("设备码", style = IosTypography.footnote, color = LocalGlassColors.current.secondaryContent)
                        Spacer(Modifier.height(zkitSpacing().xs))
                        Text(userCode, style = IosTypography.largeTitle, color = LocalGlassColors.current.accent)
                        Spacer(Modifier.height(zkitSpacing().sm))
                        Text("设备码已复制，请在浏览器粘贴完成授权，随后将自动继续。", style = IosTypography.footnote)
                        Spacer(Modifier.height(zkitSpacing().sm))
                        TonalAction(text = "重新打开验证页", onClick = { Installer.openBrowser(context, verificationUri) })
                    }
                }
            }
        }

        SurfaceCard {
            Column(Modifier.fillMaxWidth().padding(zkitSpacing().md)) {
                Text("赞助支持", style = IosTypography.headline)
                Spacer(Modifier.height(zkitSpacing().xs))
                SectionCaption("自愿支持开发者，让项目可以继续维护")
                Spacer(Modifier.height(zkitSpacing().sm))
                TonalAction(text = "赞助支持", modifier = Modifier.fillMaxWidth(), onClick = { showSponsor = true })
            }
        }

        StatusText(text = message, isError = isError)
    }

    if (showSponsor) {
        SponsorDialog(config = sponsorConfig, repository = repository, onDismiss = { showSponsor = false })
    }
}




