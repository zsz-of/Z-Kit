package com.zsz.zkit.core

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 业务门面：把 rust 核心的 JSON 协议包装成 Kotlin 模型。
 * 登录用户与仓库名自动推导，Demo 只需配置 OAuth Client ID。
 */
class ZKitRepository(private val context: Context) {
    private val store = TokenStore(context)

    companion object {
        const val APP_ID = "zkit-demo"
    /** Client ID 由宿主在 assets/host-config.json 填入，源码中不再内置。 */
    }

    data class User(val login: String, val name: String?, val avatarUrl: String)
    data class DeviceAuth(val deviceCode: String, val userCode: String, val uri: String, val interval: Long, val expiresIn: Long)
    enum class AuthState { PENDING, AUTHORIZED, EXPIRED, DENIED, FAILED }
    data class AuthResult(val state: AuthState, val token: String? = null)

    data class Backup(
        val id: String,
        val fileName: String,
        val size: Long,
        val createdAt: String,
        val note: String,
        val format: String,
    )

    data class Update(
        val version: String,
        val notes: String,
        val releaseUrl: String,
        val downloadUrl: String,
        val assetName: String = "",
        val lanzouUrl: String?,
        val lanzouPassword: String?,
        val assetDigest: String?,
        val installerKind: String = "apk",
    )

    data class Downloaded(val path: String, val sha256: String, val silentArgs: List<String>, val restartExecutable: String?)

    /** Client ID 由宿主在 assets/host-config.json 填入。 */
    val clientId: String
        get() = store.clientId?.takeIf { it.isNotBlank() } ?: HostConfig.get(context).clientId
    val hasClientId: Boolean get() = clientId.isNotBlank()
    val clientIdOverride: String get() = store.clientId.orEmpty()
    fun setClientId(value: String) { store.clientId = value.trim().ifBlank { null } }

    fun isLoggedIn(): Boolean = !store.token.isNullOrBlank()

    fun currentUser(): User? {
        val login = store.account ?: return null
        return User(login, null, store.avatar ?: "")
    }

    fun logout() = store.clear()

    suspend fun startLogin(): DeviceAuth {
        val result = ZKitBridge.call("login_start", JSONObject().put("client_id", clientId))
        return DeviceAuth(
            result.getString("device_code"),
            result.getString("user_code"),
            result.getString("verification_uri"),
            result.optLong("interval", 5),
            result.optLong("expires_in", 900),
        )
    }

    suspend fun pollLogin(deviceCode: String, interval: Long): AuthResult {
        delay(interval * 1000)
        val result = ZKitBridge.call(
            "login_poll",
            JSONObject()
                .put("client_id", clientId)
                .put("device_code", deviceCode)
                .put("interval", interval),
        )
        val state = when (result.optString("state")) {
            "Authorized" -> AuthState.AUTHORIZED
            "Expired" -> AuthState.EXPIRED
            "Denied" -> AuthState.DENIED
            "Pending", "SlowDown" -> AuthState.PENDING
            else -> AuthState.FAILED
        }
        val token = if (state == AuthState.AUTHORIZED) result.optString("token").takeIf { it.isNotBlank() } else null
        if (token != null) {
            store.token = token
            runCatching { fetchUser() }
        }
        return AuthResult(state, token)
    }

    suspend fun fetchUser(): User {
        val result = ZKitBridge.call("user", JSONObject().put("token", store.token.orEmpty()))
        val user = User(
            result.getString("login"),
            result.optString("name").takeIf { it.isNotBlank() },
            result.optString("avatar_url"),
        )
        store.account = user.login
        store.avatar = user.avatarUrl
        return user
    }

    private fun owner(): String = store.account ?: throw ZKitException("请先登录 GitHub")
    private fun repo(): String = "zkit-backup-${owner()}"
    private fun basePayload() = JSONObject()
        .put("token", store.token.orEmpty())
        .put("owner", owner())
        .put("repo", repo())
        .put("app_id", APP_ID)

    data class UploadStatus(
        val running: Boolean, val done: Boolean, val percent: Int,
        val stage: String, val error: String, val fileName: String,
    )

    data class QrMatrix(val width: Int, val modules: List<Int>) {
        fun isDark(x: Int, y: Int): Boolean =
            x in 0 until width && y in 0 until width && modules[y * width + x] == 1
    }

    suspend fun qrGenerate(content: String): QrMatrix {
        val r = ZKitBridge.call("qr_generate", JSONObject().put("content", content))
        val width = r.optInt("width")
        val array = r.optJSONArray("modules") ?: JSONArray()
        val modules = (0 until array.length()).map { array.optInt(it) }
        require(width > 0 && modules.size == width * width) { "二维码矩阵无效" }
        return QrMatrix(width, modules)
    }

