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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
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
    // Demo 宿主传入的收款链接；接入 ZKit 的软件替换为自己的即可，组件不内置收款信息。
    val sponsorConfig = remember {
        demoSponsorConfig(
            wechatLink = "wxp://f2f0jxTxKPAA_gbxBfWEiVO5BkK-275g2hUBU4cdDJNiwrZ5EIsM0hhZ2SA5GK2RXYn7",
            alipayLink = "https://qr.alipay.com/fkx11041w0pjbbnivcyli91",
        )
    }

    LaunchedEffect(deviceCode) {
        val code = deviceCode ?: return@LaunchedEffect
        val deadline = System.currentTimeMillis() + authExpiresIn * 1000
        while (System.currentTimeMillis() < deadline) {
            val result = runCatching { repository.pollLogin(code, authInterval) }.getOrNull() ?: continue
            when (result.state) {
                ZKitRepository.AuthState.AUTHORIZED -> {
                    user = runCatching { repository.fetchUser() }.getOrNull() ?: repository.currentUser()
                    deviceCode = null
                    message = "登录成功"
                    isError = false
                    return@LaunchedEffect
                }
                ZKitRepository.AuthState.EXPIRED,
                ZKitRepository.AuthState.DENIED,
                ZKitRepository.AuthState.FAILED -> {
                    message = "授权失败：${result.state}"
                    isError = true
                    deviceCode = null
                    return@LaunchedEffect
                }
                else -> Unit
            }
        }
        message = "授权超时，请重试"
        isError = true
        deviceCode = null
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = MdSpacing.sm, vertical = MdSpacing.md),
        verticalArrangement = Arrangement.spacedBy(MdSpacing.sm),
    ) {
        Text("GitHub 账户", style = MaterialTheme.typography.headlineMedium)
        SectionCaption("登录后可将设置与数据备份到你的私有仓库")

        // 已登录 / 未登录切换：淡入 + 纵向展开动画
        AnimatedVisibility(
            visible = user != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            user?.let { current ->
                SurfaceCard {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(MdSpacing.md),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (current.avatarUrl.isNotBlank()) {
                            Image(
                                painter = rememberAsyncImagePainter(current.avatarUrl),
                                contentDescription = "GitHub 头像",
                                modifier = Modifier.size(88.dp).clip(CircleShape),
                            )
                            Spacer(Modifier.height(MdSpacing.sm))
                        }
                        Text(current.name ?: current.login, style = MaterialTheme.typography.titleLarge)
                        Text("@${current.login}", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(MdSpacing.xs))
                        InfoRow(label = "登录状态", value = "已授权")
                        Spacer(Modifier.height(MdSpacing.sm))
                        OutlinedButton(
                            onClick = {
                                repository.logout()
                                user = null
                                message = "已退出登录"
                                isError = false
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text("退出登录") }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = user == null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            SurfaceCard {
                Column(modifier = Modifier.fillMaxWidth().padding(MdSpacing.md)) {
                    Text("连接 GitHub", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(MdSpacing.xs))
                    SectionCaption("使用设备码授权，组件将自动创建名为 zkit-backup-<用户名> 的私有仓库")
                    Spacer(Modifier.height(MdSpacing.sm))
                    Button(
                        onClick = {
                            scope.launch {
                                message = "正在请求设备码…"
                                isError = false
                                runCatching { repository.startLogin() }
                                    .onSuccess { auth ->
                                        deviceCode = auth.deviceCode
                                        userCode = auth.userCode
                                        verificationUri = auth.uri
                                        authInterval = auth.interval
                                        authExpiresIn = auth.expiresIn
                                        val copied = runCatching {
                                            clipboard.setText(AnnotatedString(auth.userCode))
                                            true
                                        }.getOrDefault(false)
                                        message = if (copied) "设备码已复制，请在浏览器粘贴并授权"
                                                  else "请在浏览器输入设备码完成授权"
                                        Installer.openBrowser(context, auth.uri)
                                    }
                                    .onFailure { message = it.message ?: "登录失败"; isError = true }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        enabled = deviceCode == null,
                    ) { Text("使用 GitHub 登录") }

                    var showAdvanced by remember { mutableStateOf(false) }
                    TextButton(onClick = { showAdvanced = !showAdvanced },
                        modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(if (showAdvanced) "隐藏高级设置" else "高级：自定义 Client ID（可选）")
                    }
                    AnimatedVisibility(visible = showAdvanced,
                        enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                        Column {
                            OutlinedTextField(
                                value = clientIdOverride,
                                onValueChange = { clientIdOverride = it },
                                label = { Text("留空即使用内置 ZKit Client ID") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                            Spacer(Modifier.height(MdSpacing.xs))
                            OutlinedButton(
                                onClick = {
                                    repository.setClientId(clientIdOverride)
                                    message = if (clientIdOverride.isBlank())
                                        "已恢复使用内置 Client ID" else "已保存自定义 Client ID"
                                    isError = false
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            ) { Text("保存") }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = deviceCode != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            deviceCode?.let {
                SurfaceCard {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(MdSpacing.md),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("设备码", style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(MdSpacing.xs))
                        Text(userCode, style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(MdSpacing.sm))
                        Text("已自动复制，正在等待授权…", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(MdSpacing.sm))
                        OutlinedButton(
                            onClick = { Installer.openBrowser(context, verificationUri) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("重新打开验证页") }
                    }
                }
            }
        }

        // 赞助入口：点击后以 MD3 弹窗展示声明、二维码与直达方式
        SurfaceCard {
            Column(modifier = Modifier.fillMaxWidth().padding(MdSpacing.md)) {
                Text("赞助支持", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(MdSpacing.xs))
                SectionCaption("自愿支持开发者，让项目可以继续维护")
                Spacer(Modifier.height(MdSpacing.sm))
                FilledTonalButton(
                    onClick = { showSponsor = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text("赞助支持") }
            }
        }

        StatusText(text = message, isError = isError)
    }

    if (showSponsor) {
        SponsorDialog(
            config = sponsorConfig,
            repository = repository,
            onDismiss = { showSponsor = false },
        )
    }
}
