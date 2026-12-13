package com.zsz.zkit.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl
import io.github.neoruaa.glasmio.ui.GlasmioTopBar
import com.zsz.zkit.core.ZKitRepository

private val tabs = listOf(0 to "备份", 1 to "设置")

/**
 * Glasmio 液态玻璃外壳：GlasmioBackdropHost 录制纯色背景、overlayContent 画玻璃。
 * 导航层用 GlasmioTopBar（玻璃导航材质），其中放 GlasmioSegmentedControl 切页；
 * 内容层为不透明页面（备份/设置），符合「玻璃只属于功能层」的材质层级规则。
 * 圆角/间距/字体全部来自 GlasmioTheme，不写魔法值。
 */
@Composable
fun ZKitApp(repository: ZKitRepository) {
    ZKitTheme {
        var tab by remember { mutableIntStateOf(0) }
        GlasmioBackdropHost(
            modifier = Modifier.fillMaxSize(),
            sampledColor = GlasmioTheme.colors.groupedBackground,
        ) {
            Column(Modifier.fillMaxSize()) {
                GlasmioTopBar(
                    title = "Z-Kit",
                    subtitle = if (tab == 0) "数据备份" else "设置",
                )
                GlasmioSegmentedControl(
                    items = tabs,
                    selected = tab,
                    onSelected = { tab = it },
                    modifier = Modifier.fillMaxWidth(),
                )
                when (tab) {
                    0 -> BackupScreen(repository, Modifier.fillMaxWidth().weight(1f))
                    else -> SettingsScreen(repository, Modifier.fillMaxWidth().weight(1f))
                }
            }
        }
    }
}