    /** 启动后台上传，立即返回；UI 通过 queryUploadStatus 轮询进度。 */
    suspend fun startUpload(file: File, note: String) {
        val payload = basePayload().put("path", file.absolutePath).put("note", note)
        ZKitBridge.call("backup_upload_start", payload)
    }

    suspend fun queryUploadStatus(): UploadStatus {
        val r = ZKitBridge.callRaw("backup_upload_status")
        return UploadStatus(
            r.optBoolean("running"), r.optBoolean("done"), r.optInt("percent"),
            r.optString("stage"), r.optString("error"), r.optString("file_name"),
        )
    }

    suspend fun uploadBackup(file: File, note: String): Backup {
        val payload = basePayload().put("path", file.absolutePath).put("note", note)
        val result = ZKitBridge.call("backup_upload", payload)
        return result.toBackup()
    }

    suspend fun listBackups(): List<Backup> {
        val result = ZKitBridge.call("backup_list", basePayload())
        val array = result.optJSONArray("backups") ?: JSONArray()
        return (0 until array.length()).map { array.getJSONObject(it).toBackup() }
    }

    suspend fun setNote(id: String, note: String) {
        ZKitBridge.call("backup_note", basePayload().put("id", id).put("note", note))
    }

    suspend fun downloadBackup(id: String, destination: File): Backup {
        val result = ZKitBridge.call(
            "backup_download",
            basePayload().put("id", id).put("destination", destination.absolutePath),
        )
        return result.toBackup()
    }

    suspend fun deleteBackup(id: String) {
        ZKitBridge.call("backup_delete", basePayload().put("id", id))
    }

    suspend fun restoreZip(archive: File, target: File, maxBytes: Long = 512L * 1024 * 1024) {
        ZKitBridge.call(
            "restore_zip",
            JSONObject()
                .put("archive", archive.absolutePath)
                .put("target", target.absolutePath)
                .put("max_bytes", maxBytes),
        )
    }

    suspend fun checkUpdate(
        source: UpdateSource,
        platform: String = "android-arm64",
        currentVersion: String = "0.2.3",
    ): Update? {
        val payload = JSONObject()
            .put("owner", source.owner)
            .put("repo", source.repo)
            .put("platform", platform)
            .put("version", currentVersion)
        val result = ZKitBridge.call("update_check", payload)
        if (result.length() == 0 || result.optString("version").isBlank()) return null
        return Update(
            result.getString("version"),
            result.optString("notes"),
            result.optString("release_url"),
            result.optJSONObject("asset")?.optString("browser_download_url").orEmpty(),
            result.optJSONObject("asset")?.optString("name").orEmpty(),
            result.optString("lanzou_url").takeIf { it.isNotBlank() },
            result.optString("lanzou_password").takeIf { it.isNotBlank() },
            result.optJSONObject("asset")?.optString("digest").takeIf { !it.isNullOrBlank() },
            result.optString("installer_kind").ifBlank { "apk" },
        )
    }

    suspend fun downloadUpdate(
        update: Update,
        source: UpdateSource,
        destination: File,
        preferLanzou: Boolean = false,
    ): Downloaded {
        val updateJson = JSONObject()
            .put("version", update.version)
            .put("notes", update.notes)
            .put("release_url", update.releaseUrl)
            .put("asset", JSONObject()
                .put("name", update.assetName)
                .put("browser_download_url", update.downloadUrl)
                .put("digest", update.assetDigest))
            .put("install", JSONObject())
        update.lanzouUrl?.let { updateJson.put("lanzou_url", it) }
        update.lanzouPassword?.let { updateJson.put("lanzou_password", it) }

        val result = ZKitBridge.call(
            "update_download",
            JSONObject()
                .put("owner", source.owner)
                .put("repo", source.repo)
                .put("platform", "android-arm64")
                .put("destination", destination.absolutePath)
                .put("prefer_lanzou", preferLanzou)
                .put("update", updateJson),
        )
        val install = result.optJSONObject("install") ?: JSONObject()
        val args = install.optJSONArray("silent_args") ?: JSONArray()
        return Downloaded(
            result.optString("path"),
            result.optString("sha256"),
            (0 until args.length()).map { args.getString(it) },
            install.optString("restart_executable").takeIf { it.isNotBlank() },
        )
    }

    fun downloadDir(): File = File(context.cacheDir, "zkit-downloads").apply { mkdirs() }

    fun copyToCache(uri: Uri, displayName: String): File {
        val dir = File(context.cacheDir, "zkit-backups").apply { mkdirs() }
        val target = File(dir, displayName.ifBlank { "backup" })
        context.contentResolver.openInputStream(uri)!!.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        return target
    }

    private fun JSONObject.toBackup() = Backup(
        optString("id"),
        optString("file_name"),
        optLong("size"),
        optString("created_at"),
        optString("note"),
        optString("format"),
    )
}
