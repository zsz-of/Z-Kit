package com.zsz.zkit.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.ui.unit.dp
import com.zsz.zkit.core.ZKitRepository
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun BackupScreen(repository: ZKitRepository, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val backups = remember { mutableStateListOf<ZKitRepository.Backup>() }
    var note by remember { mutableStateOf("") }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedName by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        selectedUri = uri
        selectedName = uri?.lastPathSegment ?: ""
    }

    fun refresh() {
        scope.launch {
            runCatching { repository.listBackups() }
                .onSuccess { list ->
                    backups.clear()
                    backups.addAll(list)
                }
                .onFailure { message = it.message ?: "加载备份失败" }
        }
    }

    Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
        Text("数据备份", style = MaterialTheme.typography.headlineMedium)
        Text("备份上传到当前账户的私有仓库", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(16.dp))

        OutlinedButton(onClick = { pickFile.launch("*/*") }, modifier = Modifier.fillMaxWidth()) {
            Text(selectedName.ifBlank { "选择 .zip 或 .json 备份文件" })
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("备注（可选）") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                val uri = selectedUri
                if (uri == null) {
                    message = "请先选择文件"
                    return@Button
                }
                scope.launch {
                    message = "正在上传…"
                    runCatching {
                        val file = repository.copyToCache(uri, selectedName)
                        repository.uploadBackup(file, note)
                    }.onSuccess {
                        message = "上传成功"
                        note = ""
                        selectedUri = null
                        selectedName = ""
                        refresh()
                    }.onFailure { message = it.message ?: "上传失败" }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = selectedUri != null,
        ) { Text("上传备份") }

        Spacer(Modifier.height(8.dp))
        Row {
            TextButton(onClick = { refresh() }) { Text("刷新列表") }
        }
        if (message.isNotBlank()) {
            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(backups, key = { it.id }) { backup ->
                BackupItem(
                    backup = backup,
                    onNote = { newNote ->
                        scope.launch {
                            runCatching { repository.setNote(backup.id, newNote) }
                                .onSuccess { refresh() }
                                .onFailure { message = it.message ?: "更新备注失败" }
                        }
                    },
                    onRestore = {
                        scope.launch {
                            message = "正在下载并校验…"
                            runCatching {
                                val destination = File(repository.downloadDir(), "${backup.id}_${backup.fileName}")
                                repository.downloadBackup(backup.id, destination)
                                if (backup.format == "zip") {
                                    val target = File(destination.parentFile, "restored_${backup.id}")
                                    repository.restoreZip(destination, target)
                                    "已恢复到 ${target.absolutePath}"
                                } else {
                                    "已下载到 ${destination.absolutePath}"
                                }
                            }.onSuccess { message = it }
                                .onFailure { message = it.message ?: "恢复失败" }
                        }
                    },
                    onDelete = {
                        scope.launch {
                            runCatching { repository.deleteBackup(backup.id) }
                                .onSuccess { refresh() }
                                .onFailure { message = it.message ?: "删除失败" }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun BackupItem(
    backup: ZKitRepository.Backup,
    onNote: (String) -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(backup.note) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(backup.fileName, style = MaterialTheme.typography.titleMedium)
            Text("${backup.format.uppercase()} · ${backup.size} 字节 · ${backup.createdAt}")
            if (editing) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("备注") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Row {
                    TextButton(onClick = {
                        onNote(draft)
                        editing = false
                    }) { Text("保存") }
                    TextButton(onClick = { editing = false }) { Text("取消") }
                }
            } else {
                Text("备注：${backup.note.ifBlank { "无" }}")
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { editing = true }) { Text("改备注") }
                    TextButton(onClick = onRestore) { Text("恢复") }
                    TextButton(onClick = onDelete) { Text("删除") }
                }
            }
        }
    }
}
