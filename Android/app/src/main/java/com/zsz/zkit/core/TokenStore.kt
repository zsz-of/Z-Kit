package com.zsz.zkit.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

/**
 * 访问令牌使用 AndroidKeyStore 中的 AES-GCM 密钥加密后保存，
 * 密钥材料永不离开安全硬件，不依赖已弃用的 security-crypto 库。
 */
class TokenStore(context: Context) {
    private val preferences = context.getSharedPreferences("zkit_secure", Context.MODE_PRIVATE)
    private val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    private fun secretKey(): java.security.Key {
        (keyStore.getKey(KEY_ALIAS, null) as? java.security.Key)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private fun cipher(mode: Int, iv: ByteArray? = null): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            if (mode == Cipher.ENCRYPT_MODE) {
                init(Cipher.ENCRYPT_MODE, secretKey())
            } else {
                init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
            }
        }

    private fun encrypt(value: String): String {
        val cipher = cipher(Cipher.ENCRYPT_MODE)
        val payload = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return listOf(cipher.iv, payload).joinToString("|") { Base64.getEncoder().encodeToString(it) }
    }

    private fun decrypt(value: String): String? = runCatching {
        val parts = value.split("|")
        if (parts.size != 2) return null
        val iv = Base64.getDecoder().decode(parts[0])
        val payload = Base64.getDecoder().decode(parts[1])
        String(cipher(Cipher.DECRYPT_MODE, iv).doFinal(payload), Charsets.UTF_8)
    }.getOrNull()

    private fun get(key: String): String? = preferences.getString(key, null)?.let { decrypt(it) }
    private fun put(key: String, value: String?) {
        preferences.edit().apply {
            if (value == null) remove(key) else putString(key, encrypt(value))
            apply()
        }
    }

    var token: String?
        get() = get(KEY_TOKEN)
        set(value) = put(KEY_TOKEN, value)

    var account: String?
        get() = get(KEY_ACCOUNT)
        set(value) = put(KEY_ACCOUNT, value)

    var avatar: String?
        get() = get(KEY_AVATAR)
        set(value) = put(KEY_AVATAR, value)

    var clientId: String?
        get() = get(KEY_CLIENT_ID)
        set(value) = put(KEY_CLIENT_ID, value)

    /** 退出登录只清凭据，保留用户配置的 Client ID。 */
    fun clear() {
        put(KEY_TOKEN, null)
        put(KEY_ACCOUNT, null)
        put(KEY_AVATAR, null)
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "zkit_token_key"
        const val KEY_TOKEN = "github_token"
        const val KEY_ACCOUNT = "account"
        const val KEY_AVATAR = "avatar"
        const val KEY_CLIENT_ID = "client_id"
    }
}
