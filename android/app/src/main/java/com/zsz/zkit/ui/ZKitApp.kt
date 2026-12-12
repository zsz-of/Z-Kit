package com.zsz.zkit.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl
import com.zsz.zkit.core.ZKitRepository

private val tabs = listOf(0 to "备份", 1 to "设置")

/**
 * Glasmio 液态玻璃外壳：GlasmioBackdropHost 录制纯色背景，overlayContent 画玻璃。
 * 顶部用 GlasmioSegmentedControl 切页（状态提升：传值 + 回调）。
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
            Column(
                Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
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
