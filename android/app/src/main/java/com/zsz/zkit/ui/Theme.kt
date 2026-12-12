package com.zsz.zkit.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.GlasmioTheme

/**
 * 遗留间距常量：映射到 GlasmioSpacing 语义（compact=8/regular=16/section=32）。
 * 新代码应直接用 LocalGlasmioSpacing.current。
 */
object MdSpacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 16.dp
    val md = 24.dp
    val lg = 32.dp
    val xl = 48.dp
}

/**
 * Glasmio 液态玻璃主题。页面底色为纯色，故 reduceTransparency=true 让玻璃
 * 走不透明分支（纯色底上采样折射会被压成黑/灰块）。
 * GlasmioTheme 内部已提供 MaterialTheme（供 Text 等基础组件使用），无需再包一层。
 */
@Composable
fun ZKitTheme(content: @Composable () -> Unit) {
    GlasmioTheme(
        isDark = isSystemInDarkTheme(),
        appearance = GlassAppearance(reduceTransparency = true),
        content = content,
    )
}
