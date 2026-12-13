package com.zsz.zkit.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.LocalGlasmioSpacing

/** 由 GlasmioSpacing 令牌派生的应用间距（compact=8/regular=16/section=32dp）。 */
data class ZkitSpacing(
    val xxs: Dp,
    val xs: Dp,
    val sm: Dp,
    val md: Dp,
    val lg: Dp,
    val xl: Dp,
    val cardGroup: Dp,
)

@Composable
fun zkitSpacing(): ZkitSpacing {
    val s = LocalGlasmioSpacing.current
    return ZkitSpacing(
        xxs = s.compact / 2,
        xs = s.compact,
        sm = s.regular,
        md = s.regular + s.compact,
        lg = s.section,
        xl = s.section + s.regular,
        cardGroup = s.regular + s.compact / 2,
    )
}

/** 由 Glasmio 尺寸令牌派生的应用尺寸，业务代码不写裸 dp。 */
data class ZkitSizes(val appIcon: Dp, val avatar: Dp, val infoIcon: Dp, val qrCode: Dp, val sheetMaxHeight: Dp)

@Composable
fun zkitSizes(): ZkitSizes {
    val d = GlasmioTheme.dimensions
    return ZkitSizes(
        appIcon = d.controlHeight + d.iconButtonSize,
        avatar = d.bottomBarHeight - d.iconButtonSize / 2,
        infoIcon = d.iconButtonSize / 2,
        qrCode = d.bottomBarHeight * 3,
        sheetMaxHeight = d.bottomBarHeight * 7,
    )
}

/** 连续曲率圆角（GlasmioTheme.shapes），不用裸 RoundedCornerShape。 */
data class ZkitShapes(
    val card: androidx.compose.ui.graphics.Shape,
    val small: androidx.compose.ui.graphics.Shape,
)

@Composable
fun zkitShapes(): ZkitShapes = ZkitShapes(card = GlasmioTheme.shapes.medium, small = GlasmioTheme.shapes.small)

/** Glasmio 液态玻璃主题；默认外观（本地无障碍设置决定是否降级为不透明表面）。 */
@Composable
fun ZKitTheme(content: @Composable () -> Unit) {
    GlasmioTheme(
        isDark = isSystemInDarkTheme(),
        appearance = GlassAppearance(),
        content = content,
    )
}
