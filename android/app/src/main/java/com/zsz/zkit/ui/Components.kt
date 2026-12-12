package com.zsz.zkit.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioCard
import io.github.neoruaa.glasmio.ui.GlasmioListRow

/** 页面引导语：Glasmio footnote 语义色。 */
@Composable
fun SectionCaption(text: String, modifier: Modifier = Modifier) {
    Text(text, style = IosTypography.footnote,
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

/** 状态提示：淡入淡出 + Glasmio 语义色。 */
@Composable
fun StatusText(text: String, isError: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(visible = text.isNotBlank(), enter = fadeIn(), exit = fadeOut()) {
        Text(text, style = IosTypography.footnote,
            color = if (isError) LocalGlassColors.current.destructive
                    else LocalGlassColors.current.secondaryContent, modifier = modifier)
    }
}

/** Glasmio 按钮：尺寸由 GlasmioButtonSize 决定（28/34/50dp），不写魔法高度。 */
@Composable
fun TonalAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    GlasmioButton(
        onClick = onClick,
        enabled = enabled,
        size = GlasmioButtonSize.Medium,
        modifier = modifier,
    ) { Text(text, style = IosTypography.body) }
}
