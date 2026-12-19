package com.zsz.zkit.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/** 品牌种子色（蓝）：无动态取色时用它生成 MD3 配色。 */
private val Seed = Color(0xFF3B6EA5)

private val LightColors = lightColorScheme(
    primary = Seed,
    secondary = Color(0xFF565E71),
    tertiary = Color(0xFF6B5B7B),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFAAC7FF),
    secondary = Color(0xFFBFC5DA),
    tertiary = Color(0xFFD0BEE0),
)

/**
 * Material 3 主题：Android 12+ 用系统动态取色，其余用品牌蓝；深浅色随系统。
 * Shape 用 material3 默认圆角，Typography 用默认 type scale（设计稿的 Roboto/Expressive）。
 */
@Composable
fun ZKitTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkColors
        else -> LightColors
    }

    // 系统状态栏/导航栏图标颜色跟随深浅色，避免 Compose 深色而系统栏浅色图标的不一致。
    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(dark) {
            val window = (view.context as android.app.Activity).window
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
            onDispose { }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(),
        shapes = Shapes(),
        content = content,
    )
}
