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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.scaffold.GlasmioProgressIndicator
import io.github.neoruaa.glasmio.ui.GlasmioAlertFieldGroup
import io.github.neoruaa.glasmio.ui.GlasmioAlertTextField
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioListSwipeAction
import io.github.neoruaa.glasmio.ui.GlasmioListSwipeActions
import io.github.neoruaa.glasmio.ui.GlasmioSectionTitle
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
    var loading by remember { mutableStateOf(true) }

    var showUploadDialog by remember { mutableStateOf(false) }
    var uploadPercent by remember { mutableStateOf(0) }
    var uploadStage by remember { mutableStateOf("") }
    var uploadError by remember { mutableStateOf("") }
    var uploadDone by remember { mutableStateOf(false) }

    var editingBackup by remember { mutableStateOf<ZKitRepository.Backup?>(null) }
    var draftNote by remember { mutableStateOf("") }
    var deletingBackup by remember { mutableStateOf<ZKitRepository.Backup?>(null) }
    var revealedRow by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        selectedUri = uri
        selectedName = uri?.let { resolveDisplayName(context, it) } ?: ""
    }

    fun refresh() {
        scope.launch {
            loading = true
            runCatching { repository.listBackups() }
                .onSuccess { list ->
                    backups.clear(); backups.addAll(list)
                    message = if (list.isEmpty()) "" else "共 ${list.size} 个备份"
                    isError = false
                }
                .onFailure { message = it.message ?: "加载备份失败"; isError = true }
            loading = false
        }
    }

    LaunchedEffect(Unit) { refresh() }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = zkitSpacing().sm, vertical = zkitSpacing().sm),
        verticalArrangement = Arrangement.spacedBy(zkitSpacing().cardGroup),
    ) {
        Text("数据备份", style = IosTypography.largeTitle)
        SectionCaption("备份上传到当前账户的私有仓库，可随时恢复")

        SurfaceCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(zkitSpacing().sm),
                verticalArrangement = Arrangement.spacedBy(zkitSpacing().sm),
            ) {
                TonalAction(
                    text = selectedName.ifBlank { "选择 .zip 或 .json 备份文件" },
                    symbol = "folder",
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
                    symbol = "arrow.up.circle.fill",
                    emphasis = GlassEmphasis.Prominent,
                    size = GlasmioButtonSize.Large,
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
                AnimatedVisibility(visible = loading, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    GlasmioProgressIndicator(Modifier.fillMaxWidth())
                }
                TonalAction(text = "刷新列表", symbol = "arrow.clockwise", modifier = Modifier.fillMaxWidth(), onClick = { refresh() })
                StatusText(text = message, isError = isError)
            }
        }

        GlasmioSectionTitle("备份列表")

        if (backups.isEmpty() && !loading) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = zkitSpacing().lg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(zkitSpacing().sm),
            ) {
                SfIcon("archivebox", contentDescription = null,
                    modifier = Modifier.padding(zkitSpacing().sm),
                    tint = LocalGlassColors.current.secondaryContent)
                Text("还没有备份", style = IosTypography.title2)
                Text("选择 .zip 或 .json 文件上传后会出现在这里", style = IosTypography.footnote,
                    color = LocalGlassColors.current.secondaryContent)
            }
        } else {
            GlasmioGroupedList {
                backups.forEach { backup ->
                    GlasmioListSwipeActions(
                        revealed = revealedRow == backup.id,
                        onRevealedChange = { revealed -> revealedRow = if (revealed) backup.id else null },
                        actions = {
                            GlasmioListSwipeAction(
                                systemName = "square.and.pencil",
                                label = "改备注",
                                containerColor = LocalGlassColors.current.accent,
                                onClick = {
                                    revealedRow = null
                                    editingBackup = backup; draftNote = backup.note
                                },
                            )
                            GlasmioListSwipeAction(
                                systemName = "trash",
                                label = "删除",
                                containerColor = LocalGlassColors.current.destructive,
                                onClick = { revealedRow = null; deletingBackup = backup },
                            )
                        },
                    ) {
                        GlasmioListRow(
                            title = backup.fileName,
                            subtitle = "${backup.format.uppercase()} · ${backup.size} 字节 · ${backup.createdAt}",
                            detail = if (backup.note.isBlank()) null else "备注：${backup.note}",
                            systemName = when (backup.format.lowercase()) {
                                "zip" -> "doc.zipper"
                                else -> "doc.text"
                            },
                            trailing = {
                                GlasmioIconButton(onClick = {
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
                                }) {
                                    SfIcon("arrow.down.circle", contentDescription = "恢复")
                                }
                            },
                        )
                    }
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





