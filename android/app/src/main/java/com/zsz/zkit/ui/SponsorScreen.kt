package com.zsz.zkit.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zsz.zkit.core.QrBitmap
import com.zsz.zkit.core.SponsorConfig
import com.zsz.zkit.core.SponsorMethod
import com.zsz.zkit.core.ZKitRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 赞助页（MD3，对应设计稿）。链接全部来自宿主配置。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SponsorScreen(repository: ZKitRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val host = DemoHostConfig.host(context)
    val config = remember {
        SponsorConfig(
            methods = listOf(
                SponsorMethod(label = "微信", link = host.wechatLink, hint = "微信扫一扫"),
                SponsorMethod(
                    label = "支付宝", link = host.alipayLink,
                    directUrl = com.zsz.zkit.core.SponsorLinks.alipayDirectUrl(host.alipayLink),
                    hint = "支付宝扫一扫，也可点「直接打开」唤起支付宝",
                ),
            ),
            disclaimer = "感谢你的支持。赞助完全自愿，属于对开发者的无偿支持，不构成商品、服务或会员购买。",
        )
    }

    var method by remember { mutableStateOf(config.methods.first()) }
    var bitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var saved by remember { mutableStateOf(false) }
    var resetJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(method) {
        runCatching { repository.qrGenerate(method.link) }
            .onSuccess { bitmap = QrBitmap.fromMatrix(it); saved = false }
            .onFailure { Toast.makeText(context, it.message ?: "二维码生成失败", Toast.LENGTH_SHORT).show() }
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopAppBar(
            title = { Text("赞助支持") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
            },
        )
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("感谢你的支持", style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.fillMaxWidth())

            bitmap?.let { qr ->
                Image(
                    bitmap = qr.asImageBitmap(),
                    contentDescription = "赞助二维码",
                    modifier = Modifier.size(200.dp),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                config.methods.forEach { m ->
                    FilterChip(
                        selected = method == m,
                        onClick = { method = m },
                        label = { Text(m.label) },
                    )
                }
            }

            if (method.hint.isNotBlank()) {
                Text(method.hint, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        val qr = bitmap
                        if (qr == null) {
                            Toast.makeText(context, "二维码尚未生成", Toast.LENGTH_SHORT).show()
                        } else if (QrBitmap.saveToGallery(context, qr, "zkit_${method.label}")) {
                            saved = true
                            resetJob?.cancel()
                            resetJob = scope.launch { delay(2500); saved = false }
                        } else {
                            Toast.makeText(context, "保存失败", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null)
                    Text(if (saved) " 已保存" else " 保存二维码")
                }
                method.directUrl?.let { direct ->
                    FilledTonalButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(direct))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }.onFailure { Toast.makeText(context, "无法打开：${it.message}", Toast.LENGTH_SHORT).show() }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.OpenInBrowser, contentDescription = null)
                        Text(" 直接打开")
                    }
                }
            }

            Text(config.disclaimer, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}
