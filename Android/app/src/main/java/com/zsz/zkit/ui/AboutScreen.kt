package com.zsz.zkit.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.zsz.zkit.core.AboutConfig
import com.zsz.zkit.core.AboutIconShape
import com.zsz.zkit.core.Installer
import com.zsz.zkit.core.UpdateSource
import com.zsz.zkit.core.ZKitRepository
import kotlinx.coroutines.launch
import java.io.File

/**
 * 关于页（MD3）：顶部显示宿主传入的软件图标（形状与深浅色由宿主配置），
 * 展示作者 / GitHub / 自定义链接，并内置「检查更新」与双渠道下载。
 */
@Composable
fun AboutScreen(
    config: AboutConfig,
    updateSource: UpdateSource,
    repository: ZKitRepository,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var update by remember { mutableStateOf<ZKitRepository.Update?>(null) }
    var message by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val iconBitmap: Bitmap? = config.icon?.let { if (dark) it.dark else it.light }

    // 自动检查更新：进入关于页时检查一次
    LaunchedEffect(Unit) {
        busy = true
        runCatching { repository.checkUpdate(updateSource, currentVersion = config.version) }
            .onSuccess { result ->
                update = result
                message = if (result == null) "当前已是最新版本" else "发现新版本 ${result.version}"
            }
            .onFailure { message = it.message ?: "检查失败"; isError = true }
        busy = false
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = MdSpacing.sm, vertical = MdSpacing.md),
        verticalArrangement = Arrangement.spacedBy(MdSpacing.sm),
    ) {
        Text("关于", style = MaterialTheme.typography.headlineMedium)

        // 顶部软件图标：形状由宿主配置
        iconBitmap?.let { bmp ->
            val shape = when (config.icon?.shape) {
                AboutIconShape.CIRCLE -> CircleShape
                AboutIconShape.ROUNDED_SQUARE -> RoundedCornerShape(16.dp)
                AboutIconShape.NONE, null -> null
            }
            val imageModifier = Modifier.size(88.dp).then(
                if (shape != null) Modifier.clip(shape) else Modifier
            )
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "${config.appName} 图标",
                modifier = imageModifier.align(Alignment.CenterHorizontally),
            )
        }

        SurfaceCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(MdSpacing.md),
                verticalArrangement = Arrangement.spacedBy(MdSpacing.xs),
            ) {
                Text(config.appName, style = MaterialTheme.typography.titleLarge)
                Text("版本 ${config.version}", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("开发者：${config.author}", style = MaterialTheme.typography.bodyMedium)
                if (config.description.isNotBlank()) {
                    Text(config.description, style = MaterialTheme.typography.bodyMedium)
                }
                config.links.forEach { link ->
                    TextButton(onClick = { openUrl(context, link.url) },
                        modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(link.label)
                    }
                }
                TextButton(onClick = { openUrl(context, config.githubUrl) },
                    modifier = Modifier.heightIn(min = 48.dp)) { Text("GitHub 仓库") }
            }
        }

        // 检查更新（用户要求迁入关于页）
        SurfaceCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(MdSpacing.md),
                verticalArrangement = Arrangement.spacedBy(MdSpacing.xs),
            ) {
                Text("检查更新", style = MaterialTheme.typography.titleMedium)
                AnimatedVisibility(visible = busy, enter = fadeIn(), exit = fadeOut()) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Button(
                    onClick = {
                        scope.launch {
                            busy = true
                            runCatching { repository.checkUpdate(updateSource, currentVersion = config.version) }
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
                ) { Text("重新检查") }

                AnimatedVisibility(
                    visible = update != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    update?.let { current ->
                        Column(verticalArrangement = Arrangement.spacedBy(MdSpacing.xs)) {
                            Text("版本 ${current.version}", style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary)
                            Text(current.notes.ifBlank { "暂无更新说明" }, style = MaterialTheme.typography.bodyMedium)
                            Button(
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        downloadAndInstall(context, repository, updateSource, current, false) { text, error ->
                                            message = text; isError = error
                                        }
                                        busy = false
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !busy,
                            ) { Text("从 GitHub 下载并安装") }
                            if (current.lanzouUrl != null) {
                                TonalAction(text = "从蓝奏云下载并安装（加速）", modifier = Modifier.fillMaxWidth(),
                                    enabled = !busy, onClick = {
                                        scope.launch {
                                            busy = true
                                            downloadAndInstall(context, repository, updateSource, current, true) { text, error ->
                                                message = text; isError = error
                                            }
                                            busy = false
                                        }
                                    })
                            }
                        }
                    }
                }
                StatusText(text = message, isError = isError)
            }
        }
    }
}

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private suspend fun downloadAndInstall(
    context: Context,
    repository: ZKitRepository,
    source: UpdateSource,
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
