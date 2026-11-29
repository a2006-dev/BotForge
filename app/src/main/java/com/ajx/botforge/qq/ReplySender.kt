package com.ajx.botforge.qq

import com.ajx.botforge.ai.tool.AskGate
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger

/**
 * 把一条已经写好的回复真正送到用户手上。
 *
 * 抽出的原因：分片、被动回复的 msg_seq、ASK 确认卡片、富媒体补发，
 * 以及「只有真发出去才占用冷却窗口」这几件事，全都发生在「已经决定要回」
 * 之后，而且互相之间有顺序依赖（卡片和媒体接着文字往后排）。留在一个
 * 800 行的 object 里，改动其中任何一处都得先把整个主流程读完。
 *
 * 语义与原 MessageHandler 内部实现逐字一致：判空顺序、日志文案、返回值
 * 都没有改动。唯一的调用面变化是把 reply 从 private 放开，好让
 * CommandDispatcher 的指令分支也能复用同一套发送逻辑，
 * 而不是各自再拼一遍 msg_seq。
 */
object ReplySender {

    /**
     * 发一条回复，返回真正发出去的条数。
     *
     * 返回条数是给「同一 msg_id 下补发卡片」用的：被动回复的 msg_seq
     * 必须在同一 msg_id 内严格递增，否则平台按重复消息丢弃。
     */
    fun reply(bot: Config.Bot, ev: BotClient.Event, text: String): Int {
        val chunks = MessageSplitter.split(text)
        // 被动回复必须带上原消息 msg_id，且同一 msg_id 下的多条回复 msg_seq 需递增，
        // 否则平台会判定为重复或直接拒收
        var seq = 1
        var sent = 0
        chunks.forEach { c ->
            try {
                val ok = when (ev.scene) {
                    "group" -> QqApi.sendGroup(bot, ev.groupOpenId, c, ev.messageId.ifEmpty { null }, seq)
                    "c2c" -> QqApi.sendC2C(bot, ev.userOpenId, c, ev.messageId.ifEmpty { null }, seq)
                    else -> false
                }
                if (ok) sent++
                seq++
            } catch (e: Exception) {
                Logger.w("Msg", "发送失败: ${e.message}")
            }
        }
        // 只有真的发出去才占用冷却窗口（F10）
        if (sent > 0) markCooldown(bot, ev)
        return sent
    }

    /**
     * 本轮模型调用期间如果产生了新的 ASK 确认码，补发一张带按钮的卡片。
     *
     * 为什么要在消息层补：发码发生在 [ToolExecutor] 里，那一层拿不到
     * bot / scene / openid，也就发不了消息。工具层只能把码写进失败文案
     * 让模型转述，而模型经常漏掉、或把码说错。所以这里在回复之后反查一次
     * 「本轮开始后有没有新码」，有就直接把按钮递到用户手上。
     *
     * 为什么不直接改工具层：那会让 ai/tool 反向依赖 qq 包，
     * 也会让工具在纯本地（试聊页、单测）场景里去发 QQ 消息。
     *
     * @param roundStart 本轮开始的时间戳（毫秒），早于它的码不算
     * @param seq 已经发出去的条数，卡片接着往后排
     */
    fun sendAskCardIfAny(
        bot: Config.Bot,
        ev: BotClient.Event,
        roundStart: Long,
        seq: Int
    ) {
        val p = runCatching { AskGate.latestCreatedSince(roundStart) }.getOrNull() ?: return
        val target = when (ev.scene) {
            "group" -> ev.groupOpenId
            "c2c" -> ev.userOpenId
            else -> return
        }
        if (target.isEmpty()) return
        val seconds = AskGate.TTL_MS / 1000L
        val md = buildString {
            append("## ⚠️ 需要你确认\n")
            append("工具 **").append(p.toolName).append("** 被拦下了，本次没有执行。\n")
            append("> 确认码 **").append(p.code).append("** · ").append(seconds).append(" 秒内有效，只能用一次\n\n")
            append("点下面的按钮，或直接回复 `/确认 ").append(p.code).append("`。")
        }
        val plain = buildString {
            append("⚠️ 需要你确认\n")
            append("工具「").append(p.toolName).append("」被拦下，本次没有执行。\n")
            append("确认码：").append(p.code).append("（").append(seconds).append(" 秒内有效，只能用一次）\n")
            append("回复 /确认 ").append(p.code).append(" 放行，/拒绝 ").append(p.code).append(" 取消。")
        }
        val msgId = ev.messageId.ifEmpty { null }
        val ok = runCatching {
            QqApi.sendAskCard(bot, ev.scene, target, md, plain, p.code, msgId, seq + 1)
        }.getOrDefault(false)
        if (ok) {
            Logger.i("Msg", "已发送确认卡片: ${p.toolName} code=${p.code}")
        } else {
            Logger.w("Msg", "确认卡片发送失败，已由文字回复兜底")
        }
    }

