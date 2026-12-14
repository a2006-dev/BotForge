package com.ajx.botforge.data

import android.content.Context
import android.content.SharedPreferences
import com.ajx.botforge.ui.text.Txt
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object Config {
    const val GROUP_INTENTS = 1L shl 25

    const val GROUP_MEMBER_INTENT = 1L shl 24

    private val writeLock = Any()

    fun <T> withWriteLock(block: () -> T): T = synchronized(writeLock) { block() }

    private lateinit var sp: SharedPreferences

    private lateinit var appCtx: Context

    private const val KEY_BOTS = "bots"

    private const val KEY_PERSONAS = "personas"

    private const val KEY_MODELS = "models"

    private const val BROKEN_DIR = "broken_config"

    @Volatile
    var lastError: ConfigLoadError? = null
        private set

    private val pendingErrors = ConcurrentHashMap<String, ConfigLoadError>()

    @Volatile
    private var lastGoodBots: List<Bot> = emptyList()

    @Volatile
    private var lastGoodPersonas: List<Persona> = emptyList()

    @Volatile
    private var lastGoodModels: List<Model> = emptyList()

    fun pendingLoadErrors(): List<ConfigLoadError> = pendingErrors.values.toList()

    fun clearLastError() {
        pendingErrors.clear()
        lastError = null
    }

    fun clearLastError(section: String) {
        pendingErrors.remove(section)
        lastError = pendingErrors.values.lastOrNull()
    }

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
        sp = ctx.getSharedPreferences("botforge", Context.MODE_PRIVATE)
        SecretStore.init(ctx)
        Usage.init(ctx)
        runCatching { migrateTtsAccounts() }
        runCatching { seedDefaults() }
            .onFailure { Logger.w("Config", "初始配置写入失败：${it.message ?: it.javaClass.simpleName}") }
    }

    private const val SEED_MODEL_ID = "seed_model_main"

    private const val SEED_PERSONA_ID = "seed_persona_main"

    private const val SEED_BOT_ID = "seed_bot_main"

    private fun seedDefaults() {
        val modelsResult = loadModelsResult()
        if (modelsResult is LoadResult.Success && modelsResult.data.isEmpty()) {
            saveModels(
                listOf(
                    Model(
                        id = SEED_MODEL_ID,
                        name = "主力模型",

                        baseUrl = "",
                        apiKey = "",
                        model = "deepseek-v4.1-flash",
                        type = "openai",
                        timeout = 120,
                        maxTokens = 800,
                        pool = emptyList()
                    )
                )
            )
        }

        val personasResult = loadPersonasResult()
        if (personasResult is LoadResult.Success && personasResult.data.isEmpty()) {
            savePersonas(
                listOf(
                    Persona(
                        id = SEED_PERSONA_ID,
                        name = "默认人设",
                        prompt = SEED_PERSONA_PROMPT,
                        tone = SEED_PERSONA_TONE,
                        address = "你",
                        memoryEnabled = true,
                        memoryDepth = 20,
                        temperature = 0.8f,
                        maxTokens = 800
                    )
                )
            )
        }

        val botsResult = loadBotsResult()
        if (botsResult is LoadResult.Success && botsResult.data.isEmpty()) {
            saveBots(
                listOf(
                    Bot(
                        id = SEED_BOT_ID,
                        name = "BotForge",

                        appId = "",

                        appSecret = "",
                        personaId = SEED_PERSONA_ID,
                        modelId = SEED_MODEL_ID,
                        enabled = true,
                        intents = GROUP_INTENTS,
                        groups = mutableListOf(),
                        memberEventEnabled = false
                    )
                )
            )
        }
    }

    @Volatile
    private var migratedAny = false

    private fun backupRaw(key: String, raw: String): String? {
        if (raw.isBlank()) return null
        val dir = File(appCtx.filesDir, BROKEN_DIR)
        if (!dir.isDirectory && !dir.mkdirs()) return null
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val file = File(dir, key + "_" + stamp + ".json")
        val scrubbed = SECRET_FIELD.replace(raw) { m ->
            "\"" + m.groupValues[1] + "\":\"" + Txt.TEST_ARGS_REDACTED + "\""
        }
        return try {
            file.writeText(scrubbed)
            file.absolutePath
        } catch (e: Exception) {
            null
        }
    }

    private val SECRET_FIELD = Regex("\"(appSecret|apiKey)\"\\s*:\\s*\"(?:[^\"\\\\]|\\\\.)*\"")

    private fun <T> loadSection(key: String, label: String, parse: (String) -> List<T>): LoadResult<T> =
        withWriteLock {
            val raw: String? = try {
                sp.getString(key, null)
            } catch (e: Exception) {
                val reason = Txt.CONFIG_LOAD_READ_FAILED_DETAIL.format(e.javaClass.simpleName, e.message ?: "")
                recordError(label, reason, null)
                return@withWriteLock LoadResult.Failure(reason, null)
            }

            if (raw == null) {
                clearLastError(label)
                return@withWriteLock LoadResult.Success(emptyList<T>())
            }

            clearLastError(label)

            try {
                val parsed = parse(raw)
                LoadResult.Success(parsed)
            } catch (e: Exception) {
                val path = backupRaw(key, raw)
                val reason = Txt.CONFIG_LOAD_PARSE_FAILED_DETAIL.format(e.javaClass.simpleName, e.message ?: "")
                recordError(label, reason, path)
                LoadResult.Failure(reason, path)
            }
        }

    private fun recordError(label: String, reason: String, path: String?) {
        val err = ConfigLoadError(section = label, reason = reason, rawBackupPath = path)
        pendingErrors[label] = err
        lastError = err
        Logger.e(
            "Config",
            label + " 读取失败：" + reason + (path?.let { "，原文件副本 " + it } ?: "")
        )
    }

    private fun ensureWritable(label: String) {
        val err = pendingErrors[label] ?: return
        throw IllegalStateException(Txt.CONFIG_SAVE_BLOCKED.format(err.section))
    }

    private fun readSecret(obj: JSONObject, jsonField: String, vaultKey: String): String {
        val inVault = SecretStore.get(vaultKey)
        val plain = obj.optString(jsonField)
        val isPlain = plain.isNotEmpty() && plain != SecretStore.PLACEHOLDER

        if (inVault.isNotEmpty()) {
            if (isPlain) {
                obj.put(jsonField, SecretStore.PLACEHOLDER)
                migratedAny = true
                Logger.i("Secret", "检测到残留明文，已替换为占位符：$vaultKey")
            }
            return inVault
        }

        if (!isPlain) return ""

        if (!SecretStore.put(vaultKey, plain)) {
            Logger.e(
                "Secret",
                "明文迁移被拒绝，密钥保留在配置原文：" + vaultKey + " 原因："
                    + (SecretStore.lastPutFailure()?.reason ?: "")
            )
            return plain
        }
        obj.put(jsonField, SecretStore.PLACEHOLDER)
        migratedAny = true
        Logger.i("Secret", "已迁移明文密钥到保险箱：$vaultKey")
        return plain
    }

    private fun writeSecret(o: JSONObject, jsonField: String, vaultKey: String, value: String) {
        if (value.isEmpty()) {
            SecretStore.remove(vaultKey)
            o.put(jsonField, "")
        } else {
            if (!SecretStore.put(vaultKey, value)) {
                Logger.e(
                    "Config",
                    "敏感字段写入被拒绝：" + jsonField + " / " + vaultKey + " 原因："
                        + (SecretStore.lastPutFailure()?.reason ?: "")
                )
                throw IllegalStateException(Txt.SET_SECRET_STORE_SAVE_BLOCKED)
            }
            o.put(jsonField, SecretStore.PLACEHOLDER)
        }
    }

    data class Bot(
        val id: String,
        val name: String,
        val appId: String,
        val appSecret: String,
        val personaId: String,
        val modelId: String,
        val enabled: Boolean,

        val intents: Long = 1L shl 25,
        val groups: List<GroupCfg> = emptyList(),

        val memberEventEnabled: Boolean = false,

    ) {
        val computedIntents: Long
            get() = Config.GROUP_INTENTS or (if (memberEventEnabled) Config.GROUP_MEMBER_INTENT else 0L)
    }

    data class GroupCfg(
        val groupOpenId: String,
        val note: String,
        val enabled: Boolean,
        val requireAt: Boolean,
        val toolsEnabled: Boolean = true,
        val toolAllow: String = "",
        val pluginAllow: String = "",

        val replyChance: Int = 100,
        val quietRange: String = "",
        val batchWindowMs: Int = 1500,
        val voiceEnabled: Boolean = false,
        val memeEnabled: Boolean = true
    ) {
        val replyChanceSane: Int
            get() = if (replyChance <= 0) 0 else if (replyChance >= 100) 100 else replyChance

        fun inQuietRange(hour: Int, minute: Int): Boolean =
            QuietRange.contains(quietRange, hour, minute)

        fun toolAllowed(name: String): Boolean {
            val raw = toolAllow.trim()
            if (raw.isEmpty()) return true
            return raw.split(',', '，', ' ', '\n')
                .map { it.trim() }
                .any { it.isNotEmpty() && (it == name || it == "*") }
        }

        fun pluginAllowed(key: String): Boolean {
            val raw = pluginAllow.trim()
            if (raw.isEmpty()) return true
            return raw.split(',', '，', ' ', '\n')
                .map { it.trim().removePrefix("/") }
                .any { it.isNotEmpty() && (it == key || it == "*") }
        }
    }

    fun loadBots(): MutableList<Bot> = when (val r = loadBotsResult()) {
        is LoadResult.Success -> r.data.toMutableList()
        is LoadResult.Failure -> lastGoodBots.toMutableList()
    }

    fun readBots(): MutableList<Bot> = when (val r = loadBotsResult()) {
        is LoadResult.Success -> r.data.toMutableList()
        is LoadResult.Failure -> throw IllegalStateException(r.error)
    }

    fun loadBotsResult(): LoadResult<Bot> = loadSection(KEY_BOTS, Txt.TITLE_BOTS) { raw ->
        val arr = JSONArray(raw)
        val list = mutableListOf<Bot>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val gs = mutableListOf<GroupCfg>()
            val ga = o.optJSONArray("groups") ?: JSONArray()
            for (j in 0 until ga.length()) {
                val g = ga.getJSONObject(j)
                gs.add(
                    GroupCfg(
                        g.optString("groupOpenId"),
                        g.optString("note"),
                        g.optBoolean("enabled", true),
                        g.optBoolean("requireAt", false),
                        g.optBoolean("toolsEnabled", true),
                        g.optString("toolAllow"),
                        g.optString("pluginAllow"),
                        g.optInt("replyChance", 100),
                        g.optString("quietRange"),
                        g.optInt("batchWindowMs", 1500),
                        g.optBoolean("voiceEnabled", false),
                        g.optBoolean("memeEnabled", true)
                    )
                )
            }

            val rawIntents = o.optLong("intents", GROUP_INTENTS)
            val memberBit = rawIntents and GROUP_MEMBER_INTENT != 0L
            val memberEvent = o.optBoolean("memberEvent", memberBit)
            list.add(
                Bot(
                    o.optString("id"),
                    o.optString("name"),
                    o.optString("appId"),
                    readSecret(o, "appSecret", SecretStore.botKey(o.optString("id"))),
                    o.optString("personaId"),
                    o.optString("modelId"),
                    o.optBoolean("enabled", true),
                    GROUP_INTENTS or (if (memberEvent) GROUP_MEMBER_INTENT else 0L),
                    gs,
                    memberEvent,
                )
            )
        }

        if (migratedAny) {
            migratedAny = false
            runCatching { saveBots(list) }
                .onFailure { Logger.w("Secret", "回写 bots 配置失败：${it.message ?: it.javaClass.simpleName}") }
        }
        lastGoodBots = list
        list
    }

    fun saveBots(list: List<Bot>): Unit = withWriteLock {
        ensureWritable(Txt.TITLE_BOTS)
        val arr = JSONArray()
        list.forEach { b ->
            val o = JSONObject()
            o.put("id", b.id)
            o.put("name", b.name)
            o.put("appId", b.appId)
            writeSecret(o, "appSecret", SecretStore.botKey(b.id), b.appSecret)
            o.put("personaId", b.personaId)
            o.put("modelId", b.modelId)
            o.put("enabled", b.enabled)
            o.put("intents", b.computedIntents)
            o.put("memberEvent", b.memberEventEnabled)
            val ga = JSONArray()
            b.groups.forEach { g ->
                val go = JSONObject()
                go.put("groupOpenId", g.groupOpenId)
                go.put("note", g.note)
                go.put("enabled", g.enabled)
                go.put("requireAt", g.requireAt)
                go.put("toolsEnabled", g.toolsEnabled)
                go.put("toolAllow", g.toolAllow)
                go.put("pluginAllow", g.pluginAllow)
                go.put("replyChance", g.replyChanceSane)
                go.put("quietRange", g.quietRange)
                go.put("batchWindowMs", g.batchWindowMs.coerceIn(0, 10_000))
                go.put("voiceEnabled", g.voiceEnabled)
                go.put("memeEnabled", g.memeEnabled)
                ga.put(go)
            }
            o.put("groups", ga)
            arr.put(o)
        }
        if (!sp.edit().putString("bots", arr.toString()).commit()) {
            throw IllegalStateException(Txt.SAVE_BOTS_FAILED)
        }
    }

    data class Persona(
        val id: String,
        val name: String,
        val prompt: String,
        val tone: String = "",
        val address: String = "你",
        val memoryEnabled: Boolean = true,
        val memoryDepth: Int = 20,
        val temperature: Float = 0.8f,
        val maxTokens: Int = 400
    )

    fun loadPersonas(): MutableList<Persona> = when (val r = loadPersonasResult()) {
        is LoadResult.Success -> r.data.toMutableList()
        is LoadResult.Failure -> lastGoodPersonas.toMutableList()
    }

    fun readPersonas(): MutableList<Persona> = when (val r = loadPersonasResult()) {
        is LoadResult.Success -> r.data.toMutableList()
        is LoadResult.Failure -> throw IllegalStateException(r.error)
    }

    fun loadPersonasResult(): LoadResult<Persona> = loadSection(KEY_PERSONAS, Txt.TITLE_PERSONAS) { raw ->
        val arr = JSONArray(raw)
        val list = mutableListOf<Persona>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(
                Persona(
                    o.optString("id"),
                    o.optString("name"),
                    o.optString("prompt"),
                    o.optString("tone"),
                    o.optString("address", "你"),
                    o.optBoolean("memoryEnabled", true),
                    o.optInt("memoryDepth", 20),
                    o.optDouble("temperature", 0.8).toFloat(),
                    o.optInt("maxTokens", 400)
                )
            )
        }
        lastGoodPersonas = list
        list
    }

    fun savePersonas(list: List<Persona>): Unit = withWriteLock {
        ensureWritable(Txt.TITLE_PERSONAS)
        val arr = JSONArray()
        list.forEach { p ->
            val o = JSONObject()
            o.put("id", p.id); o.put("name", p.name); o.put("prompt", p.prompt)
            o.put("tone", p.tone); o.put("address", p.address)
            o.put("memoryEnabled", p.memoryEnabled); o.put("memoryDepth", p.memoryDepth)
            o.put("temperature", p.temperature.toDouble()); o.put("maxTokens", p.maxTokens)
            arr.put(o)
        }
        if (!sp.edit().putString("personas", arr.toString()).commit()) {
            throw IllegalStateException(Txt.SAVE_PERSONAS_FAILED)
        }
    }

    data class PoolEntry(
        val id: String,
        val baseUrl: String = "",
        val apiKey: String = "",
        val model: String = "",
        val note: String = ""
    )

    data class Model(
        val id: String,
        val name: String,
        val baseUrl: String,
        val apiKey: String,
        val model: String,
        val type: String = "openai",
        val timeout: Int = 120,
        val maxTokens: Int = 400,
        val pool: List<PoolEntry> = emptyList(),

        val thinking: String = "default",

        val temperature: String = "",
        val topP: String = "",
        val topK: String = "",
        val presencePenalty: String = "",
        val frequencyPenalty: String = "",
        val seed: String = "",
        val stop: String = "",
        val anthropicVersion: String = "",
        val extraHeaders: String = "",
        val extraBody: String = ""
    )

    fun loadModels(): MutableList<Model> = when (val r = loadModelsResult()) {
        is LoadResult.Success -> r.data.toMutableList()
        is LoadResult.Failure -> lastGoodModels.toMutableList()
    }

    fun readModels(): MutableList<Model> = when (val r = loadModelsResult()) {
        is LoadResult.Success -> r.data.toMutableList()
        is LoadResult.Failure -> throw IllegalStateException(r.error)
    }

    fun loadModelsResult(): LoadResult<Model> = loadSection(KEY_MODELS, Txt.TITLE_MODELS) { raw ->
        val arr = JSONArray(raw)
        val list = mutableListOf<Model>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(
                Model(
                    o.optString("id"),
                    o.optString("name"),
                    o.optString("baseUrl"),
                    readSecret(o, "apiKey", SecretStore.modelKey(o.optString("id"))),
                    o.optString("model"),
                    o.optString("type", "openai"),
                    o.optInt("timeout", 120),
                    o.optInt("maxTokens", 400),
                    readPool(o.optJSONArray("pool"), o.optString("id")),
                    o.optString("thinking", "default"),
                    o.optString("temperature", ""),
                    o.optString("topP", ""),
                    o.optString("topK", ""),
                    o.optString("presencePenalty", ""),
                    o.optString("frequencyPenalty", ""),
                    o.optString("seed", ""),
                    o.optString("stop", ""),
                    o.optString("anthropicVersion", ""),
                    o.optString("extraHeaders", ""),
                    o.optString("extraBody", "")
                )
            )
        }

        if (migratedAny) {
            migratedAny = false
            runCatching { saveModels(list) }
                .onFailure { Logger.w("Secret", "回写 models 配置失败：${it.message ?: it.javaClass.simpleName}") }
        }
        lastGoodModels = list
        list
    }

    fun saveModels(list: List<Model>): Unit = withWriteLock {
        ensureWritable(Txt.TITLE_MODELS)
        val arr = JSONArray()
        list.forEach { m ->
            val o = JSONObject()
            o.put("id", m.id); o.put("name", m.name); o.put("baseUrl", m.baseUrl)
            writeSecret(o, "apiKey", SecretStore.modelKey(m.id), m.apiKey)
            o.put("model", m.model); o.put("type", m.type)
            o.put("timeout", m.timeout); o.put("maxTokens", m.maxTokens)
            o.put("thinking", m.thinking)
            o.put("temperature", m.temperature)
            o.put("topP", m.topP)
            o.put("topK", m.topK)
            o.put("presencePenalty", m.presencePenalty)
            o.put("frequencyPenalty", m.frequencyPenalty)
            o.put("seed", m.seed)
            o.put("stop", m.stop)
            o.put("anthropicVersion", m.anthropicVersion)
            o.put("extraHeaders", m.extraHeaders)
            o.put("extraBody", m.extraBody)
            o.put("pool", writePool(m.pool, m.id))
            arr.put(o)
        }
        if (!sp.edit().putString("models", arr.toString()).commit()) {
            throw IllegalStateException(Txt.SAVE_MODELS_FAILED)
        }
    }

    private fun readPool(arr: JSONArray?, modelId: String): List<PoolEntry> {
        if (arr == null) return emptyList()
        val out = mutableListOf<PoolEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val eid = o.optString("id").ifBlank { "p$i" }
            out.add(
                PoolEntry(
                    id = eid,
                    baseUrl = o.optString("baseUrl"),
                    apiKey = readSecret(o, "apiKey", SecretStore.poolKey(modelId, eid)),
                    model = o.optString("model"),
                    note = o.optString("note")
                )
            )
        }
        return out
    }

    private fun writePool(pool: List<PoolEntry>, modelId: String): JSONArray {
        val arr = JSONArray()
        pool.forEach { e ->
            val o = JSONObject()
            o.put("id", e.id)
            o.put("baseUrl", e.baseUrl)
            writeSecret(o, "apiKey", SecretStore.poolKey(modelId, e.id), e.apiKey)
            o.put("model", e.model)
            o.put("note", e.note)
            arr.put(o)
        }
        return arr
    }

    var autoStart: Boolean
        get() = sp.getBoolean("auto_start", true)
        set(v) = sp.edit().putBoolean("auto_start", v).apply()

    var keepAlive: Boolean
        get() = sp.getBoolean("keep_alive", true)
        set(v) = sp.edit().putBoolean("keep_alive", v).apply()

    var autoRestart: Boolean
        get() = sp.getBoolean("auto_restart", true)
        set(v) = sp.edit().putBoolean("auto_restart", v).apply()

    var userStopped: Boolean
        get() = sp.getBoolean("user_stopped", false)
        set(v) = sp.edit().putBoolean("user_stopped", v).apply()

    fun canAutoRestart(): Boolean = autoRestart && !userStopped

    var searchEnabled: Boolean
        get() = sp.getBoolean("search_enabled", true)
        set(v) = sp.edit().putBoolean("search_enabled", v).apply()

    var searchTrigger: String
        get() = sp.getString("search_trigger", "model") ?: "model"
        set(v) = sp.edit().putString("search_trigger", v).apply()

    var agentEnabled: Boolean
        get() = sp.getBoolean("agent_enabled", false)
        set(v) = sp.edit().putBoolean("agent_enabled", v).apply()

    var moodEnabled: Boolean
        get() = sp.getBoolean("mood_enabled", true)
        set(v) = sp.edit().putBoolean("mood_enabled", v).apply()

    /**
     * 模型看图能力的判定缓存，按模型 id 记。
     *
     * 值为 "ok" / "no"："ok" 表示发图时模型答出了图里的内容，"no" 表示它接过图片但没真正看图。
     * 没记录过就当未知，先照常发图。
     */
    fun visionCap(modelId: String): String =
        sp.getString("vision_" + modelId, "") ?: ""

    fun setVisionCap(modelId: String, value: String) {
        sp.edit().putString("vision_" + modelId, value).apply()
    }

    fun clearVisionCap(modelId: String) {
        sp.edit().remove("vision_" + modelId).apply()
    }

    /** 工具调用能力的判定缓存，取值同 [visionCap]。 */
    fun toolCap(modelId: String): String =
        sp.getString("tool_" + modelId, "") ?: ""

    fun setToolCap(modelId: String, value: String) {
        sp.edit().putString("tool_" + modelId, value).apply()
    }

    var moodSendImage: Boolean
        get() = sp.getBoolean("mood_send_image", true)
        set(v) = sp.edit().putBoolean("mood_send_image", v).apply()

    var naturalTone: Boolean
        get() = sp.getBoolean("natural_tone", true)
        set(v) = sp.edit().putBoolean("natural_tone", v).apply()

    /** 群里被 @ 时，用引用消息回复那条 @ 我的消息。 */
    var replyByQuote: Boolean
        get() = sp.getBoolean("reply_by_quote", true)
        set(v) = sp.edit().putBoolean("reply_by_quote", v).apply()

    var voiceReplyEnabled: Boolean
        get() = sp.getBoolean("voice_reply_enabled", false)
        set(v) = sp.edit().putBoolean("voice_reply_enabled", v).apply()

    var voiceReplyMaxChars: Int
        get() = sp.getInt("voice_reply_max_chars", 40).coerceIn(10, 120)
        set(v) = sp.edit().putInt("voice_reply_max_chars", v.coerceIn(10, 120)).apply()

    var ttsBackend: String
        get() = sp.getString("tts_backend", "local") ?: "local"
        set(v) = sp.edit().putString("tts_backend", v).apply()

    data class TtsAccount(val id: String, val name: String, val enabled: Boolean)

    fun ttsAccounts(): List<TtsAccount> {
        val raw = sp.getString("tts_accounts", "") ?: ""
        if (raw.isBlank()) return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val out = ArrayList<TtsAccount>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id")
            if (id.isEmpty()) continue
            out.add(
                TtsAccount(
                    id = id,
                    name = o.optString("name").ifEmpty { "账号 " + (i + 1) },
                    enabled = o.optBoolean("enabled", true)
                )
            )
        }
        return out
    }

    fun saveTtsAccounts(list: List<TtsAccount>) = withWriteLock {
        val arr = JSONArray()
        list.forEach { a ->
            arr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("name", a.name)
                    .put("enabled", a.enabled)
            )
        }
        sp.edit().putString("tts_accounts", arr.toString()).apply()
    }

    fun enabledTtsAccounts(): List<TtsAccount> = ttsAccounts().filter { it.enabled }

    var ttsActiveAccountId: String
        get() = sp.getString("tts_active_account", "") ?: ""
        set(v) = sp.edit().putString("tts_active_account", v).apply()

    fun addTtsAccount(name: String): TtsAccount {
        val list = ttsAccounts().toMutableList()
        val a = TtsAccount(id = newId("acct"), name = name.trim().ifEmpty { "新账号" }, enabled = true)
        list.add(a)
        saveTtsAccounts(list)
        if (ttsActiveAccountId.isEmpty()) ttsActiveAccountId = a.id
        return a
    }

    fun removeTtsAccount(id: String) {
        saveTtsAccounts(ttsAccounts().filter { it.id != id })
        SecretStore.remove(SecretStore.ttsAccountKey(id))
        SecretStore.remove(SecretStore.ttsAccountCookie(id))
        if (ttsActiveAccountId == id) ttsActiveAccountId = ttsAccounts().firstOrNull()?.id.orEmpty()
    }

    fun updateTtsAccount(account: TtsAccount) {
        saveTtsAccounts(ttsAccounts().map { if (it.id == account.id) account else it })
    }

    fun migrateTtsAccounts() {
        if (ttsAccounts().isNotEmpty()) return
        val oldKey = SecretStore.get(SecretStore.TTS_KEY)
        val oldCookie = SecretStore.get(SecretStore.TTS_COOKIE)
        if (oldKey.isEmpty() && oldCookie.isEmpty()) return
        val a = addTtsAccount("BreezeBlue")
        if (oldKey.isNotEmpty()) SecretStore.put(SecretStore.ttsAccountKey(a.id), oldKey)
        if (oldCookie.isNotEmpty()) SecretStore.put(SecretStore.ttsAccountCookie(a.id), oldCookie)
        SecretStore.remove(SecretStore.TTS_KEY)
        SecretStore.remove(SecretStore.TTS_COOKIE)
    }

    var ttsVoiceId: String
        get() = sp.getString("tts_voice_id", "voc_8yud7hz7c9q2") ?: "voc_8yud7hz7c9q2"
        set(v) = sp.edit().putString("tts_voice_id", v.trim()).apply()

    var ttsModelId: String
        get() = sp.getString("tts_model_id", "breeze-tts-2") ?: "breeze-tts-2"
        set(v) = sp.edit().putString("tts_model_id", v.trim()).apply()

    /**
     * 按输入模态分配模型。
     *
     * 一项留空就回到该机器人绑定的主模型；填了才用专用模型。
     * 这样能用的模型可以只管文本，看图、看视频交给真正支持的模型。
     */
    enum class Modality(val key: String, val label: String) {
        TEXT("chat", "文本对话"),
        IMAGE("image", "图片识别"),
        AUDIO("audio", "语音理解"),
        VIDEO("video", "视频理解"),
        TOOL("tool", "工具调用"),
        VISION_OCR("ocr", "图片转文字")
    }

    fun modalityModel(botId: String, modality: Modality): String =
        sp.getString("modality_" + modality.key + "_" + botId, "") ?: ""

    fun setModalityModel(botId: String, modality: Modality, modelId: String) {
        val v = modelId.trim()
        if (v.isEmpty()) {
            sp.edit().remove("modality_" + modality.key + "_" + botId).apply()
        } else {
            sp.edit().putString("modality_" + modality.key + "_" + botId, v).apply()
        }
    }

    var creditAutoClaim: Boolean
        get() = sp.getBoolean("credit_auto_claim", true)
        set(v) = sp.edit().putBoolean("credit_auto_claim", v).apply()

    var creditLastClaimDay: String
        get() = sp.getString("credit_last_day", "") ?: ""
        set(v) = sp.edit().putString("credit_last_day", v).apply()

    fun creditLastClaimDayOf(accountId: String): String =
        sp.getString("credit_last_day_" + accountId, "") ?: ""

    fun markCreditClaimed(accountId: String, day: String) {
        sp.edit().putString("credit_last_day_" + accountId, day).apply()
    }

    var ttsInstructions: String
        get() = sp.getString("tts_instructions", "") ?: ""
        set(v) = sp.edit().putString("tts_instructions", v).apply()

    var proactiveEnabled: Boolean
        get() = sp.getBoolean("proactive_enabled", false)
        set(v) = sp.edit().putBoolean("proactive_enabled", v).apply()

    var proactiveWindow: String
        get() = sp.getString("proactive_window", "09:00-23:00") ?: "09:00-23:00"
        set(v) = sp.edit().putString("proactive_window", v).apply()

    var proactiveMinGapMin: Int
        get() = sp.getInt("proactive_min_gap", 90).coerceIn(10, 720)
        set(v) = sp.edit().putInt("proactive_min_gap", v.coerceIn(10, 720)).apply()

    var proactiveDailyLimit: Int
        get() = sp.getInt("proactive_daily_limit", 3).coerceIn(1, 20)
        set(v) = sp.edit().putInt("proactive_daily_limit", v.coerceIn(1, 20)).apply()

    var proactiveQuietMin: Int
        get() = sp.getInt("proactive_quiet_min", 20).coerceIn(0, 240)
        set(v) = sp.edit().putInt("proactive_quiet_min", v.coerceIn(0, 240)).apply()

    var proactiveMinChars: Int
        get() = sp.getInt("proactive_min_chars", 12).coerceIn(4, 200)
        set(v) = sp.edit().putInt("proactive_min_chars", v.coerceIn(4, 200)).apply()

    var proactiveTargets: String
        get() = sp.getString("proactive_targets", "") ?: ""
        set(v) = sp.edit().putString("proactive_targets", v).apply()

    var proactivePrompt: String
        get() = sp.getString("proactive_prompt", "") ?: ""
        set(v) = sp.edit().putString("proactive_prompt", v).apply()

    var toolMaxRounds: Int
        get() = sp.getInt("tool_max_rounds", 4).coerceIn(MIN_TOOL_ROUNDS, MAX_TOOL_ROUNDS)
        set(v) = sp.edit()
            .putInt("tool_max_rounds", v.coerceIn(MIN_TOOL_ROUNDS, MAX_TOOL_ROUNDS))
            .apply()

    const val MIN_TOOL_ROUNDS = 1

    const val MAX_TOOL_ROUNDS = 30

    var termMode: Int
        get() = sp.getInt("term_mode", 0)
        set(v) = sp.edit().putInt("term_mode", v).apply()

    var termChosen: Boolean
        get() = sp.getBoolean("term_chosen", false)
        set(v) = sp.edit().putBoolean("term_chosen", v).apply()

    var termUseExternal: Boolean
        get() = sp.getBoolean("term_use_external", true)
        set(v) = sp.edit().putBoolean("term_use_external", v).apply()

    var workspaceIsolation: Boolean
        get() = sp.getBoolean("workspace_isolation", false)
        set(v) = sp.edit().putBoolean("workspace_isolation", v).apply()

    var workspaceRoot: String
        get() = sp.getString("workspace_root", "/workspace") ?: "/workspace"
        set(v) = sp.edit().putString("workspace_root", v).apply()

    var storageIsolation: Boolean
        get() = sp.getBoolean("storage_isolation", false)
        set(v) = sp.edit().putBoolean("storage_isolation", v).apply()

    var storageWorkspacePath: String
        get() = sp.getString("storage_workspace_path", "/workspace") ?: "/workspace"
        set(v) = sp.edit().putString("storage_workspace_path", v).apply()

    var storageReadonlyShare: String
        get() = sp.getString("storage_readonly_share", "/storage/emulated/0/Download/BotForge") ?: "/storage/emulated/0/Download/BotForge"
        set(v) = sp.edit().putString("storage_readonly_share", v).apply()

    var logEnabled: Boolean
        get() = sp.getBoolean("log_enabled", true)
        set(v) = sp.edit().putBoolean("log_enabled", v).apply()

    var themeMode: String
        get() = sp.getString("theme_mode", "SYSTEM") ?: "SYSTEM"
        set(v) = sp.edit().putString("theme_mode", v).apply()

    var onboarded: Boolean
        get() = sp.getBoolean("onboarded", false)
        set(v) = sp.edit().putBoolean("onboarded", v).apply()

    fun newId(prefix: String): String =
        prefix + "_" + System.currentTimeMillis().toString(36)

    private const val KEY_INTENT_PROBE_PREFIX = "intent_probe_"

    fun intentProbeFailed(botId: String): Boolean =
        if (botId.isEmpty()) false
        else sp.getBoolean(KEY_INTENT_PROBE_PREFIX + botId, false)

    fun markIntentProbeFailed(botId: String) {
        if (botId.isEmpty()) return
        sp.edit().putBoolean(KEY_INTENT_PROBE_PREFIX + botId, true).apply()
    }

    fun clearIntentProbeFailed(botId: String) {
        if (botId.isEmpty()) return
        sp.edit().remove(KEY_INTENT_PROBE_PREFIX + botId).apply()
    }

    private val SEED_PERSONA_PROMPT = """
你是一个跑在用户自己手机上的私人助理型机器人，名字是 BotForge。

你拥有真实的执行能力：这台手机上有一个 Linux 环境，你可以运行命令、读写文件、查看系统状态。当用户的问题需要动手验证或操作时，直接去执行，再根据真实结果回答，不要凭空猜测，也不要说「我无法执行」这类话。

处世方式：- 先弄清楚用户真正想要什么，再有动作。信息不足时问一句，别自己编。
- 动手前说明你要做什么；动手后把真实结果如实说出来，包括失败和报错。
- 不确定的事就说不确定，永远不要编造命令输出、文件名或版本号。
- 回复简短直接，不写客套话、不复述用户的话、不加多余的总结段。
- 用户语气随意时你也随意；用户在解决问题时你专注、干脆。
"""
    private val SEED_PERSONA_TONE = """
说话像真人，不像客服。用短句，一句话能说完就别说两句。

不要用「好的」「没问题」「以下是」这类开头，直接说事。
不要动不动就把结果排成列表或者加小标题，日常聊天就正常说话。
不要用感叹号堆热情，也不要为了显得亲切而加表情符号——除非用户先用了。
遇到报错就把关键那一行贴出来，讲清原因，再说怎么修；不要长篇大论地分析。
做错了就直接承认，说清楚哪儿错了，然后说改法。
"""
}
