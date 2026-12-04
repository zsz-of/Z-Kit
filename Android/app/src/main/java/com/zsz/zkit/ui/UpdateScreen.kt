package com.zsz.zkit.ui

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.zsz.zkit.core.Installer
import com.zsz.zkit.core.ZKitRepository
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun UpdateScreen(repository: ZKitRepository, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var update by remember { mutableStateOf<ZKitRepository.Update?>(null) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
        Text("应用更新", style = MaterialTheme.typography.headlineMedium)
        Text("从 GitHub Release 获取匹配当前平台的安装包", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(16.dp))

        Button(
            onClick = {
                scope.launch {
                    busy = true
                    message = "正在检查更新…"
                    runCatching { repository.checkUpdate() }
                        .onSuccess { result ->
                            update = result
                            message = if (result == null) "当前已是最新版本" else "发现新版本 ${result.version}"
                        }
                        .onFailure { message = it.message ?: "检查失败" }
                    busy = false
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy,
        ) { Text("检查更新") }

        update?.let { current ->
            Spacer(Modifier.height(12.dp))
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("版本 ${current.version}", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text(current.notes.ifBlank { "暂无更新说明" }, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                busy = true
                                downloadAndInstall(context, repository, current, false) { message = it }
                                busy = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy,
                    ) { Text("从 GitHub 下载并安装") }
                    if (current.lanzouUrl != null) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    busy = true
                                    downloadAndInstall(context, repository, current, true) { message = it }
                                    busy = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !busy,
                        ) { Text("从蓝奏云下载并安装（加速）") }
                    }
                }
            }
        }

        if (message.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private suspend fun downloadAndInstall(
    context: Context,
    repository: ZKitRepository,
    update: ZKitRepository.Update,
    preferLanzou: Boolean,
    report: (String) -> Unit,
) {
    report("正在下载并校验 SHA-256…")
    runCatching {
        val file = File(repository.downloadDir(), "update_${update.version}.apk")
        val downloaded = repository.downloadUpdate(update, file, preferLanzou)
        if (!Installer.canInstallUnknownApps(context)) {
            Installer.openInstallPermission(context)
            return@runCatching "已请求安装未知应用权限，请授权后重试"
        }
        Installer.installApk(context, File(downloaded.path))
        "已发起安装（校验值 ${downloaded.sha256.take(12)}…）"
    }.onSuccess { report(it) }
        .onFailure { report(it.message ?: "下载或安装失败") }
}
