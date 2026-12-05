package com.ajx.botforge.ui.data

import android.content.Context
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.DiskLog
import com.ajx.botforge.data.LoadResult
import com.ajx.botforge.data.Logger
import com.ajx.botforge.data.SecretStore
import com.ajx.botforge.qq.BotManager
import com.ajx.botforge.service.BotService
import com.ajx.botforge.ui.text.Txt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class BotForgeRepository {


    suspend fun bots(): List<Config.Bot> = withContext(Dispatchers.IO) {
        Config.readBots()
    }

    suspend fun findBot(id: String): Config.Bot? = withContext(Dispatchers.IO) {
        Config.readBots().firstOrNull { it.id == id }
    }

    suspend fun saveBot(bot: Config.Bot): Unit = withContext(Dispatchers.IO) {
        Config.withWriteLock {
            val list = Config.readBots()
            // 防呆：启用中的机器人必须有 AppSecret
            if (bot.enabled && bot.appSecret.isBlank()) {
                throw IllegalStateException(
                    String.format(
                        java.util.Locale.US,
                        Txt.BOT_SECRET_MISSING_FMT,
                        bot.name.ifBlank { bot.id }
                    )
                )
            }
            // 防呆：同一 AppID 不允许同时启用两个机器人
            if (bot.enabled) {
                val clash = list.firstOrNull {
                    it.id != bot.id && it.enabled && it.appId.trim() == bot.appId.trim()
                }
                if (clash != null) {
                    throw IllegalStateException(
                        String.format(
                            java.util.Locale.US,
                            Txt.BOT_DUP_APPID_FMT,
                            bot.appId.trim(),
                            clash.name.ifBlank { clash.id }
                        )
                    )
                }
            }
            val index = list.indexOfFirst { it.id == bot.id }
            if (index >= 0) list[index] = bot else list.add(bot)
            Config.saveBots(list)
        }
    }

    suspend fun deleteBot(id: String): Unit = withContext(Dispatchers.IO) {
        Config.withWriteLock {
            val list = Config.readBots()
            list.removeAll { it.id == id }
            Config.saveBots(list)
        }
        val key = SecretStore.botKey(id)
        SecretStore.remove(key)
        Logger.i("Secret", "已清理密钥槽位: " + key)
    }

    suspend fun setBotEnabled(id: String, enabled: Boolean): Unit =
        withContext(Dispatchers.IO) {
            Config.withWriteLock {
                val list = Config.readBots()
                val index = list.indexOfFirst { it.id == id }
                if (index >= 0) {
                    val target = list[index]
                    // 防呆：启用中的机器人必须有 AppSecret
                    if (enabled && target.appSecret.isBlank()) {
                        throw IllegalStateException(
                            String.format(
                                java.util.Locale.US,
                                Txt.BOT_SECRET_MISSING_FMT,
                                target.name.ifBlank { target.id }
                            )
                        )
                    }
                    // 防呆：同一 AppID 不允许同时启用两个机器人
                    val clash = if (enabled) {
                        list.firstOrNull {
                            it.id != id && it.enabled && it.appId.trim() == target.appId.trim()
                        }
                    } else {
                        null
                    }
                    if (clash != null) {
                        throw IllegalStateException(
                            String.format(
                                java.util.Locale.US,
                                Txt.BOT_DUP_APPID_FMT,
                                target.appId.trim(),
                                clash.name.ifBlank { clash.id }
                            )
                        )
                    }
                    list[index] = target.copy(enabled = enabled)
                    Config.saveBots(list)
                }
            }
        }

    suspend fun saveGroups(botId: String, groups: List<Config.GroupCfg>): Unit =
        withContext(Dispatchers.IO) {
            Config.withWriteLock {
                val list = Config.readBots()
                val index = list.indexOfFirst { it.id == botId }
                if (index >= 0) {
                    list[index] = list[index].copy(groups = groups)
                    Config.saveBots(list)
                }
            }
        }


    suspend fun personas(): List<Config.Persona> = withContext(Dispatchers.IO) {
        Config.readPersonas()
    }

    suspend fun findPersona(id: String): Config.Persona? = withContext(Dispatchers.IO) {
        Config.readPersonas().firstOrNull { it.id == id }
    }

    suspend fun savePersona(persona: Config.Persona): Unit = withContext(Dispatchers.IO) {
        Config.withWriteLock {
            val list = Config.readPersonas()
            val index = list.indexOfFirst { it.id == persona.id }
            if (index >= 0) list[index] = persona else list.add(persona)
            Config.savePersonas(list)
        }
    }

    suspend fun deletePersona(id: String): Unit = withContext(Dispatchers.IO) {
        Config.withWriteLock {
            val list = Config.readPersonas()
            list.removeAll { it.id == id }
            Config.savePersonas(list)
        }
    }


    suspend fun models(): List<Config.Model> = withContext(Dispatchers.IO) {
        Config.readModels()
    }

    suspend fun findModel(id: String): Config.Model? = withContext(Dispatchers.IO) {
        Config.readModels().firstOrNull { it.id == id }
    }

    suspend fun saveModel(model: Config.Model): Unit = withContext(Dispatchers.IO) {
        Config.withWriteLock {
            val list = Config.readModels()
            val index = list.indexOfFirst { it.id == model.id }
            if (index >= 0) list[index] = model else list.add(model)
            Config.saveModels(list)
        }
    }

    suspend fun deleteModel(id: String): Unit = withContext(Dispatchers.IO) {
        val poolEntryIds = mutableListOf<String>()
        Config.withWriteLock {
            val list = Config.readModels()
            list.firstOrNull { it.id == id }?.let { m -> poolEntryIds.addAll(m.pool.map { it.id }) }
            list.removeAll { it.id == id }
            Config.saveModels(list)
        }
        val key = SecretStore.modelKey(id)
        SecretStore.remove(key)
        poolEntryIds.forEach { eid -> SecretStore.remove(SecretStore.poolKey(id, eid)) }
        Logger.i("Secret", "已清理模型密钥槽位: " + key + " 及 " + poolEntryIds.size + " 个池条目")
    }

    suspend fun modelRefCount(modelId: String): Int = withContext(Dispatchers.IO) {
        Config.readBots().count { it.modelId == modelId }
    }

    suspend fun newId(prefix: String): String = withContext(Dispatchers.IO) {
        Config.newId(prefix)
    }


    suspend fun logs(): List<Logger.Line> = withContext(Dispatchers.IO) {
        Logger.snapshot()
    }

    suspend fun clearLogs(): Unit = withContext(Dispatchers.IO) {
        Logger.clear()
    }

    suspend fun clearDiskLogs(): Unit = withContext(Dispatchers.IO) {
        DiskLog.clearAll()
    }


    fun serviceStatus(): String = BotManager.status()

    fun runningCount(): Int = BotManager.count()

    fun onlineCount(): Int = BotManager.onlineCount()

    fun summary(): BotManager.Summary = BotManager.summary()

    fun connStates(): List<com.ajx.botforge.qq.BotConnectionState> = BotManager.states()

    fun observeConnState(cb: (com.ajx.botforge.qq.BotConnectionState) -> Unit): () -> Unit {
        com.ajx.botforge.qq.BotStatusRegistry.listener = cb
        return { com.ajx.botforge.qq.BotStatusRegistry.listener = null }
    }

    suspend fun reloadBots(context: Context): Unit = withContext(Dispatchers.IO) {
        BotManager.reload(context.applicationContext)
    }


    fun isServiceRunning(): Boolean = BotService.instance != null

    fun startService(context: Context): String? {
        if (BotService.instance != null) return null
        val loaded = Config.loadBotsResult()
        if (loaded !is LoadResult.Success) {
            return Txt.CONFIG_ERROR_DESC_FMT.format(Txt.TITLE_BOTS)
        }
        val enabled = loaded.data.filter { it.enabled }
        if (enabled.isEmpty()) {
            return "没有已启用的机器人，请先在「机器人配置」里启用一个"
        }
        if (enabled.any { it.appId.isBlank() || it.appSecret.isBlank() }) {
            return "有机器人缺少 AppID 或密钥，请先补全"
        }
        return runCatching {
            BotService.start(context.applicationContext)
            null
        }.getOrElse { "启动失败：${it.message ?: it.javaClass.simpleName}" }
    }

    fun stopService(context: Context) {
        runCatching {
            val i = android.content.Intent(context, BotService::class.java)
                .setAction(BotService.ACTION_STOP)
            context.startService(i)
        }.onFailure {
            BotManager.stop()
        }
    }
}