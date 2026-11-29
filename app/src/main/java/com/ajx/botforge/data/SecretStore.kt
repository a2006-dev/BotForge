package com.ajx.botforge.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

object SecretStore {

    enum class StorageMode { KEYSTORE, PLAINTEXT }

    private const val PLAIN_FILE = "botforge_secrets"
    private const val ENC_FILE = "botforge_secrets_enc"

    const val PLACEHOLDER = "\u0000ENC\u0000"

    private var enc: SharedPreferences? = null
    private var plain: SharedPreferences? = null
    private var ready = false

    @Volatile
    private var mode = StorageMode.PLAINTEXT

    fun init(ctx: Context) {
        if (ready) return
        ready = true
        plain = ctx.getSharedPreferences(PLAIN_FILE, Context.MODE_PRIVATE)
        enc = try {
            val key = MasterKey.Builder(ctx)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                ctx,
                ENC_FILE,
                key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            ).also { mode = StorageMode.KEYSTORE }
        } catch (e: Exception) {
            Logger.w("Secret", "加密存储不可用，降级为明文: ${e.javaClass.simpleName} ${e.message}")
            mode = StorageMode.PLAINTEXT
            null
        }
    }

    fun hasSecureStore(): Boolean = mode == StorageMode.KEYSTORE

    fun storageMode(): StorageMode = mode

    fun put(key: String, value: String) {
        if (value.isEmpty()) {
            remove(key)
            return
        }
        val sp = enc
        if (sp != null) {
            try {
                sp.edit().putString(key, value).apply()
                return
            } catch (e: Exception) {
                Logger.w("Secret", "写入加密存储失败，落明文: ${e.message}")
                mode = StorageMode.PLAINTEXT
            }
        }
        plain?.edit()?.putString(key, value)?.apply()
    }

    fun get(key: String): String {
        enc?.let {
            try {
                it.getString(key, null)?.let { v -> return v }
            } catch (e: Exception) {
                Logger.w("Secret", "读取加密存储失败: ${e.message}")
            }
        }
        return plain?.getString(key, "") ?: ""
    }

    fun remove(key: String) {
        try {
            enc?.edit()?.remove(key)?.apply()
        } catch (_: Exception) {
        }
        plain?.edit()?.remove(key)?.apply()
    }

    fun contains(key: String): Boolean {
        enc?.let {
            try {
                if (it.contains(key)) return true
            } catch (_: Exception) {
            }
        }
        return plain?.contains(key) ?: false
    }

    fun botKey(botId: String) = "bot_secret_$botId"
    fun modelKey(modelId: String) = "model_key_$modelId"

    fun poolKey(modelId: String, entryId: String) = "pool_key_${modelId}_$entryId"
}
