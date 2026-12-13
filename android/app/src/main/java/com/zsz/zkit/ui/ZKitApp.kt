package com.zsz.zkit.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl
import io.github.neoruaa.glasmio.ui.GlasmioTopBar
import com.zsz.zkit.core.ZKitRepository

private val tabs = listOf(0 to "备份", 1 to "设置")

/**
 * Glasmio 液态玻璃外壳：GlasmioBackdropHost 的双槽结构——
 * sampledContent 用主题语义色做柔和渐变（让玻璃产生可见折射与高光），
 * overlayContent 画导航玻璃与不透明内容页。
 */
@Composable
fun ZKitApp(repository: ZKitRepository) {
    ZKitTheme {
        var tab by remember { mutableIntStateOf(0) }
        val colors = GlasmioTheme.colors
        GlasmioBackdropHost(
            modifier = Modifier.fillMaxSize(),
            sampledContent = {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            listOf(colors.groupedBackground, colors.container, colors.groupedBackground)
                        )
                    ),
                    contentAlignment = Alignment.Center,
                ) {}
            },
            overlayContent = {
                Column(Modifier.fillMaxSize()) {
                    GlasmioTopBar(title = "Z-Kit")
                    GlasmioSegmentedControl(
                        items = tabs,
                        selected = tab,
                        onSelected = { tab = it },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Crossfade(
                        targetState = tab,
                        animationSpec = spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMedium),
                        label = "zkit-tab-crossfade",
                    ) { target ->
                        when (target) {
                            0 -> BackupScreen(repository, Modifier.fillMaxWidth().weight(1f))
                            else -> SettingsScreen(repository, Modifier.fillMaxWidth().weight(1f))
                        }
                    }
                }
            },
        )
    }
}


