package com.zsz.zkit.ui

import android.content.Context
import android.graphics.BitmapFactory
import com.zsz.zkit.core.AboutConfig
import com.zsz.zkit.core.AboutIcon
import com.zsz.zkit.core.AboutIconShape
import com.zsz.zkit.core.AboutLink
import com.zsz.zkit.core.HostConfig
import com.zsz.zkit.core.UpdateSource
import com.zsz.zkit.demo.R

/** 宿主 Demo 配置：来自 assets/host-config.json（不入库），组件不内置任何账户信息。 */
object DemoHostConfig {
    const val APP_NAME = "Z-Kit"
    const val VERSION = "0.1.0"

    fun host(context: Context): HostConfig = HostConfig.get(context)
    fun updateSource(context: Context): UpdateSource {
        val h = host(context)
        return UpdateSource(h.updateOwner, h.updateRepo)
    }

    fun aboutConfig(context: Context): AboutConfig {
        val h = host(context)
        return AboutConfig(
            appName = APP_NAME,
            author = h.author,
            version = VERSION,
            githubUrl = h.githubUrl,
            description = "以 Rust 为核心真源的跨平台组件示例。",
            links = listOf(AboutLink("Releases", "${h.githubUrl}/releases")),
            icon = AboutIcon(
                shape = AboutIconShape.ROUNDED_SQUARE,
                light = BitmapFactory.decodeResource(context.resources, R.drawable.about_icon_light),
                dark = BitmapFactory.decodeResource(context.resources, R.drawable.about_icon_dark),
            ),
        )
    }
}
