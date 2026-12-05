package com.zsz.zkit.ui

import android.content.Context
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
    var isError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = MdSpacing.sm, vertical = MdSpacing.md),
        verticalArrangement = Arrangement.spacedBy(MdSpacing.sm),
    ) {
        Text("应用更新", style = MaterialTheme.typography.headlineMedium)
        SectionCaption("从 GitHub Release 获取匹配当前平台的安装包，校验 SHA-256 后安装")

        AnimatedVisibility(visible = busy, enter = fadeIn(), exit = fadeOut()) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        Button(
            onClick = {
                scope.launch {
                    busy = true; message = "正在检查更新…"; isError = false
                    runCatching { repository.checkUpdate() }
                        .onSuccess { result ->
                            update = result
                            message = if (result == null) "当前已是最新版本" else "发现新版本 ${result.version}"
                        }
                        .onFailure { message = it.message ?: "检查失败"; isError = true }
                    busy = false
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            enabled = !busy,
        ) { Text("检查更新") }

        AnimatedVisibility(
            visible = update != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            update?.let { current ->
                SurfaceCard {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(MdSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(MdSpacing.xs),
                    ) {
                        Text("版本 ${current.version}", style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary)
                        Text("更新说明", style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(current.notes.ifBlank { "暂无更新说明" }, style = MaterialTheme.typography.bodyMedium)

                        Spacer(Modifier.padding(top = MdSpacing.xs))
                        Button(
                            onClick = {
                                scope.launch {
                                    busy = true
                                    downloadAndInstall(context, repository, current, false) { text, error ->
                                        message = text; isError = error
                                    }
                                    busy = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            enabled = !busy,
                        ) { Text("从 GitHub 下载并安装") }

                        if (current.lanzouUrl != null) {
                            TonalAction(text = "从蓝奏云下载并安装（加速）", modifier = Modifier.fillMaxWidth(),
                                enabled = !busy, onClick = {
                                    scope.launch {
                                        busy = true
                                        downloadAndInstall(context, repository, current, true) { text, error ->
                                            message = text; isError = error
                                        }
                                        busy = false
                                    }
                                })
                        }
                    }
                }
            }
        }

        StatusText(text = message, isError = isError)
    }
}

private suspend fun downloadAndInstall(
    context: Context,
    repository: ZKitRepository,
    update: ZKitRepository.Update,
    preferLanzou: Boolean,
    report: (String, Boolean) -> Unit,
) {
    report("正在下载并校验 SHA-256…", false)
    runCatching {
        val file = File(repository.downloadDir(), "update_${update.version}.apk")
        val downloaded = repository.downloadUpdate(update, file, preferLanzou)
        if (!Installer.canInstallUnknownApps(context)) {
            Installer.openInstallPermission(context)
            return@runCatching "已请求安装未知应用权限，请授权后重试" to true
        }
        Installer.installApk(context, File(downloaded.path))
        "已发起安装（校验值 ${downloaded.sha256.take(12)}…）" to false
    }.onSuccess { (text, error) -> report(text, error) }
        .onFailure { report(it.message ?: "下载或安装失败", true) }
}
