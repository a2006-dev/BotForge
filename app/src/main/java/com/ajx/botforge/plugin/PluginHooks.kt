package com.ajx.botforge.plugin

import android.content.Context
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import com.ajx.botforge.qq.BotClient
import com.ajx.botforge.qq.ContextBuilder
import java.util.concurrent.ArrayBlockingQueue

/**
 * 把群消息投递给声明了 events 的插件。
 *
 * 独立后台线程串行执行，不占用收消息的线程：插件里可能有网络请求或大模型判定，
 * 同步执行会把整个群的消息处理堵住。
 */
object PluginHooks {

    const val EVENT_GROUP_MESSAGE = "group.message"

    private const val QUEUE_SIZE = 32

    private class Task(
        val ctx: Context,
        val bot: Config.Bot,
        val ev: BotClient.Event
    )

    private val queue = ArrayBlockingQueue<Task>(QUEUE_SIZE)

    @Volatile private var worker: Thread? = null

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
                .onFailure { Logger.w("Plugin", "事件处理失败：${'$'}{it.message}") }
        }
    }

    /** 群消息入口。没有插件声明钩子时几乎零开销。 */
    fun onGroupMessage(ctx: Context, bot: Config.Bot, ev: BotClient.Event) {
        if (ev.scene != "group") return
        if (ev.userOpenId.isEmpty()) return
        if (PluginRegistry.hooks(EVENT_GROUP_MESSAGE).isEmpty()) return
        ensureWorker()
        if (!queue.offer(Task(ctx, bot, ev))) {
            Logger.w("Plugin", "事件队列已满，丢弃一条群消息（${'$'}{ev.groupOpenId}）")
        }
    }

    private fun handle(task: Task) {
        val ev = task.ev
        val group = ev.groupOpenId
        if (!PluginGuard.groupEnabled) return
        if (!PluginGuard.allowedGroups().contains(group)) return

        val hooks = PluginRegistry.hooks(EVENT_GROUP_MESSAGE)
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
            "EVENT" to EVENT_GROUP_MESSAGE,
            "TEXT" to ev.content,
            "MSG_ID" to ev.messageId,
            "GROUP" to group,
            "USER" to ev.userOpenId,
            "IMAGES" to ev.images.joinToString(" "),
            "IMAGE_COUNT" to ev.images.size.toString()
        )

        for (h in hooks) {
            if (!ContextBuilder.pluginAllowed(task.bot, ev, EVENT_GROUP_MESSAGE, h.host.id)) {
                continue
            }
            val r = PluginRunner.runHook(h, EVENT_GROUP_MESSAGE, extra, task.ctx, bridge)
            val tag = "${'$'}{h.host.id}/${'$'}{h.event.entry}"
            if (r.ok) {
                if (r.output.isNotEmpty() && r.output != "（无输出）") {
                    Logger.i("Plugin", "钩子 ${'$'}tag 输出：${'$'}{r.output.take(120)}")
                }
            } else {
                Logger.w("Plugin", "钩子 ${'$'}tag 失败：${'$'}{r.output.take(200)}")
            }
        }
    }
}
