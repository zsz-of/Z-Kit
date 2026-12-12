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
import androidx.compose.material3.Text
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
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl
import com.zsz.zkit.core.QrBitmap
import com.zsz.zkit.core.SponsorConfig
import com.zsz.zkit.core.SponsorMethod
import com.zsz.zkit.core.ZKitRepository
import kotlinx.coroutines.launch

private enum class SponsorStage { DISCLAIMER, METHOD }

/** 赞助弹窗：声明 → 方式选择 → 二维码 → 保存/直达（Glasmio 组件）。 */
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
                error = ""; saved = false
            }
            .onFailure { error = it.message ?: "二维码生成失败" }
    }

    if (stage == SponsorStage.DISCLAIMER) {
        GlasmioAlertDialog(
            onDismissRequest = onDismiss,
            title = "赞助支持",
            message = config.disclaimer,
            buttons = listOf(
                GlasmioAlertButtonSpec("我已阅读，继续", { stage = SponsorStage.METHOD }),
                GlasmioAlertButtonSpec("取消", onDismiss, role = GlasmioAlertButtonRole.Cancel),
            ),
        )
        return
    }

    GlasmioAlertDialog(
        onDismissRequest = onDismiss,
        title = "选择赞助方式",
        buttons = listOf(GlasmioAlertButtonSpec("关闭", onDismiss, role = GlasmioAlertButtonRole.Cancel)),
        content = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(MdSpacing.sm),
            ) {
                GlasmioSegmentedControl(
                    items = config.methods.map { it.label to it.label },
                    selected = method.label,
                    onSelected = { label -> config.methods.firstOrNull { it.label == label }?.let { method = it } },
                    modifier = Modifier.fillMaxWidth(),
                )

                bitmap?.let { qr ->
                    Image(
                        bitmap = qr.asImageBitmap(),
                        contentDescription = "赞助二维码",
                        modifier = Modifier.size(200.dp).clip(RoundedCornerShape(12.dp)),
                    )
                }
                if (error.isNotBlank()) {
                    Text(error, style = IosTypography.footnote, color = LocalGlassColors.current.destructive)
                }

                if (method.hint.isNotBlank()) {
                    Text(method.hint, style = IosTypography.footnote,
                        color = LocalGlassColors.current.secondaryContent, textAlign = TextAlign.Center)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(MdSpacing.sm)) {
                    TonalAction(text = if (saved) "" else "保存二维码", onClick = {
                        val qr = bitmap
                        if (qr == null) {
                            Toast.makeText(context, "二维码尚未生成", Toast.LENGTH_SHORT).show()
                        } else {
                            if (QrBitmap.saveToGallery(context, qr, "zkit_${method.label}")) {
                                saved = true
                                resetJob?.cancel()
                                resetJob = scope.launch {
                                    kotlinx.coroutines.delay(2500); saved = false
                                }
                            } else {
                                Toast.makeText(context, "保存失败", Toast.LENGTH_SHORT).show()
                            }
                        }
                    })
                    method.directUrl?.let { direct ->
                        TonalAction(text = "直接打开", onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(direct))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }.onFailure { Toast.makeText(context, "无法打开：${it.message}", Toast.LENGTH_SHORT).show() }
                        })
                    }
                }
                Spacer(Modifier.height(MdSpacing.xs))
            }
        },
    )
}

/** 保存成功的对勾动画。 */
@Composable
private fun SaveCheckMark() {
    val progress = remember { Animatable(0f) }
    val color = LocalGlassColors.current.accent
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(durationMillis = 320, easing = FastOutSlowInEasing)) }
    Canvas(Modifier.size(width = 22.dp, height = 24.dp)) {
        val path = Path().apply {
            moveTo(size.width * 0.12f, size.height * 0.54f)
            lineTo(size.width * 0.40f, size.height * 0.80f)
            lineTo(size.width * 0.88f, size.height * 0.22f)
        }
        val measure = PathMeasure().apply { setPath(path, false) }
        val partial = Path()
        measure.getSegment(0f, measure.length * progress.value, partial, true)
        drawPath(path = partial, color = color, style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

fun demoSponsorConfig(wechatLink: String, alipayLink: String) = SponsorConfig(
    methods = listOf(
        SponsorMethod(label = "微信", link = wechatLink, hint = "微信扫一扫"),
        SponsorMethod(
            label = "支付宝", link = alipayLink,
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
