package com.zsz.zkit.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.zsz.zkit.core.ZKitRepository

/** 设置页：账户、关于、赞助、检查更新（MD3，对应设计稿）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    repository: ZKitRepository,
    onLogin: () -> Unit,
    onAbout: () -> Unit,
    onSponsor: () -> Unit,
    onUpdate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var user by remember { mutableStateOf(repository.currentUser()) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var logoutMessage by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { user = repository.currentUser() }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    ) {
        TopAppBar(title = { Text("设置") })
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ListItem(
                headlineContent = { Text(user?.name ?: user?.login ?: "未登录") },
                supportingContent = { Text(if (user != null) "@${user!!.login}" else "登录以备份与同步设置") },
                leadingContent = { Icon(Icons.Filled.AccountCircle, contentDescription = null) },
                modifier = Modifier.clickable { if (user != null) showAccountDialog = true else onLogin() },
            )
            ListItem(
                headlineContent = { Text("检查更新") },
                supportingContent = { Text("发现新版本可下载安装") },
                leadingContent = { Icon(Icons.Filled.SystemUpdate, contentDescription = null) },
                modifier = Modifier.clickable { onUpdate() },
            )
            ListItem(
                headlineContent = { Text("关于 Z-Kit") },
                supportingContent = { Text("版本、开发者与相关链接") },
                leadingContent = { Icon(Icons.Filled.Info, contentDescription = null) },
                modifier = Modifier.clickable { onAbout() },
            )
            ListItem(
                headlineContent = { Text("赞助支持") },
                supportingContent = { Text("自愿支持开发者") },
                leadingContent = { Icon(Icons.Filled.Favorite, contentDescription = null) },
                modifier = Modifier.clickable { onSponsor() },
            )
            if (logoutMessage.isNotBlank()) {
                StatusText(text = logoutMessage, isError = false,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }
    }

    if (showAccountDialog && user != null) {
        AlertDialog(
            onDismissRequest = { showAccountDialog = false },
            title = { Text("账户") },
            text = { Text("当前登录：${user!!.login}\n\n退出登录将清除本地凭据。") },
            confirmButton = {
                TextButton(onClick = {
                    repository.logout(); user = null; showAccountDialog = false
                    logoutMessage = "已退出登录"
                }) { Text("退出登录") }
            },
            dismissButton = { TextButton(onClick = { showAccountDialog = false }) { Text("取消") } },
        )
    }
}

