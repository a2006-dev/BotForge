package com.ajx.botforge.ui.data

import android.content.Context
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import com.ajx.botforge.qq.BotManager
import com.ajx.botforge.service.BotService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class BotForgeRepository {


    suspend fun bots(): List<Config.Bot> = withContext(Dispatchers.IO) {
        Config.loadBots().toList()
    }

    suspend fun findBot(id: String): Config.Bot? = withContext(Dispatchers.IO) {
        Config.loadBots().firstOrNull { it.id == id }
    }

    suspend fun saveBot(bot: Config.Bot): Unit = withContext(Dispatchers.IO) {
        val list = Config.loadBots()
        val index = list.indexOfFirst { it.id == bot.id }
        if (index >= 0) list[index] = bot else list.add(bot)
        Config.saveBots(list)
    }

    suspend fun deleteBot(id: String): Unit = withContext(Dispatchers.IO) {
        val list = Config.loadBots()
        list.removeAll { it.id == id }
        Config.saveBots(list)
    }

    suspend fun setBotEnabled(id: String, enabled: Boolean): Unit =
        withContext(Dispatchers.IO) {
            val list = Config.loadBots()
            val index = list.indexOfFirst { it.id == id }
            if (index >= 0) {
                list[index] = list[index].copy(enabled = enabled)
                Config.saveBots(list)
            }
        }

    suspend fun saveGroups(botId: String, groups: List<Config.GroupCfg>): Unit =
        withContext(Dispatchers.IO) {
            val list = Config.loadBots()
            val index = list.indexOfFirst { it.id == botId }
            if (index >= 0) {
                list[index] = list[index].copy(groups = groups)
                Config.saveBots(list)
            }
        }


    suspend fun personas(): List<Config.Persona> = withContext(Dispatchers.IO) {
        Config.loadPersonas().toList()
    }

    suspend fun findPersona(id: String): Config.Persona? = withContext(Dispatchers.IO) {
        Config.loadPersonas().firstOrNull { it.id == id }
    }

    suspend fun savePersona(persona: Config.Persona): Unit = withContext(Dispatchers.IO) {
        val list = Config.loadPersonas()
        val index = list.indexOfFirst { it.id == persona.id }
        if (index >= 0) list[index] = persona else list.add(persona)
        Config.savePersonas(list)
    }

    suspend fun deletePersona(id: String): Unit = withContext(Dispatchers.IO) {
        val list = Config.loadPersonas()
        list.removeAll { it.id == id }
        Config.savePersonas(list)
    }


    suspend fun models(): List<Config.Model> = withContext(Dispatchers.IO) {
        Config.loadModels().toList()
    }

    suspend fun findModel(id: String): Config.Model? = withContext(Dispatchers.IO) {
        Config.loadModels().firstOrNull { it.id == id }
    }

    suspend fun saveModel(model: Config.Model): Unit = withContext(Dispatchers.IO) {
        val list = Config.loadModels()
        val index = list.indexOfFirst { it.id == model.id }
        if (index >= 0) list[index] = model else list.add(model)
        Config.saveModels(list)
    }

    suspend fun deleteModel(id: String): Unit = withContext(Dispatchers.IO) {
        val list = Config.loadModels()
        list.removeAll { it.id == id }
        Config.saveModels(list)
    }

    suspend fun modelRefCount(modelId: String): Int = withContext(Dispatchers.IO) {
        Config.loadBots().count { it.modelId == modelId }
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
        val enabled = Config.loadBots().filter { it.enabled }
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