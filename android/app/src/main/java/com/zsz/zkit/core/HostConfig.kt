package com.zsz.zkit.core

import android.content.Context
import org.json.JSONObject

/** 宿主私有配置：从 assets/host-config.json 读取（文件不入库，只提交 example 模板）。 */
class HostConfig private constructor(
    val clientId: String,
    val updateOwner: String,
    val updateRepo: String,
    val author: String,
    val githubUrl: String,
    val wechatLink: String,
    val alipayLink: String,
) {
    companion object {
        @Volatile
        private var instance: HostConfig? = null

        fun get(context: Context): HostConfig = instance ?: synchronized(this) {
            instance ?: load(context).also { instance = it }
        }

        private fun load(context: Context): HostConfig = try {
            val text = context.assets.open("host-config.json").bufferedReader().use { it.readText() }
            val json = JSONObject(text)
            // 宿主配置与桌面端共用同一套 PascalCase 键名（ClientId/Author/...），
            // 同时兼容 camelCase 以便二次开发者按 Kotlin 习惯填写。
            fun pick(pascal: String, camel: String, fallback: String = "") =
                json.optString(pascal, json.optString(camel, fallback))
            HostConfig(
                pick("ClientId", "clientId"),
                pick("UpdateOwner", "updateOwner"),
                pick("UpdateRepo", "updateRepo"),
                pick("Author", "author", "YOUR_NAME"),
                pick("GitHubUrl", "githubUrl", "https://github.com/YOUR_OWNER/YOUR_REPO"),
                pick("WechatLink", "wechatLink"),
                pick("AlipayLink", "alipayLink"),
            )
        } catch (_: Exception) {
            HostConfig("", "", "", "YOUR_NAME", "https://github.com/YOUR_OWNER/YOUR_REPO", "", "")
        }
    }
}
