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
            parse(raw)
        }

    /** 状态查询专用：不把 error 字段当异常。
     *  backup_upload_status 的 error 表示后台上传任务的失败原因，必须由 UI 作为状态展示，
     *  若走 parse() 会被当成查询异常抛出，真实原因被掩盖成“查询上传状态失败”。 */
    suspend fun callRaw(operation: String, payload: JSONObject = JSONObject()): JSONObject =
        withContext(Dispatchers.IO) {
            JSONObject(nativeCall(operation, payload.toString()))
        }

    fun callBlocking(operation: String, payload: JSONObject = JSONObject()): JSONObject =
        parse(nativeCall(operation, payload.toString()))

    /** 普通接口：error 非空即视为调用失败。 */
    private fun parse(raw: String): JSONObject {
        val result = JSONObject(raw)
        val message = result.optString("error")
        if (message.isNotEmpty()) throw ZKitException(message)
        return result
    }
}

class ZKitException(message: String) : Exception(message)
