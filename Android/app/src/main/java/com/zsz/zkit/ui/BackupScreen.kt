package com.zsz.zkit.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.zsz.zkit.core.ZKitRepository
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun BackupScreen(repository: ZKitRepository, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val backups = remember { mutableStateListOf<ZKitRepository.Backup>() }
    var note by remember { mutableStateOf("") }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedName by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    var showUploadDialog by remember { mutableStateOf(false) }
    var uploadPercent by remember { mutableStateOf(0) }
    var uploadStage by remember { mutableStateOf("") }
    var uploadError by remember { mutableStateOf("") }
    var uploadDone by remember { mutableStateOf(false) }

    var editingBackup by remember { mutableStateOf<ZKitRepository.Backup?>(null) }
    var draftNote by remember { mutableStateOf("") }
    var deletingBackup by remember { mutableStateOf<ZKitRepository.Backup?>(null) }

    val context = LocalContext.current
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        selectedUri = uri
        selectedName = uri?.let { resolveDisplayName(context, it) } ?: ""
    }

    fun refresh() {
        scope.launch {
            runCatching { repository.listBackups() }
                .onSuccess { list ->
                    backups.clear(); backups.addAll(list)
                    message = if (list.isEmpty()) "暂无备份" else "共 ${list.size} 个备份"
                    isError = false
                }
                .onFailure { message = it.message ?: "加载备份失败"; isError = true }
        }
    }

    // 整页一起滚动：标题、上传卡片与备份列表同属一个滚动容器，避免上下两段各自滚动。
    Column(modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(
            modifier = Modifier.padding(horizontal = MdSpacing.sm, vertical = MdSpacing.md),
            verticalArrangement = Arrangement.spacedBy(MdSpacing.sm),
        ) {
            Text("数据备份", style = MaterialTheme.typography.headlineMedium)
            SectionCaption("备份上传到当前账户的私有仓库，可随时恢复")

            SurfaceCard {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(MdSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(MdSpacing.xs),
                ) {
                    OutlinedButton(
                        onClick = { pickFile.launch("*/*") },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text(selectedName.ifBlank { "选择 .zip 或 .json 备份文件" }) }

                    OutlinedTextField(
                        value = note, onValueChange = { note = it },
                        label = { Text("备注（可选）") },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                    )

                    TonalAction(text = "上传备份", modifier = Modifier.fillMaxWidth(),
                        enabled = selectedUri != null, onClick = {
                            val uri = selectedUri ?: return@TonalAction
                            val file = repository.copyToCache(uri, selectedName)
                            uploadPercent = 0; uploadStage = "准备上传…"
                            uploadError = ""; uploadDone = false; showUploadDialog = true
                            scope.launch {
                                runCatching { repository.startUpload(file, note) }
                                    .onFailure { uploadError = it.message ?: "启动上传失败"; uploadDone = true }
                                val deadline = System.currentTimeMillis() + 120_000
                                while (System.currentTimeMillis() < deadline && uploadError.isBlank() && !uploadDone) {
                                    delay(300)
                                    val status = try {
                                        repository.queryUploadStatus()
                                    } catch (e: Exception) {
                                        uploadError = "查询上传状态失败：${e.message ?: e::class.simpleName}"
                                        break
                                    }
                                    uploadPercent = status.percent; uploadStage = status.stage
                                    if (status.error.isNotBlank()) { uploadError = status.error; break }
                                    if (status.done) { uploadDone = true; break }
                                }
                                if (uploadError.isBlank() && !uploadDone) uploadError = "上传超时"
                                if (uploadDone) {
                                    selectedUri = null; selectedName = ""; note = ""; refresh()
                                }
                            }
                        })

                    TextButton(onClick = { refresh() }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("刷新列表")
                    }
                    StatusText(text = message, isError = isError)
                }
            }

            Text("备份列表", style = MaterialTheme.typography.titleMedium)
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = MdSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(MdSpacing.xs),
        ) {
            backups.forEach { backup ->
                AnimatedVisibility(visible = true, enter = fadeIn() + expandVertically()) {
                    ListItem(
                        headlineContent = { Text(backup.fileName, style = MaterialTheme.typography.titleMedium) },
                        supportingContent = {
                            Column {
                                Text("${backup.format.uppercase()} · ${backup.size} 字节 · ${backup.createdAt}",
                                    style = MaterialTheme.typography.bodySmall)
                                Text("备注：${backup.note.ifBlank { "无" }}", style = MaterialTheme.typography.bodySmall)
                            }
                        },
                        trailingContent = {
                            Row {
                                TextButton(onClick = {
                                    editingBackup = backup; draftNote = backup.note
                                }, modifier = Modifier.heightIn(min = 48.dp)) { Text("改备注") }
                                TextButton(onClick = {
                                    scope.launch {
                                        message = "正在下载并校验…"; isError = false
                                        runCatching {
                                            val dest = File(repository.downloadDir(), "${backup.id}_${backup.fileName}")
                                            repository.downloadBackup(backup.id, dest)
                                            if (backup.format == "zip") {
                                                val target = File(dest.parentFile, "restored_${backup.id}")
                                                repository.restoreZip(dest, target)
                                                "已恢复到 ${target.absolutePath}"
                                            } else "已下载到 ${dest.absolutePath}"
                                        }.onSuccess { message = it }
                                            .onFailure { message = it.message ?: "恢复失败"; isError = true }
                                    }
                                }, modifier = Modifier.heightIn(min = 48.dp)) { Text("恢复") }
                                TextButton(onClick = { deletingBackup = backup },
                                    modifier = Modifier.heightIn(min = 48.dp)) { Text("删除") }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    // 上传进度对话框
    if (showUploadDialog) {
        AlertDialog(
            onDismissRequest = { if (uploadDone || uploadError.isNotBlank()) showUploadDialog = false },
            title = { Text(if (uploadDone) "上传完成" else if (uploadError.isNotBlank()) "上传失败" else "正在上传备份") },
            text = {
                Column {
                    if (uploadError.isBlank()) {
                        LinearProgressIndicator(progress = { uploadPercent / 100f }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(MdSpacing.sm))
                        Text("$uploadPercent%  $uploadStage", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Text(uploadError, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                if (uploadDone || uploadError.isNotBlank())
                    TextButton(onClick = { showUploadDialog = false }) { Text("确定") }
            },
        )
    }

    // 改备注对话框
    editingBackup?.let { backup ->
        AlertDialog(
            onDismissRequest = { editingBackup = null },
            title = { Text("修改备注") },
            text = {
                OutlinedTextField(value = draftNote, onValueChange = { draftNote = it },
                    label = { Text("备注") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        runCatching { repository.setNote(backup.id, draftNote) }
                            .onSuccess { refresh() }
                            .onFailure { message = it.message ?: "更新备注失败"; isError = true }
                    }
                    editingBackup = null
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { editingBackup = null }) { Text("取消") } },
        )
    }

    // 删除确认对话框
    deletingBackup?.let { backup ->
        AlertDialog(
            onDismissRequest = { deletingBackup = null },
            title = { Text("删除备份") },
            text = { Text("确定要删除“${backup.fileName}”吗？此操作不可撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        runCatching { repository.deleteBackup(backup.id) }
                            .onSuccess { refresh() }
                            .onFailure { message = it.message ?: "删除失败"; isError = true }
                    }
                    deletingBackup = null
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { deletingBackup = null }) { Text("取消") } },
        )
    }
}

/**
 * 从 content:// URI 读取真实的显示文件名。
 * 不能直接用 Uri.lastPathSegment：文档选择器返回的通常是文档 ID（如 document:1000096843），
 * 没有 .zip/.json 扩展名，核心会拒绝上传。
 */
private fun resolveDisplayName(context: Context, uri: Uri): String {
    val column = OpenableColumns.DISPLAY_NAME
    val queried = context.contentResolver.query(uri, arrayOf(column), null, null, null)?.use { cursor ->
        val index = cursor.getColumnIndex(column)
        if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
    }
    if (!queried.isNullOrBlank()) return queried.substringAfterLast('/').substringAfterLast('\\')
    return uri.lastPathSegment?.substringAfterLast(':').orEmpty()
}
