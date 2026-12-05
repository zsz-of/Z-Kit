package com.zsz.zkit.ui

import android.content.Context
import android.graphics.BitmapFactory
import com.zsz.zkit.core.AboutConfig
import com.zsz.zkit.core.AboutIcon
import com.zsz.zkit.core.AboutIconShape
import com.zsz.zkit.core.AboutLink
import com.zsz.zkit.core.UpdateSource
import com.zsz.zkit.demo.R

/** 宿主 Demo 配置：作者、仓库、图标与更新源全部由软件传入，组件不内置。 */
object DemoHostConfig {
    const val APP_NAME = "ZKit"
    const val AUTHOR = "zsz"
    const val VERSION = "0.1.0"
    const val GITHUB_URL = "https://github.com/zsz-of/ZKit"

    val updateSource = UpdateSource(owner = "zsz-of", repo = "ZKit")

    /** 使用 1024×1024 高分辨率深浅色图标（不是应用启动图标）。 */
    fun aboutConfig(context: Context): AboutConfig = AboutConfig(
        appName = APP_NAME,
        author = AUTHOR,
        version = VERSION,
        githubUrl = GITHUB_URL,
        description = "以 Rust 为核心真源的跨平台组件示例。",
        links = listOf(AboutLink("Releases", "$GITHUB_URL/releases")),
        icon = AboutIcon(
            shape = AboutIconShape.ROUNDED_SQUARE,
            light = BitmapFactory.decodeResource(context.resources, R.drawable.about_icon_light),
            dark = BitmapFactory.decodeResource(context.resources, R.drawable.about_icon_dark),
        ),
    )
}
