package com.zsz.zkit.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
    var clientIdOverride by remember { mutableStateOf(repository.clientIdOverride) }

    // 设备码出现后自动持续轮询登录状态，无需用户手动点击确认。
    LaunchedEffect(deviceCode) {
        val code = deviceCode ?: return@LaunchedEffect
        val deadline = System.currentTimeMillis() + authExpiresIn * 1000
        while (System.currentTimeMillis() < deadline) {
            // pollLogin 内部已按 GitHub 要求等待 interval 秒。
            val result = runCatching { repository.pollLogin(code, authInterval) }.getOrNull() ?: continue
            when (result.state) {
                ZKitRepository.AuthState.AUTHORIZED -> {
                    // pollLogin 已保存 token 并尝试拉取用户；这里再取一次，失败则回退到本地账户。
                    user = runCatching { repository.fetchUser() }.getOrNull() ?: repository.currentUser()
                    deviceCode = null
                    message = "登录成功"
                    return@LaunchedEffect
                }
                ZKitRepository.AuthState.EXPIRED,
                ZKitRepository.AuthState.DENIED,
                ZKitRepository.AuthState.FAILED -> {
                    message = "授权失败：${result.state}"
                    deviceCode = null
                    return@LaunchedEffect
                }
                else -> Unit
            }
        }
        message = "授权超时，请重试"
        deviceCode = null
    }

    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top,
    ) {
        Text("GitHub 账户", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(24.dp))

        user?.let { current ->
            Card {
                Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (current.avatarUrl.isNotBlank()) {
                        Image(
                            painter = rememberAsyncImagePainter(current.avatarUrl),
                            contentDescription = "头像",
                            modifier = Modifier.size(72.dp).clip(CircleShape),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(current.name ?: current.login, style = MaterialTheme.typography.titleLarge)
                    Text("@${current.login}", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = {
                repository.logout()
                user = null
                message = "已退出登录"
            }) { Text("退出登录") }
        } ?: run {
            Button(onClick = {
                scope.launch {
                    message = "正在请求设备码…"
                    runCatching { repository.startLogin() }
                        .onSuccess { auth ->
                            deviceCode = auth.deviceCode
                            userCode = auth.userCode
                            verificationUri = auth.uri
                            authInterval = auth.interval
                            authExpiresIn = auth.expiresIn

                            // 自动复制设备码；被拒绝/失败则仅打开浏览器，不阻断流程。
                            val copied = runCatching {
                                clipboard.setText(AnnotatedString(auth.userCode))
                                true
                            }.getOrDefault(false)
                            message = if (copied)
                                "设备码已复制，请在浏览器粘贴并授权"
                            else
                                "请在浏览器输入设备码完成授权"
                            Installer.openBrowser(context, auth.uri)
                        }
                        .onFailure { message = it.message ?: "登录失败" }
                }
            }) { Text("使用 GitHub 登录") }

            Spacer(Modifier.height(16.dp))
            var showAdvanced by remember { mutableStateOf(false) }
            TextButton(onClick = { showAdvanced = !showAdvanced }) {
                Text(if (showAdvanced) "隐藏高级设置" else "高级：自定义 Client ID（可选）")
            }
            if (showAdvanced) {
                OutlinedTextField(
                    value = clientIdOverride,
                    onValueChange = { clientIdOverride = it },
                    label = { Text("留空即使用内置 ZKit Client ID") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Button(onClick = {
                    repository.setClientId(clientIdOverride)
                    message = if (clientIdOverride.isBlank())
                        "已恢复使用内置 Client ID" else "已保存自定义 Client ID"
                }) { Text("保存") }
            }
        }

        deviceCode?.let {
            Spacer(Modifier.height(24.dp))
            Card {
                Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("设备码", style = MaterialTheme.typography.labelLarge)
                    Text(userCode, style = MaterialTheme.typography.displaySmall)
                    Spacer(Modifier.height(8.dp))
                    Text("已自动复制，正在等待授权…", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { Installer.openBrowser(context, verificationUri) }) {
                        Text("重新打开验证页")
                    }
                }
            }
        }

        if (message.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
