package com.zsz.zkit.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 *  rust 核心的唯一入口。JNI 实现位于 Core/crates/zkit-android。
 *  所有方法返回已解析的 JSONObject，异常统一包装为 ZKitException。
 */
object ZKitBridge {
    init {
        // 加载 rust 核心 JNI 库（由 Gradle 的 copyJniLibs 任务从 Core 构建产物复制）。
        System.loadLibrary("zkit_android")
    }

    @JvmStatic
    private external fun nativeCall(operation: String, payload: String): String

    suspend fun call(operation: String, payload: JSONObject = JSONObject()): JSONObject =
        withContext(Dispatchers.IO) {
            val raw = nativeCall(operation, payload.toString())
            val result = JSONObject(raw)
            if (result.has("error")) throw ZKitException(result.getString("error"))
            result
        }

    fun callBlocking(operation: String, payload: JSONObject = JSONObject()): JSONObject {
        val result = JSONObject(nativeCall(operation, payload.toString()))
        if (result.has("error")) throw ZKitException(result.getString("error"))
        return result
    }
}

class ZKitException(message: String) : Exception(message)
