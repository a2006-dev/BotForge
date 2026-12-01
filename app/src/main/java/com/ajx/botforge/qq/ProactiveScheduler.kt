package com.ajx.botforge.qq

import android.content.Context
import com.ajx.botforge.ai.ApiPool
import com.ajx.botforge.ai.LearnedProfile
import com.ajx.botforge.ai.Memory
import com.ajx.botforge.ai.NaturalTone
import com.ajx.botforge.ai.tool.AgentLoop
import com.ajx.botforge.ai.tool.AuditContext
import com.ajx.botforge.ai.tool.BuiltinTools
import com.ajx.botforge.data.AuthStore
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.LoadResult
import com.ajx.botforge.data.Logger
import com.ajx.botforge.ui.text.Txt
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object ProactiveScheduler {

    private const val STATE_DIR = "proactive"
    private const val STATE_FILE = "state.json"
    private const val TICK_MS = 60_000L
    private const val MAX_PER_DAY = 20

    private const val PROMPT_SYSTEM = "你是%s。现在没有人在跟你说话，轮到你想说点什么。" +
        "请写一条要主动发出去的话，要求：像平时聊天一样自然，一到两句，不超过 %d 字；" +
        "不写旁白、不加引号、不说明自己在做什么；不提「主动」「定时」「系统」这类词；" +
        "可以延续之前聊过的话题，但不要重复已经说过的话。只输出这条消息本身。"

    /** 主动开口前允许用到的工具：只给只读的设备能力，别在没人看着的时候动手机。 */
    private val PROACTIVE_TOOLS = setOf(
        "device_time",
        "device_location",
        "device_info",
        "device_permissions"
    )

    private val PROMPT_TOOL_HINT = "要提到时间、天气、位置这类会变的事，先用工具查真实值再开口，" +
        "别凭印象编。查不到就换个话题，不要硬提。"

    @Volatile
    private var thread: Thread? = null

    @Volatile
    private var running = false

    private var appCtx: Context? = null

    data class Target(val botId: String, val scene: String, val openId: String)

    data class DayState(
        val date: String,
        val count: Int,
        val lastAt: Long,
        val lastUserAt: Long,
        val lastOpenId: String
    )

    fun start(ctx: Context) {
        appCtx = ctx.applicationContext
        if (running) return
        running = true
        val t = Thread {
            while (running) {
                try {
                    tick(appCtx)
                } catch (e: Exception) {
                    Logger.w("Proactive", "调度异常: ${e.message}")
                }
                try {
                    Thread.sleep(TICK_MS)
                } catch (_: InterruptedException) {
                    return@Thread
                }
            }
        }
        t.name = "bf-proactive"
        t.isDaemon = true
        thread = t
        t.start()
        Logger.i("Proactive", "主动消息调度已启动")
    }

    fun stop() {
        running = false
        thread?.interrupt()
        thread = null
    }

    private fun stateFile(ctx: Context): File {
        val d = File(ctx.filesDir, STATE_DIR)
        if (!d.exists()) d.mkdirs()
        return File(d, STATE_FILE)
    }

    private fun today(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun loadState(ctx: Context): MutableMap<String, DayState> {
        val f = stateFile(ctx)
        val out = LinkedHashMap<String, DayState>()
        if (!f.isFile) return out
        try {
            val o = JSONObject(f.readText())
            val keys = o.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = o.optJSONObject(k) ?: continue
                out[k] = DayState(
                    date = v.optString("date"),
                    count = v.optInt("count"),
                    lastAt = v.optLong("lastAt"),
                    lastUserAt = v.optLong("lastUserAt"),
                    lastOpenId = v.optString("lastOpenId")
                )
            }
        } catch (_: Exception) {
        }
        return out
    }

    private fun saveState(ctx: Context, map: Map<String, DayState>) {
        try {
            val o = JSONObject()
            map.forEach { (k, v) ->
                o.put(
                    k,
                    JSONObject()
                        .put("date", v.date)
                        .put("count", v.count)
                        .put("lastAt", v.lastAt)
                        .put("lastUserAt", v.lastUserAt)
                        .put("lastOpenId", v.lastOpenId)
                )
            }
            stateFile(ctx).writeText(o.toString())
        } catch (e: Exception) {
            Logger.w("Proactive", "状态写入失败: ${e.message}")
        }
    }

    private fun dayOf(state: Map<String, DayState>, key: String): DayState {
        val t = today()
        val cur = state[key]
        if (cur == null || cur.date != t) {
            return DayState(t, 0, 0L, cur?.lastUserAt ?: 0L, cur?.lastOpenId.orEmpty())
        }
        return cur
    }

    fun noteUserSpoke(ctx: Context, botId: String, scene: String, openId: String) {
        val map = loadState(ctx)
        val key = keyOf(botId, scene, openId)
        val cur = dayOf(map, key)
        map[key] = cur.copy(lastUserAt = System.currentTimeMillis(), lastOpenId = openId)
        saveState(ctx, map)
    }

    private fun keyOf(botId: String, scene: String, openId: String): String = "$botId|$scene|$openId"

    private fun inWindow(raw: String): Boolean {
        val text = raw.trim()
        if (text.isEmpty()) return true
        val parts = text.split("-")
        if (parts.size != 2) return true
        val from = minutesOf(parts[0]) ?: return true
        val to = minutesOf(parts[1]) ?: return true
        val c = Calendar.getInstance()
        val now = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        return if (from <= to) {
            now in from..to
        } else {
            now >= from || now <= to
        }
    }

    private fun minutesOf(text: String): Int? {
        val p = text.trim().split(":")
        if (p.size != 2) return null
        val h = p[0].trim().toIntOrNull() ?: return null
        val m = p[1].trim().toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    fun parseTargets(raw: String): List<Target> {
        val out = mutableListOf<Target>()
        for (line in raw.split("\n")) {
            val t = line.trim()
            if (t.isEmpty()) continue
            val parts = t.split(":")
            if (parts.size < 2) continue
            val botId = parts[0].trim()
            val scene = parts[1].trim().lowercase()
            val openId = parts.getOrNull(2)?.trim().orEmpty()
            if (botId.isEmpty()) continue
            if (scene != "c2c" && scene != "group") continue
            if (openId.isEmpty()) continue
            out.add(Target(botId, scene, openId))
        }
        return out
    }

    private fun resolveTargets(): List<Target> {
        val configured = parseTargets(Config.proactiveTargets)
        if (configured.isNotEmpty()) return configured
        val out = mutableListOf<Target>()
        val owner = AuthStore.ownerOpenId
        if (owner.isBlank()) return out
        val bots = Config.loadBots()
        for (b in bots) {
            if (!b.enabled) continue
            out.add(Target(b.id, "c2c", owner))
        }
        return out
    }

    private fun tick(ctx: Context?) {
        val c = ctx ?: return
        if (!Config.proactiveEnabled) return
        if (!inWindow(Config.proactiveWindow)) return
        val targets = resolveTargets()
        if (targets.isEmpty()) return

        val state = loadState(c)
        val now = System.currentTimeMillis()
        val personas = when (val r = Config.loadPersonasResult()) {
            is LoadResult.Success -> r.data
            is LoadResult.Failure -> return
        }
        val models = when (val r = Config.loadModelsResult()) {
            is LoadResult.Success -> r.data
            is LoadResult.Failure -> return
        }
        val bots = Config.loadBots()
        var changed = false

        for (t in targets) {
            val key = keyOf(t.botId, t.scene, t.openId)
            val day = dayOf(state, key)
            if (day.count >= Config.proactiveDailyLimit) continue
            if (day.count >= MAX_PER_DAY) continue
            if (day.lastAt > 0 && now - day.lastAt < Config.proactiveMinGapMin * 60_000L) continue
            if (day.lastUserAt > 0 && now - day.lastUserAt < Config.proactiveQuietMin * 60_000L) continue

            val bot = bots.firstOrNull { it.id == t.botId } ?: continue
            if (!bot.enabled) continue
            if (BotManager.isOnline(t.botId).not()) continue
            val persona = personas.firstOrNull { it.id == bot.personaId }
                ?: personas.firstOrNull() ?: continue
            val model = models.firstOrNull { it.id == bot.modelId }
                ?: models.firstOrNull() ?: continue

            val memKey = if (t.scene == "group") {
                "${bot.id}_g_${t.openId}"
            } else {
                "${bot.id}_c_${t.openId}"
            }
            val history = Memory.recent(c, memKey, minOf(persona.memoryDepth, 16)).map {
                com.ajx.botforge.ai.AiEngine.Msg(it.role, ContextBuilder.historyLine(it))
            }
            val learned = LearnedProfile.active(c, persona.id).take(12)
            val sb = StringBuilder()
            sb.append(ContextBuilder.personaBlock(persona))
            if (learned.isNotEmpty()) {
                sb.append("\n\n").append(Txt.PROMPT_LEARNED_OPEN).append('\n')
                sb.append(Txt.PROMPT_LEARNED_HEAD).append('\n')
                for (e in learned) {
                    sb.append(String.format(Txt.PROMPT_LEARNED_ITEM_FMT, e.label(), e.content)).append('\n')
                }
                sb.append(Txt.PROMPT_LEARNED_CLOSE)
            }
            sb.append("\n\n").append(sceneHint(t.scene))
            sb.append("\n\n").append(String.format(
                PROMPT_SYSTEM,
                persona.name.ifBlank { bot.name.ifBlank { "助手" } },
                Config.proactiveMinChars * 12
            ))
            sb.append("\n\n").append(PROMPT_TOOL_HINT)
            val custom = Config.proactivePrompt.trim()
            if (custom.isNotEmpty()) {
                sb.append("\n\n").append(Txt.PROMPT_PROACTIVE_CUSTOM_OPEN).append('\n')
                sb.append(custom).append('\n')
                sb.append(Txt.PROMPT_PROACTIVE_CUSTOM_CLOSE)
            }
            val tools = if (Config.agentEnabled) {
                BuiltinTools.all().filter { it.name in PROACTIVE_TOOLS }
            } else {
                emptyList()
            }
            val seed = if (history.isEmpty()) {
                "（还没有聊过）"
            } else {
                "（以上是最近的对话，请接着说点自己的事）"
            }
            val text = try {
                AgentLoop.run(
                    model = model,
                    system = sb.toString(),
                    history = history,
                    user = seed,
                    temperature = persona.temperature,
                    maxTokens = minOf(persona.maxTokens, 300),
                    tools = tools,
                    auditCtx = AuditContext(botId = bot.id, scene = t.scene, groupOpenId = if (t.scene == "group") t.openId else "", userOpenId = if (t.scene == "c2c") t.openId else null)
                )?.text
            } catch (e: Exception) {
                Logger.w("Proactive", "生成失败: ${e.message}")
                null
            }
            if (text.isNullOrBlank()) continue
            val body = sanitize(text)
            if (body.length < Config.proactiveMinChars) {
                Logger.i("Proactive", "内容过短，跳过：${body.length} 字")
                continue
            }
            val cleaned = if (Config.naturalTone) NaturalTone.clean(body) else body

            val ev = BotClient.Event(
                scene = t.scene,
                groupOpenId = if (t.scene == "group") t.openId else "",
                userOpenId = if (t.scene == "c2c") t.openId else "",
                messageId = "",
                content = body,
                raw = JSONObject(),
                images = emptyList()
            )
            val sent = ReplySender.replyNatural(bot, ev, cleaned)
            if (sent > 0) {
                if (persona.memoryEnabled) {
                    Memory.append(c, memKey, "assistant", cleaned)
                }
                state[key] = day.copy(
                    count = day.count + 1,
                    lastAt = now,
                    lastOpenId = t.openId
                )
                changed = true
                Logger.i("Proactive", "已主动发送 → ${t.scene}/${t.openId.takeLast(6)}：${cleaned.take(30)}")
            } else {
                Logger.w("Proactive", "发送失败，下一轮重试")
            }
        }
        if (changed) saveState(c, state)
    }

    private fun sceneHint(scene: String): String =
        if (scene == "group") Txt.PROMPT_PROACTIVE_GROUP else Txt.PROMPT_PROACTIVE_C2C

    private fun sanitize(raw: String): String {
        val lines = raw.trim().split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        val first = lines.firstOrNull().orEmpty()
        return com.ajx.botforge.ai.ProtocolLeak.strip(first)
            .removeSurrounding("\"")
            .removeSurrounding("“", "”")
            .replace(Regex("^[^：:]{1,12}[：:]"), "")
            .trim()
    }

    fun statusText(ctx: Context): String {
        val sb = StringBuilder()
        sb.append("启用：").append(if (Config.proactiveEnabled) "是" else "否").append('\n')
        sb.append("时段：").append(Config.proactiveWindow).append('\n')
        sb.append("最小间隔：").append(Config.proactiveMinGapMin).append(" 分钟\n")
        sb.append("每日上限：").append(Config.proactiveDailyLimit).append(" 条\n")
        sb.append("发言后静默：").append(Config.proactiveQuietMin).append(" 分钟\n")
        val state = loadState(ctx)
        val targets = resolveTargets()
        sb.append("目标：").append(targets.size).append(" 个")
        for (t in targets) {
            val d = dayOf(state, keyOf(t.botId, t.scene, t.openId))
            sb.append('\n').append("- ").append(t.scene).append('/')
                .append(t.openId.takeLast(6)).append(" 今日 ").append(d.count).append(" 条")
        }
        return sb.toString()
    }

    fun resetToday(ctx: Context) {
        val map = loadState(ctx)
        val out = LinkedHashMap<String, DayState>()
        for ((k, v) in map) {
            out[k] = v.copy(count = 0, lastAt = 0L)
        }
        saveState(ctx, out)
    }

    fun previewTargets(): String {
        val list = resolveTargets()
        val arr = JSONArray()
        for (t in list) {
            arr.put(
                JSONObject()
                    .put("botId", t.botId)
                    .put("scene", t.scene)
                    .put("openId", t.openId)
            )
        }
        return arr.toString()
    }
}