package com.zsz.zkit.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioCard
import io.github.neoruaa.glasmio.ui.GlasmioListRow

/** 页面引导语：提升为 subheadline（正文级），保证玻璃背景上的可读性。 */
@Composable
fun SectionCaption(text: String, modifier: Modifier = Modifier) {
    Text(text, style = IosTypography.subheadline,
        color = LocalGlassColors.current.secondaryContent, modifier = modifier)
}

/** 通用信息卡片：GlasmioCard（圆角由 GlasmioTheme 连续曲率统一）。 */
@Composable
fun SurfaceCard(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    GlasmioCard(modifier = modifier) { content() }
}

/** Glasmio ListRow：label 为标题，value 为 detail（值槽），52dp 行高。 */
@Composable
fun InfoRow(label: String, value: String, modifier: Modifier = Modifier) {
    GlasmioListRow(title = label, detail = value, showTopSeparator = false, modifier = modifier)
}

/** 状态提示：淡入淡出 + 高度平滑展开，正文级字号，成功配 checkmark 不只靠颜色。 */
@Composable
fun StatusText(text: String, isError: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = text.isNotBlank(),
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        Row(modifier = modifier) {
            if (!isError && text.isNotBlank()) {
                SfIcon("checkmark.circle.fill", contentDescription = null,
                    modifier = Modifier.width(zkitSizes().infoIcon))
                Spacer(Modifier.width(zkitSpacing().xs))
            }
            Text(text, style = IosTypography.body,
                color = if (isError) LocalGlassColors.current.destructive
                        else LocalGlassColors.current.secondaryContent)
        }
    }
}

/**
 * Glasmio 按钮封装：支持主次强调（一组只有一个 Prominent）、破坏性动作与语义图标。
 * 尺寸由 GlasmioButtonSize 决定（28/34/50dp），不写魔法高度；文字用按钮默认样式（510 字重）。
 */
@Composable
fun TonalAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    emphasis: GlassEmphasis = GlassEmphasis.Regular,
    destructive: Boolean = false,
    size: GlasmioButtonSize = GlasmioButtonSize.Medium,
    symbol: String? = null,
) {
    GlasmioButton(
        onClick = onClick,
        enabled = enabled,
        emphasis = emphasis,
        destructive = destructive,
        size = size,
        modifier = modifier,
    ) {
        if (symbol != null) {
            SfIcon(symbol, contentDescription = null, modifier = Modifier.width(zkitSizes().infoIcon))
            Spacer(Modifier.width(zkitSpacing().xs))
        }
        Text(text)
    }
}
