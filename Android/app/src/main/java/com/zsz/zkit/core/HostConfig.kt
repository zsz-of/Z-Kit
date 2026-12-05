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
            HostConfig(
                json.optString("clientId", ""),
                json.optString("updateOwner", ""),
                json.optString("updateRepo", ""),
                json.optString("author", "YOUR_NAME"),
                json.optString("githubUrl", "https://github.com/YOUR_OWNER/YOUR_REPO"),
                json.optString("wechatLink", ""),
                json.optString("alipayLink", ""),
            )
        } catch (_: Exception) {
            HostConfig("", "", "", "YOUR_NAME", "https://github.com/YOUR_OWNER/YOUR_REPO", "", "")
        }
    }
}
