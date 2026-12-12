package com.zsz.zkit.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioCard
import io.github.neoruaa.glasmio.ui.GlasmioListRow

/** 页面引导语：Glasmio footnote 语义色。 */
@Composable
fun SectionCaption(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = IosTypography.footnote,
        color = LocalGlassColors.current.secondaryContent,
        modifier = modifier,
    )
}

/** 通用信息卡片：Glasmio 玻璃卡片（圆角来自 GlasmioTheme）。 */
@Composable
fun SurfaceCard(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    GlasmioCard(modifier = modifier) { content() }
}

/** Glasmio ListRow：键值对展示，52dp 行高（设计基线）。 */
@Composable
fun InfoRow(label: String, value: String, modifier: Modifier = Modifier) {
    GlasmioListRow(
        title = value,
        subtitle = label,
        showTopSeparator = false,
        modifier = modifier,
    )
}

/** 状态提示：淡入淡出 + Glasmio 语义色。 */
@Composable
fun StatusText(text: String, isError: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(visible = text.isNotBlank(), enter = fadeIn(), exit = fadeOut()) {
        Text(
            text = text,
            style = IosTypography.footnote,
            color = if (isError) LocalGlassColors.current.destructive
                    else LocalGlassColors.current.secondaryContent,
            modifier = modifier,
        )
    }
}

/** Glasmio 按钮：触摸目标由组件按 Medium(34dp)/Large(50dp) 规范保证。 */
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
        size = GlasmioButtonSize.Large,
        modifier = modifier.heightIn(min = 44.dp),
    ) { Text(text, style = IosTypography.body) }
}
