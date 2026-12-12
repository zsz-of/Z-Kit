package com.zsz.zkit.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF

/** 关于页图标外框形状：由宿主配置。 */
enum class AboutIconShape { CIRCLE, ROUNDED_SQUARE, NONE }

/** 关于页图标：深浅色各一张位图，由宿主提供。 */
data class AboutIcon(
    val shape: AboutIconShape,
    val light: Bitmap,
    val dark: Bitmap,
)

/** 关于页链接条目。 */
data class AboutLink(val label: String, val url: String)

/** 关于页配置：全部由宿主传入，组件不内置任何作者或仓库信息。 */
data class AboutConfig(
    val appName: String,
    val author: String,
    val version: String,
    val githubUrl: String,
    val description: String,
    val links: List<AboutLink> = emptyList(),
    val icon: AboutIcon? = null,
)

/** 宿主传入的更新源配置（owner/repo 由软件决定，不在组件里硬编码）。 */
data class UpdateSource(val owner: String, val repo: String)
