package com.zsz.zkit.ui

import android.widget.Toast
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
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.zsz.zkit.core.Installer
import com.zsz.zkit.core.ZKitRepository
import kotlinx.coroutines.launch
import java.io.File

/** 检查更新页（MD3，对应设计稿）。双渠道下载，SHA-256 校验后交给系统安装器。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateScreen(repository: ZKitRepository, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val config = remember { DemoHostConfig.aboutConfig(context) }
    val source = DemoHostConfig.updateSource(context)

    var update by remember { mutableStateOf<ZKitRepository.Update?>(null) }
    var message by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    fun check() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            busy = true
            runCatching { repository.checkUpdate(source, currentVersion = config.version) }
                .onSuccess { result ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    update = result
                    message = if (result == null) "当前已是最新版本" else "发现新版本 ${result.version}"
                }
                .onFailure { message = it.message ?: "检查失败"; isError = true }
            busy = false
        }
    }

    LaunchedEffect(Unit) { check() }

    fun downloadAndInstall(preferLanzou: Boolean) {
        val current = update ?: return
        scope.launch {
            busy = true
            message = "正在下载并校验 SHA-256…"; isError = false
            runCatching {
                val file = File(repository.downloadDir(), "update_${current.version}.apk")
                val downloaded = repository.downloadUpdate(current, source, file, preferLanzou)
                if (!Installer.canInstallUnknownApps(context)) {
                    Installer.openInstallPermission(context)
                    return@runCatching "已请求安装未知应用权限，请授权后重试" to true
                }
                Installer.installApk(context, File(downloaded.path))
                "已发起安装（校验值 ${downloaded.sha256.take(12)}…）" to false
            }.onSuccess { (text, error) -> message = text; isError = error }
                .onFailure { message = it.message ?: "下载或安装失败"; isError = true }
            busy = false
        }
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopAppBar(
            title = { Text("检查更新") },
            navigationIcon = {
                HapticBackButton(onBack = onBack)
            },
        )
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 检查更新用 MD3 圆形进度指示器（CircularProgressIndicator），居中显示。
            AnimatedVisibility(visible = busy, enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                    Text("正在检查更新…", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            update?.let { current ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.SystemUpdate, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("发现新版本 ${current.version}", style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(current.notes.ifBlank { "暂无更新说明" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }

                androidx.compose.foundation.layout.Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Button(onClick = { downloadAndInstall(false) }, enabled = !busy,
                        modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Download, contentDescription = null)
                        Text(" GitHub 下载")
                    }
                    if (current.lanzouUrl != null) {
                        FilledTonalButton(onClick = { downloadAndInstall(true) }, enabled = !busy,
                            modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Bolt, contentDescription = null)
                            Text(" 蓝奏云加速")
                        }
                    }
                }
            }

            FilledTonalButton(onClick = { check() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.SystemUpdate, contentDescription = null)
                Text(" 重新检查")
            }

            StatusText(text = message, isError = isError)

            Text("下载后将校验 SHA-256，校验通过才会安装。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

