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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.zsz.zkit.core.Installer
import com.zsz.zkit.core.ZKitRepository
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(repository: ZKitRepository, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var user by remember { mutableStateOf(repository.currentUser()) }
    var deviceCode by remember { mutableStateOf<String?>(null) }
    var userCode by remember { mutableStateOf("") }
    var verificationUri by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var clientIdOverride by remember { mutableStateOf(repository.clientIdOverride) }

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
                            message = "请在浏览器打开验证页并输入设备码"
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

        deviceCode?.let { code ->
            Spacer(Modifier.height(24.dp))
            Card {
                Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("设备码", style = MaterialTheme.typography.labelLarge)
                    Text(userCode, style = MaterialTheme.typography.displaySmall)
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { Installer.openBrowser(context, verificationUri) }) {
                        Text("重新打开验证页")
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = {
                        scope.launch {
                            message = "正在确认授权…"
                            val interval = 5L
                            repeat(30) { attempt ->
                                val result = runCatching { repository.pollLogin(code, interval) }
                                    .getOrElse { return@launch run { message = it.message ?: "轮询失败" } }
                                when (result.state) {
                                    ZKitRepository.AuthState.AUTHORIZED -> {
                                        user = repository.fetchUser()
                                        deviceCode = null
                                        message = "登录成功"
                                        return@launch
                                    }
                                    ZKitRepository.AuthState.EXPIRED, ZKitRepository.AuthState.DENIED, ZKitRepository.AuthState.FAILED -> {
                                        message = "授权失败：${result.state}"
                                        return@launch
                                    }
                                    else -> if (attempt == 29) message = "授权超时，请重试"
                                }
                            }
                        }
                    }) { Text("我已授权，继续") }
                }
            }
        }

        if (message.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
