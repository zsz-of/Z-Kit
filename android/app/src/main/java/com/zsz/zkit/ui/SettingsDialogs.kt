package com.zsz.zkit.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zsz.zkit.core.Installer
import com.zsz.zkit.core.ZKitRepository
import kotlinx.coroutines.launch
import java.io.File

/** 登录弹窗：设备码 + 水平进度条表示等待授权。 */
@Composable
fun LoginDialog(
    repository: ZKitRepository,
    onDismiss: () -> Unit,
    onDeviceCode: (code: String, interval: Long, expires: Long) -> Unit,
    message: String,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var started by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        runCatching { repository.startLogin() }
            .onSuccess { auth ->
                code = auth.userCode
                try {
                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("device code", auth.userCode))
                } catch (_: Exception) { }
                Installer.openBrowser(context, auth.uri)
                onDeviceCode(auth.deviceCode, auth.interval, auth.expiresIn)
                started = true
            }
            .onFailure { error = it.message ?: "请求设备码失败" }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("登录 GitHub") },
        text = {
            Column {
                Text("设备码", style = MaterialTheme.typography.labelMedium)
                Text(code.ifBlank { "正在请求…" },
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                Spacer(Modifier.size(MdSpacing.sm))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    if (error.isNotBlank()) error
                    else if (message.isNotBlank()) message
                    else "设备码已复制，请在浏览器粘贴并授权；正在等待授权…",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (error.isNotBlank()) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 关于页中的检查更新卡片（GitHub / 蓝奏云双渠道）。 */
@Composable
fun AboutUpdateCard(
    config: com.zsz.zkit.core.AboutConfig,
    repository: ZKitRepository,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var update by remember { mutableStateOf<ZKitRepository.Update?>(null) }
    var message by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val source = DemoHostConfig.updateSource(context)

    fun check() {
        scope.launch {
            busy = true
            runCatching { repository.checkUpdate(source, currentVersion = config.version) }
                .onSuccess { result ->
                    update = result
                    message = if (result == null) "当前已是最新版本" else "发现新版本 ${result.version}"
                }
                .onFailure { message = it.message ?: "检查失败"; isError = true }
            busy = false
        }
    }

    LaunchedEffect(Unit) { check() }

    SurfaceCard {
        Column(modifier = Modifier.fillMaxWidth().padding(MdSpacing.sm),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(MdSpacing.xs)) {
            Text("检查更新", style = MaterialTheme.typography.titleMedium)
            AnimatedVisibility(visible = busy, enter = fadeIn(), exit = fadeOut()) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            Button(onClick = { check() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                enabled = !busy) { Text("重新检查") }
            update?.let { current ->
                Text("版本 ${current.version}", style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary)
                Text(current.notes.ifBlank { "暂无更新说明" }, style = MaterialTheme.typography.bodyMedium)
                Button(onClick = {
                    scope.launch {
                        busy = true
                        downloadAndInstall(context, repository, source, current, false) { text, err ->
                            message = text; isError = err
                        }
                        busy = false
                    }
                }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !busy) {
                    Text("从 GitHub 下载并安装")
                }
                if (current.lanzouUrl != null) {
                    TonalAction(text = "从蓝奏云下载并安装（加速）", modifier = Modifier.fillMaxWidth(),
                        enabled = !busy, onClick = {
                            scope.launch {
                                busy = true
                                downloadAndInstall(context, repository, source, current, true) { text, err ->
                                    message = text; isError = err
                                }
                                busy = false
                            }
                        })
                }
            }
            StatusText(text = message, isError = isError)
        }
    }
}

private suspend fun downloadAndInstall(
    context: android.content.Context,
    repository: ZKitRepository,
    source: com.zsz.zkit.core.UpdateSource,
    update: ZKitRepository.Update,
    preferLanzou: Boolean,
    report: (String, Boolean) -> Unit,
) {
    report("正在下载并校验 SHA-256…", false)
    runCatching {
        val file = File(repository.downloadDir(), "update_${update.version}.apk")
        val downloaded = repository.downloadUpdate(update, source, file, preferLanzou)
        if (!Installer.canInstallUnknownApps(context)) {
            Installer.openInstallPermission(context)
            return@runCatching "已请求安装未知应用权限，请授权后重试" to true
        }
        Installer.installApk(context, File(downloaded.path))
        "已发起安装（校验值 ${downloaded.sha256.take(12)}…）" to false
    }.onSuccess { (text, error) -> report(text, error) }
        .onFailure { report(it.message ?: "下载或安装失败", true) }
}
