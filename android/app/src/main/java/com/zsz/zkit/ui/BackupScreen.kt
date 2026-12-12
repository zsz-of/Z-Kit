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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.scaffold.GlasmioProgressIndicator
import io.github.neoruaa.glasmio.ui.GlasmioAlertFieldGroup
import io.github.neoruaa.glasmio.ui.GlasmioAlertTextField
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioTextField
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

    Column(modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(
            modifier = Modifier.padding(horizontal = zkitSpacing().sm, vertical = zkitSpacing().md),
            verticalArrangement = Arrangement.spacedBy(zkitSpacing().sm),
        ) {
            Text("数据备份", style = IosTypography.largeTitle)
            SectionCaption("备份上传到当前账户的私有仓库，可随时恢复")

            SurfaceCard {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(zkitSpacing().sm),
                    verticalArrangement = Arrangement.spacedBy(zkitSpacing().xs),
                ) {
                    TonalAction(
                        text = selectedName.ifBlank { "选择 .zip 或 .json 备份文件" },
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { pickFile.launch("*/*") },
                    )
                    GlasmioTextField(
                        value = note, onValueChange = { note = it },
                        placeholder = "备注（可选）",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TonalAction(
                        text = "上传备份", modifier = Modifier.fillMaxWidth(),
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
                        },
                    )
                    TonalAction(text = "刷新列表", modifier = Modifier.fillMaxWidth(), onClick = { refresh() })
                    StatusText(text = message, isError = isError)
                }
            }

            Text("备份列表", style = IosTypography.headline)
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = zkitSpacing().sm),
            verticalArrangement = Arrangement.spacedBy(zkitSpacing().xs),
        ) {
            backups.forEach { backup ->
                AnimatedVisibility(visible = true, enter = fadeIn() + expandVertically()) {
                    GlasmioListRow(
                        title = backup.fileName,
                        subtitle = "${backup.format.uppercase()} · ${backup.size} 字节 · ${backup.createdAt}",
                        detail = "备注：${backup.note.ifBlank { "无" }}",
                        showTopSeparator = false,
                        modifier = Modifier.fillMaxWidth(),
                        trailing = {
                            Row(horizontalArrangement = Arrangement.spacedBy(zkitSpacing().xs)) {
                                TonalAction(text = "改备注", onClick = {
                                    editingBackup = backup; draftNote = backup.note
                                })
                                TonalAction(text = "恢复", onClick = {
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
                                })
                                TonalAction(text = "删除", onClick = { deletingBackup = backup })
                            }
                        },
                    )
                }
            }
        }
    }

    if (showUploadDialog) {
        GlasmioAlertDialog(
            onDismissRequest = { if (uploadDone || uploadError.isNotBlank()) showUploadDialog = false },
            title = if (uploadDone) "上传完成" else if (uploadError.isNotBlank()) "上传失败" else "正在上传备份",
            message = if (uploadError.isNotBlank()) uploadError else "$uploadPercent%  $uploadStage",
            buttons = if (uploadDone || uploadError.isNotBlank()) {
                listOf(GlasmioAlertButtonSpec("确定", { showUploadDialog = false }))
            } else emptyList(),
            content = { if (uploadError.isBlank()) GlasmioProgressIndicator(Modifier.fillMaxWidth()) },
        )
    }

    editingBackup?.let { backup ->
        GlasmioAlertDialog(
            onDismissRequest = { editingBackup = null },
            title = "修改备注",
            buttons = listOf(
                GlasmioAlertButtonSpec("保存", {
                    scope.launch {
                        runCatching { repository.setNote(backup.id, draftNote) }
                            .onSuccess { refresh() }
                            .onFailure { message = it.message ?: "更新备注失败"; isError = true }
                    }
                    editingBackup = null
                }),
                GlasmioAlertButtonSpec("取消", { editingBackup = null }, role = GlasmioAlertButtonRole.Cancel),
            ),
            content = {
                GlasmioAlertFieldGroup {
                    GlasmioAlertTextField(
                        value = androidx.compose.ui.text.input.TextFieldValue(draftNote),
                        onValueChange = { draftNote = it.text },
                        placeholder = "备注",
                    )
                }
            },
        )
    }

    deletingBackup?.let { backup ->
        GlasmioAlertDialog(
            onDismissRequest = { deletingBackup = null },
            title = "删除备份",
            message = "确定要删除“${backup.fileName}”吗？此操作不可撤销。",
            buttons = listOf(
                GlasmioAlertButtonSpec("删除", {
                    scope.launch {
                        runCatching { repository.deleteBackup(backup.id) }
                            .onSuccess { refresh() }
                            .onFailure { message = it.message ?: "删除失败"; isError = true }
                    }
                    deletingBackup = null
                }, role = GlasmioAlertButtonRole.Destructive),
                GlasmioAlertButtonSpec("取消", { deletingBackup = null }, role = GlasmioAlertButtonRole.Cancel),
            ),
        )
    }
}

private fun resolveDisplayName(context: Context, uri: Uri): String {
    val column = OpenableColumns.DISPLAY_NAME
    val queried = context.contentResolver.query(uri, arrayOf(column), null, null, null)?.use { cursor ->
        val index = cursor.getColumnIndex(column)
        if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
    }
    if (!queried.isNullOrBlank()) return queried.substringAfterLast('/').substringAfterLast('\\')
    return uri.lastPathSegment?.substringAfterLast(':').orEmpty()
}