    /**
     * 把本轮工具登记的待发媒体（图片/文件）发给用户。
     *
     * ## 为什么在这里发
     *
     * 工具层拿不到 bot / scene / openid（见 [com.ajx.botforge.ai.tool.Tool] 的契约），
     * 所以 send_to_user 只把文件登记进 [MediaOutbox] 就返回。
     * 与 [sendAskCardIfAny] 同一理由：会话上下文只在消息层有，
     * 反查「本轮新增了什么」也只能在这一层做。
     *
     * ## 为什么是异步的
     *
     * 调这个函数时工具早已返回、模型也已经写完回复。也就是说模型在
     * 「发送是否成功」这件事上永远拿不到反馈，工具文案因此不能承诺「已发送」。
     * 这里失败只记日志：用户看不到文件，模型也不知道，这是当前架构的已知边界。
     *
     * ## 失败为什么不 consume
     *
     * 发送失败时把条目留在队列里，它会自然过期（10 分钟）并被清理，
     * 期间可以从日志和队列状态看出「工具确实产出了文件、是发送这一步失败的」。
     * 立刻删掉会把唯一的现场毁掉。
     *
     * @param roundStart 本轮开始的时间戳，早于它的条目属于更早的轮次，不发
     * @param seq 本条消息的 msg_seq 起点（文字回复条数 + 1，即排在确认卡片之后）。
     *   注意：[QqApi.sendImage] / [QqApi.sendFile] 目前没有 seq 参数，内部
     *   `sendMediaMessage` 固定写 msg_seq=1。因此这里只能记录起点、无法真正把
     *   递增后的 seq 传下去 —— 同一 msg_id 下「文字(msg_seq=1) + 富媒体(msg_seq=1)」
     *   是否会被平台按重复消息丢弃，**待真机验证**。真要修需要给 QqApi 的
     *   富媒体发送补一个 seq 参数，那属于本次不动的既有实现。
     */
    fun sendMediaIfAny(
        bot: Config.Bot,
        ev: BotClient.Event,
        roundStart: Long,
        seq: Int
    ) {
        val items = runCatching { MediaOutbox.pendingSince(roundStart) }
            .getOrElse {
                Logger.w("Media", "读取待发队列失败: ${it.message}")
                return
            }
        if (items.isEmpty()) return
        Logger.i("Media", "本轮待发 ${items.size} 个，msg_seq 起点 $seq")
        val target = when (ev.scene) {
            "group" -> ev.groupOpenId
            "c2c" -> ev.userOpenId
            else -> return
        }
        if (target.isEmpty()) return
        val msgId = ev.messageId.ifEmpty { null }
        for (item in items) {
            // 逐个 runCatching：一个文件坏了不该拖累后面几个
            val ok = runCatching {
                val bytes = item.file.readBytes()
                when (item.kind) {
                    MediaOutbox.Kind.IMAGE ->
                        QqApi.sendImage(bot, ev.scene, target, item.name, bytes, msgId)
                    MediaOutbox.Kind.FILE ->
                        QqApi.sendFile(bot, ev.scene, target, item.name, bytes, msgId)
                }
            }.getOrElse {
                Logger.w("Media", "读取待发文件失败 ${item.name}: ${it.message}")
                false
            }
            if (ok) {
                MediaOutbox.consume(item)
                // note 是工具给的一句话说明，只进日志：出问题时能看出当时模型想发的是什么
                val why = if (item.note.isBlank()) "" else "（说明：${item.note}）"
                Logger.i("Media", "已发送 ${item.kind} ${item.name}$why")
            } else {
                // 留在队列里等过期：删掉就没有现场可查了
                Logger.w("Media", "发送失败 ${item.kind} ${item.name}（留在队列待过期）")
            }
        }
    }

    /** 记录该会话已回复，用于冷却判断 */
    private fun markCooldown(bot: Config.Bot, ev: BotClient.Event) {
        CooldownGate.markReplied(bot.id, ev)
    }
}
