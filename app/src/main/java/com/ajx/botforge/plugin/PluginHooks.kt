package com.ajx.botforge.plugin

import android.content.Context
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import com.ajx.botforge.qq.BotClient
import com.ajx.botforge.qq.ContextBuilder
import java.util.concurrent.ArrayBlockingQueue

object PluginHooks {
    const val EVENT_GROUP_MESSAGE = "group.message"

    const val EVENT_GROUP_MEMBER_ADD = "group.member.add"

    private const val QUEUE_SIZE = 128

    /** 全局 Context，由 App 注入。BotClient 拿不到 Context，入群事件靠它跑钩子。 */
    @Volatile
    private var appCtx: Context? = null

    fun install(ctx: Context) {
        appCtx = ctx.applicationContext
    }

    private class Task(
        val ctx: Context,
        val bot: Config.Bot,
        val ev: BotClient.Event,
        val event: String
    )

    private val queue = ArrayBlockingQueue<Task>(QUEUE_SIZE)

    private val overflow = java.util.concurrent.Executors.newFixedThreadPool(2) { r ->
        Thread(r, "plugin-hook-overflow").also { it.isDaemon = true }
    }

    @Volatile
    private var worker: Thread? = null

    private fun ensureWorker() {
        if (worker != null) return
        synchronized(this) {
            if (worker != null) return
            val t = Thread({ loop() }, "plugin-hook")
            t.isDaemon = true
            t.start()
            worker = t
        }
    }

    private fun loop() {
        while (true) {
            val task = runCatching { queue.take() }.getOrNull() ?: continue
            runCatching { handle(task) }
                .onFailure { Logger.w("Plugin", "事件处理失败：${it.message}") }
        }
    }

    fun onGroupMessage(bot: Config.Bot, ev: BotClient.Event) {
        if (ev.scene != "group") return
        if (ev.userOpenId.isEmpty()) return
        val ctx = appCtx ?: return
        submit(Task(ctx, bot, ev, EVENT_GROUP_MESSAGE))
    }

    /**
     * 新成员入群。
     *
     * 这里不看插件白名单：入群是群成员自己进来的，不是谁在用指令触发，
     * 拿「本群不在插件白名单里」拦住它只会让欢迎语静默失效。
     * 真正的开关是机器人编辑页的「订阅入群事件」，没开就收不到这个事件。
     */
    fun onGroupMemberAdd(bot: Config.Bot, groupOpenId: String, memberOpenId: String) {
        val ctx = appCtx ?: run {
            Logger.w("Plugin", "入群钩子拿不到 App Context，这次不执行")
            return
        }
        if (groupOpenId.isEmpty() || memberOpenId.isEmpty()) return
        val hooks = PluginRegistry.hooks(EVENT_GROUP_MEMBER_ADD)
        if (hooks.isEmpty()) {
            Logger.w("Plugin", "入群事件到了，但没有插件声明 group.member.add")
            return
        }
        Logger.i("Plugin", "入群事件：群 ${groupOpenId.takeLast(6)} 新成员 ${memberOpenId.takeLast(6)}，待执行 ${hooks.size} 个钩子")
        val ev = BotClient.Event(
            scene = "group",
            groupOpenId = groupOpenId,
            userOpenId = memberOpenId,
            messageId = "",
            content = "",
            raw = org.json.JSONObject()
        )
        submit(Task(ctx, bot, ev, EVENT_GROUP_MEMBER_ADD))
    }

    private fun submit(task: Task) {
        if (PluginRegistry.hooks(task.event).isEmpty()) return
        ensureWorker()
        if (queue.offer(task)) return
        Logger.w("Plugin", "事件队列已满，转用旁路线程处理（${task.ev.groupOpenId}）")
        runCatching {
            overflow.execute {
                runCatching { handle(task) }
                    .onFailure { Logger.w("Plugin", "旁路处理失败：${it.message}") }
            }
        }.onFailure {
            Logger.w("Plugin", "旁路线程不可用，丢弃一条事件（${task.ev.groupOpenId}）")
        }
    }

    private fun handle(task: Task) {
        val ev = task.ev
        val group = ev.groupOpenId
        // 群消息的权限已经在 BotClient 侧判过；事件钩子不再二次拦，
        // 否则配了钩子的群会因为插件白名单没配而静默失效。
        if (task.event == EVENT_GROUP_MESSAGE) {
            if (!PluginGuard.groupEnabled) return
            if (!PluginGuard.allowedGroups().contains(group)) return
        }

        val hooks = PluginRegistry.hooks(task.event)
        if (hooks.isEmpty()) return

        val bridge = PluginBridge.Ctx(
            bot = task.bot,
            scene = ev.scene,
            groupOpenId = group,
            userOpenId = ev.userOpenId,
            messageId = ev.messageId,
            text = ev.content,
            appContext = task.ctx,
            images = ev.images
        )

        val extra = mapOf(
            "EVENT" to task.event,
            "TEXT" to ev.content,
            "MSG_ID" to ev.messageId,
            "GROUP" to group,
            "USER" to ev.userOpenId,
            "IMAGES" to ev.images.joinToString(" "),
            "IMAGE_COUNT" to ev.images.size.toString()
        )

        for (h in hooks) {
            if (!ContextBuilder.pluginAllowed(task.bot, ev, task.event, h.host.id)) {
                continue
            }
            val r = PluginRunner.runHook(h, task.event, extra, task.ctx, bridge)
            val tag = "${h.host.id}/${h.event.entry}"
            if (r.ok) {
                if (r.output.isNotEmpty() && r.output != "（无输出）") {
                    Logger.i("Plugin", "钩子 $tag 输出：${r.output.take(120)}")
                }
            } else {
                Logger.w("Plugin", "钩子 $tag 失败：${r.output.take(200)}")
            }
        }
    }
}
