package com.zsz.zkit.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zsz.zkit.core.QrBitmap
import com.zsz.zkit.core.SponsorConfig
import com.zsz.zkit.core.SponsorMethod
import com.zsz.zkit.core.ZKitRepository
import kotlinx.coroutines.launch

private enum class SponsorStage { DISCLAIMER, METHOD }

/**
 * 赞助弹窗（MD3）：声明 → 方式选择 → 二维码 → 保存 / 直达。
 * 链接、说明、直达地址全部来自宿主传入的 [config]，组件不内置任何收款信息。
 */
@Composable
fun SponsorDialog(
    config: SponsorConfig,
    repository: ZKitRepository,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var stage by remember { mutableStateOf(SponsorStage.DISCLAIMER) }
    var method by remember { mutableStateOf(config.methods.first()) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var error by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    var resetJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    LaunchedEffect(method) {
        runCatching { repository.qrGenerate(method.link) }
            .onSuccess { matrix ->
                bitmap = QrBitmap.fromMatrix(matrix)
                error = ""
                saved = false
            }
            .onFailure { error = it.message ?: "二维码生成失败" }
    }

    if (stage == SponsorStage.DISCLAIMER) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("赞助支持") },
            text = {
                Text(config.disclaimer, style = MaterialTheme.typography.bodyMedium)
            },
            confirmButton = {
                TextButton(onClick = { stage = SponsorStage.METHOD }) { Text("我已阅读，继续") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择赞助方式") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(MdSpacing.sm),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    config.methods.forEach { item ->
                        FilterChip(
                            selected = item == method,
                            onClick = { method = item },
                            label = { Text(item.label) },
                            modifier = Modifier.padding(horizontal = MdSpacing.xs),
                        )
                    }
                }

                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(216.dp),
                ) {
                    val qr = bitmap
                    if (qr != null) {
                        Image(
                            bitmap = qr.asImageBitmap(),
                            contentDescription = "赞助二维码",
                            modifier = Modifier.size(200.dp).padding(8.dp),
                        )
                    } else {
                        Text(
                            error.ifBlank { "正在生成二维码…" },
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }

                if (method.hint.isNotBlank()) {
                    Text(
                        method.hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(MdSpacing.sm)) {
                    FilledTonalButton(onClick = {
                        val qr = bitmap
                        if (qr == null) {
                            Toast.makeText(context, "二维码尚未生成", Toast.LENGTH_SHORT).show()
                        } else {
                            val ok = QrBitmap.saveToGallery(context, qr, "zkit_${method.label}")
                            if (ok) {
                                saved = true
                                resetJob?.cancel()
                                resetJob = scope.launch {
                                    kotlinx.coroutines.delay(2500)
                                    saved = false
                                }
                            } else {
                                Toast.makeText(context, "保存失败", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }) {
                        if (saved) SaveCheckMark() else Text("保存二维码")
                    }

                    val direct = method.directUrl
                    if (!direct.isNullOrBlank()) {
                        Button(onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(direct))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }.onFailure {
                                Toast.makeText(context, "无法打开：${it.message}", Toast.LENGTH_SHORT).show()
                            }
                        }) { Text("直接打开") }
                    }
                }
                Spacer(Modifier.height(MdSpacing.xs))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

/** 保存成功的对勾动画：按进度逐步描出勾形路径（照搬 ZLC 的实现）。 */
@Composable
private fun SaveCheckMark() {
    val progress = remember { Animatable(0f) }
    val color = MaterialTheme.colorScheme.primary
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis = 320, easing = FastOutSlowInEasing))
    }
    Canvas(Modifier.size(width = 22.dp, height = 24.dp)) {
        val path = Path().apply {
            moveTo(size.width * 0.12f, size.height * 0.54f)
            lineTo(size.width * 0.40f, size.height * 0.80f)
            lineTo(size.width * 0.88f, size.height * 0.22f)
        }
        val measure = PathMeasure().apply { setPath(path, false) }
        val partial = Path()
        measure.getSegment(0f, measure.length * progress.value, partial, true)
        drawPath(
            path = partial,
            color = color,
            style = Stroke(
                width = 2.4.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

/** 宿主 Demo 配置示例：链接由软件传入，组件本身不硬编码。 */
fun demoSponsorConfig(wechatLink: String, alipayLink: String) = SponsorConfig(
    methods = listOf(
        SponsorMethod(label = "微信", link = wechatLink, hint = "微信扫一扫，或长按识别二维码"),
        SponsorMethod(
            label = "支付宝",
            link = alipayLink,
            directUrl = com.zsz.zkit.core.SponsorLinks.alipayDirectUrl(alipayLink),
            hint = "支付宝扫一扫，也可点「直接打开」唤起支付宝",
        ),
    ),
    disclaimer = "感谢你的支持。\n\n" +
        "1. 赞助完全自愿，属于对开发者的无偿支持，不构成商品、服务或会员购买。\n" +
        "2. 赞助款项一经支付不予退还。\n" +
        "3. 不得以软件后续出现问题、功能缺失或兼容性变化为由要求退款。\n" +
        "4. 本软件按「现状」提供，不提供任何明示或默示担保。\n\n" +
        "继续即表示你已理解并同意以上内容。",
)
