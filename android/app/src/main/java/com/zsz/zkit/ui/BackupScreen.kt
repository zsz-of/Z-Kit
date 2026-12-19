package com.zsz.zkit.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.zsz.zkit.core.Installer
import com.zsz.zkit.core.ZKitRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/** 备份首页：上传卡片 + 备份列表 + FAB（MD3，对应 M3E Canvas 设计）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(
    repository: ZKitRepository,
    onLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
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
    var menuFor by remember { mutableStateOf<ZKitRepository.Backup?>(null) }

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

    LaunchedEffect(Unit) {
        if (!repository.isLoggedIn()) { onLogin(); return@LaunchedEffect }
        refresh()
    }

    fun restore(backup: ZKitRepository.Backup) {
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
    }

    fun upload() {
        val uri = selectedUri ?: return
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
            if (uploadDone) { selectedUri = null; selectedName = ""; note = ""; refresh() }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Z-Kit 备份") },
                    actions = {
                        IconButton(onClick = onLogin) {
                            Icon(Icons.Filled.AccountCircle, contentDescription = "账户")
                        }
                    },
                )
            },
            floatingActionButton = {
                FloatingActionButton(onClick = { pickFile.launch("*/*") }) {
                    Icon(Icons.Filled.Add, contentDescription = "上传备份")
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Filled.CloudUpload, contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            Text("上传备份", style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                        Text("选择任意文件，上传到你的私有仓库（Rust 核心处理校验）",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer)
                        TextButton(onClick = { pickFile.launch("*/*") }) {
                            Text(selectedName.ifBlank { "选择任意文件" })
                        }
                        OutlinedTextField(
                            value = note, onValueChange = { note = it },
                            label = { Text("备注（可选）") },
                            modifier = Modifier.fillMaxWidth(), singleLine = true,
                        )
                        Button(
                            onClick = { upload() },
                            enabled = selectedUri != null,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("上传备份") }
                    }
                }

                AnimatedVisibility(visible = loading, enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                    }
                }

                Text("最近备份", style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 8.dp))

                if (backups.isEmpty() && !loading) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.FolderZip, contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("还没有备份", style = MaterialTheme.typography.titleMedium)
                        Text("上传任意文件后会出现在这里", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    backups.forEach { backup ->
                        Box {
                            ListItem(
                                headlineContent = { Text(backup.fileName) },
                                supportingContent = {
                                    Text("${backup.format.uppercase()} · ${backup.size} 字节 · ${backup.createdAt}" +
                                        if (backup.note.isNotBlank()) "\n备注：${backup.note}" else "")
                                },
                                leadingContent = {
                                    Icon(
                                        if (backup.format == "zip") Icons.Filled.FolderZip else Icons.Filled.Description,
                                        contentDescription = null,
                                    )
                                },
                                trailingContent = {
                                    IconButton(onClick = { menuFor = backup }) {
                                        Icon(Icons.Filled.MoreVert, contentDescription = "更多")
                                    }
                                },
                            )
                            DropdownMenu(
                                expanded = menuFor == backup,
                                onDismissRequest = { menuFor = null },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("改备注") },
                                    leadingIcon = { Icon(Icons.Filled.Edit, null) },
                                    onClick = {
                                        menuFor = null
                                        editingBackup = backup; draftNote = backup.note
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("恢复") },
                                    leadingIcon = { Icon(Icons.Filled.Restore, null) },
                                    onClick = { menuFor = null; restore(backup) },
                                )
                                DropdownMenuItem(
                                    text = { Text("删除") },
                                    leadingIcon = { Icon(Icons.Filled.Delete, null) },
                                    onClick = { menuFor = null; deletingBackup = backup },
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                StatusText(text = message, isError = isError)
            }
        }
    }

    if (showUploadDialog) {
        AlertDialog(
            onDismissRequest = { if (uploadDone || uploadError.isNotBlank()) showUploadDialog = false },
            title = { Text(if (uploadDone) "上传完成" else if (uploadError.isNotBlank()) "上传失败" else "正在上传备份") },
            text = {
                Column {
                    if (uploadError.isBlank()) {
                        LinearProgressIndicator(progress = { uploadPercent / 100f },
                            modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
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

private fun resolveDisplayName(context: Context, uri: Uri): String {
    val column = OpenableColumns.DISPLAY_NAME
    val queried = context.contentResolver.query(uri, arrayOf(column), null, null, null)?.use { cursor ->
        val index = cursor.getColumnIndex(column)
        if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
    }
    if (!queried.isNullOrBlank()) return queried.substringAfterLast('/').substringAfterLast('\\')
    return uri.lastPathSegment?.substringAfterLast(':').orEmpty()
}


