package com.zsz.zkit.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zsz.zkit.core.Installer
import com.zsz.zkit.core.ZKitRepository
import kotlinx.coroutines.launch

/** GitHub 设备码登录页（MD3，对应设计稿）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(repository: ZKitRepository, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var deviceCode by remember { mutableStateOf<String?>(null) }
    var userCode by remember { mutableStateOf("") }
    var verificationUri by remember { mutableStateOf("") }
    var interval by remember { mutableStateOf(5L) }
    var expiresIn by remember { mutableStateOf(900L) }
    var message by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var clientIdOverride by remember { mutableStateOf(repository.clientIdOverride) }
    var showAdvanced by remember { mutableStateOf(false) }

    LaunchedEffect(deviceCode) {
        val code = deviceCode ?: return@LaunchedEffect
        val deadline = System.currentTimeMillis() + expiresIn * 1000
        while (System.currentTimeMillis() < deadline) {
            val result = runCatching { repository.pollLogin(code, interval) }.getOrNull() ?: continue
            when (result.state) {
                ZKitRepository.AuthState.AUTHORIZED -> {
                    runCatching { repository.fetchUser() }
                    onBack()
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

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopAppBar(
            title = { Text("登录 GitHub") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
            },
        )
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("设备码登录", style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer)
                    Text(
                        "在浏览器中粘贴设备码并授权，登录后将自动为你创建私有备份仓库。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }

            Text("设备码", style = MaterialTheme.typography.titleMedium)
            Text(
                userCode.ifBlank { "尚未获取" },
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )

            androidx.compose.foundation.layout.Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FilledTonalButton(
                    onClick = { clipboard.setText(AnnotatedString(userCode)) },
                    enabled = userCode.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null)
                    Text(" 复制设备码")
                }
                Button(
                    onClick = { if (verificationUri.isNotBlank()) Installer.openBrowser(context, verificationUri) },
                    enabled = verificationUri.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.OpenInBrowser, contentDescription = null)
                    Text(" 打开浏览器")
                }
            }

            AnimatedVisibility(visible = deviceCode != null,
                enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(8.dp))
                    Text("正在等待授权完成…", style = MaterialTheme.typography.bodyMedium)
                }
            }

            OutlinedButton(onClick = { showAdvanced = !showAdvanced }, modifier = Modifier.fillMaxWidth()) {
                Text(if (showAdvanced) "隐藏高级设置" else "高级：自定义 Client ID（可选）")
            }
            AnimatedVisibility(visible = showAdvanced,
                enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = clientIdOverride, onValueChange = { clientIdOverride = it },
                        label = { Text("Client ID") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    )
                    FilledTonalButton(onClick = {
                        repository.setClientId(clientIdOverride)
                        message = if (clientIdOverride.isBlank()) "已恢复使用内置 Client ID" else "已保存自定义 Client ID"
                        isError = false
                    }, modifier = Modifier.fillMaxWidth()) { Text("保存") }
                }
            }

            FilledTonalButton(
                onClick = {
                    scope.launch {
                        message = "正在请求设备码…"; isError = false
                        runCatching { repository.startLogin() }
                            .onSuccess { auth ->
                                deviceCode = auth.deviceCode; userCode = auth.userCode
                                verificationUri = auth.uri; interval = auth.interval; expiresIn = auth.expiresIn
                                val copied = runCatching {
                                    clipboard.setText(AnnotatedString(auth.userCode)); true
                                }.getOrDefault(false)
                                message = if (copied) "设备码已复制，请在浏览器粘贴完成授权" else "请在浏览器输入设备码完成授权"
                                Installer.openBrowser(context, auth.uri)
                            }
                            .onFailure { message = it.message ?: "登录失败"; isError = true }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = deviceCode == null,
            ) { Text("使用 GitHub 登录") }

            StatusText(text = message, isError = isError)
        }
    }
}
