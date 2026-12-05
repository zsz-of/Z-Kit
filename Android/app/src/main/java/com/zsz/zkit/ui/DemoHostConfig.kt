package com.zsz.zkit.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.zsz.zkit.core.AboutConfig
import com.zsz.zkit.core.AboutIcon
import com.zsz.zkit.core.AboutIconShape
import com.zsz.zkit.core.AboutLink
import com.zsz.zkit.core.UpdateSource

/** 宿主 Demo 配置：作者、仓库、图标与更新源全部由软件传入，组件不内置。 */
object DemoHostConfig {
    const val APP_NAME = "ZKit"
    const val AUTHOR = "zsz"
    const val VERSION = "0.1.0"
    const val GITHUB_URL = "https://github.com/zsz-of/ZKit"

    val updateSource = UpdateSource(owner = "zsz-of", repo = "ZKit")

    /** 生成示例双色图标（宿主可替换为自己的图片资源）。 */
    private fun makeIcon(background: Int, foreground: Int): Bitmap {
        val size = 192
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = background
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
        paint.color = foreground
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 14f
        canvas.drawRect(RectF(40f, 40f, size - 40f, size - 40f), paint)
        return bitmap
    }

    fun aboutConfig(): AboutConfig = AboutConfig(
        appName = APP_NAME,
        author = AUTHOR,
        version = VERSION,
        githubUrl = GITHUB_URL,
        description = "以 Rust 为核心真源的跨平台组件示例。",
        links = listOf(AboutLink("Releases", "$GITHUB_URL/releases")),
        icon = AboutIcon(
            shape = AboutIconShape.ROUNDED_SQUARE,
            light = makeIcon(Color.parseColor("#6750A4"), Color.WHITE),
            dark = makeIcon(Color.parseColor("#D0BCFF"), Color.parseColor("#381E72")),
        ),
    )
}
