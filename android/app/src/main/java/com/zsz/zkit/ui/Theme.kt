package com.zsz.zkit.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.GlasmioSpacing
import io.github.neoruaa.glasmio.core.GlasmioTheme

/**
 * 遗留间距常量：映射到 GlasmioSpacing 语义，让现有页面在迁移期继续编译。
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

private val LightColors = lightColorScheme()
private val DarkColors = darkColorScheme()

/**
 * Glasmio 液态玻璃主题。页面底色为纯色，故 reduceTransparency=true 让玻璃
 * 走不透明分支（纯色底上采样折射会被压成黑/灰块）；玻璃弹窗单独恢复通透。
 * 间距/圆角/字体/动效一律来自 GlasmioTheme/glasmioColorScheme/GlassTokens。
 */
@Composable
fun ZKitTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    GlasmioTheme(
        isDark = dark,
        appearance = GlassAppearance(reduceTransparency = true),
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            content = content,
        )
    }
}
