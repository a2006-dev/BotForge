package com.ajx.botforge.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.ajx.botforge.ui.text.Txt

object SecretStore {

    enum class StorageMode { KEYSTORE, PLAINTEXT }

    private const val PLAIN_FILE = "botforge_secrets"
    private const val ENC_FILE = "botforge_secrets_enc"

    private const val BOT_PREFIX = "bot_secret_"
    private const val MODEL_PREFIX = "model_key_"
    private const val POOL_PREFIX = "pool_key_"

    const val PLACEHOLDER = "\u0000ENC\u0000"

    private var enc: SharedPreferences? = null
    private var plain: SharedPreferences? = null
    private var ready = false

    @Volatile
    private var mode = StorageMode.PLAINTEXT

    data class PutFailure(val key: String, val label: String, val reason: String)

    @Volatile
    private var putFailure: PutFailure? = null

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

    fun lastPutFailure(): PutFailure? = putFailure

    private fun kindOf(key: String): String = when {
        key.startsWith(BOT_PREFIX) -> Txt.SET_SECRET_STORE_KIND_BOT
        key.startsWith(MODEL_PREFIX) -> Txt.SET_SECRET_STORE_KIND_MODEL
        key.startsWith(POOL_PREFIX) -> Txt.SET_SECRET_STORE_KIND_POOL
        else -> Txt.SET_SECRET_STORE_KIND_OTHER
    }

    private fun failPut(key: String, reason: String) {
        putFailure = PutFailure(key = key, label = kindOf(key), reason = reason)
        Logger.e("Secret", "密钥写入被拒绝: " + key + " 原因: " + reason)
    }

    private fun clearPutFailure(key: String) {
        val current = putFailure
        if (current != null && current.key == key) putFailure = null
    }

    fun put(key: String, value: String): Boolean {
        if (value.isEmpty()) {
            remove(key)
            clearPutFailure(key)
            return true
        }
        val sp = enc
        if (sp == null) {
            failPut(key, Txt.SET_SECRET_STORE_PUT_REASON_NO_STORE)
            return false
        }
        try {
            if (!sp.edit().putString(key, value).commit()) {
                failPut(key, Txt.SET_SECRET_STORE_PUT_REASON_COMMIT)
                return false
            }
        } catch (e: Exception) {
            failPut(key, e.javaClass.simpleName + " " + (e.message ?: ""))
            return false
        }
        clearPutFailure(key)
        return true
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

    const val TTS_KEY = "tts_cloud_key"

    const val TTS_COOKIE = "tts_cloud_cookie"

    fun ttsAccountKey(accountId: String) = "tts_acct_key_" + accountId

    fun ttsAccountCookie(accountId: String) = "tts_acct_cookie_" + accountId

    fun botKey(botId: String) = BOT_PREFIX + botId
    fun modelKey(modelId: String) = MODEL_PREFIX + modelId

    fun poolKey(modelId: String, entryId: String) = POOL_PREFIX + modelId + "_" + entryId
}
