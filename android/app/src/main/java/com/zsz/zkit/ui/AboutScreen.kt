package com.zsz.zkit.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.zsz.zkit.core.AboutIconShape
import com.zsz.zkit.core.ZKitRepository

/** 关于页（MD3，对应设计稿）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    repository: ZKitRepository,
    onBack: () -> Unit,
    onUpdate: () -> Unit,
) {
    val context = LocalContext.current
    val config = remember { DemoHostConfig.aboutConfig(context) }
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val iconBitmap = config.icon?.let { if (dark) it.dark else it.light }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopAppBar(
            title = { Text("关于") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
            },
        )
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    iconBitmap?.let { bmp ->
                        val shape = when (config.icon?.shape) {
                            AboutIconShape.CIRCLE -> androidx.compose.foundation.shape.CircleShape
                            AboutIconShape.ROUNDED_SQUARE -> RoundedCornerShape(16.dp)
                            else -> null
                        }
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "${config.appName} 图标",
                            modifier = Modifier.size(88.dp)
                                .then(if (shape != null) Modifier.clip(shape) else Modifier),
                        )
                    }
                    Text(config.appName, style = MaterialTheme.typography.titleLarge)
                    Text("版本 ${config.version}", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(config.description, style = MaterialTheme.typography.bodyMedium)
                }
            }

            Text("链接与更新", style = MaterialTheme.typography.titleLarge)

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    config.links.forEach { link ->
                        ListItem(
                            headlineContent = { Text(link.label) },
                            supportingContent = { Text(link.url) },
                            leadingContent = { Icon(Icons.Filled.Link, contentDescription = null) },
                            modifier = Modifier.clickable { openUrl(context, link.url) },
                        )
                    }
                    ListItem(
                        headlineContent = { Text("检查更新") },
                        supportingContent = { Text("查看最新版本说明") },
                        leadingContent = { Icon(Icons.Filled.SystemUpdate, contentDescription = null) },
                        modifier = Modifier.clickable { onUpdate() },
                    )
                }
            }

            Button(onClick = onUpdate, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.SystemUpdate, contentDescription = null)
                Text(" 检查更新")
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


