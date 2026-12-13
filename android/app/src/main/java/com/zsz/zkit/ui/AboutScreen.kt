package com.zsz.zkit.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioSectionTitle
import com.zsz.zkit.core.AboutConfig
import com.zsz.zkit.core.UpdateSource
import com.zsz.zkit.core.ZKitRepository

/** 关于页：宿主图标、开发者/链接、检查更新（链接用分组列表，更新逻辑复用 AboutUpdateCard）。 */
@Composable
fun AboutScreen(
    config: AboutConfig,
    updateSource: UpdateSource,
    repository: ZKitRepository,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val iconBitmap = config.icon?.let { if (dark) it.dark else it.light }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = zkitSpacing().sm, vertical = zkitSpacing().sm),
        verticalArrangement = Arrangement.spacedBy(zkitSpacing().cardGroup),
    ) {
        Text("关于", style = IosTypography.largeTitle)

        iconBitmap?.let { bmp ->
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "${config.appName} 图标",
                modifier = Modifier.size(zkitSizes().appIcon)
                    .then(if (config.icon?.shape == com.zsz.zkit.core.AboutIconShape.CIRCLE) Modifier.clip(CircleShape) else Modifier)
                    .align(Alignment.CenterHorizontally),
            )
        }

        GlasmioSectionTitle(config.appName)
        GlasmioGroupedList {
            GlasmioListRow(title = "版本", detail = config.version, systemName = "app.badge")
            GlasmioListRow(title = "开发者", detail = config.author, systemName = "person")
            if (config.description.isNotBlank()) {
                GlasmioListRow(title = "简介", detail = config.description, systemName = "info.circle")
            }
        }

        GlasmioSectionTitle("链接")
        GlasmioGroupedList {
            config.links.forEach { link ->
                GlasmioListRow(title = link.label, systemName = "safari", onClick = { openUrl(context, link.url) })
            }
            GlasmioListRow(title = "GitHub 仓库", systemName = "safari",
                onClick = { openUrl(context, config.githubUrl) })
        }

        AboutUpdateCard(config = config, repository = repository)
    }
}

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

