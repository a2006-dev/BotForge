package com.ajx.botforge.qq

import com.ajx.botforge.ai.tool.AskGate
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import com.ajx.botforge.ui.text.Txt

object ReplySender {

    private const val GAP_MS = 450L

    /**
     * QQ 按 (msg_id, msg_seq) 去重，同一条用户消息下的所有发送共用一个键空间。
     * 之前每个调用点各自从 1 开始数，第二条必然撞车（40054005 消息被去重）。
     * 这里按 msg_id 统一发号，任何发送都先取下一个序号。
     */
    private val seqs = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger>()

    /** 公开取号：同一条用户消息下所有出站发送都要经过它。 */
    fun allocSeq(msgId: String?): Int = nextSeq(msgId)

    private fun nextSeq(msgId: String?): Int {
        if (msgId.isNullOrEmpty()) return 1
        if (seqs.size > 256) seqs.clear()
        return seqs.getOrPut(msgId) { java.util.concurrent.atomic.AtomicInteger(1) }.getAndIncrement()
    }

    fun reply(bot: Config.Bot, ev: BotClient.Event, text: String, seqStart: Int = 0): Int =
        deliver(
            bot, ev, MessageSplitter.split(text),
            gapMs = 0L,
            seqStart = seqStart
        )

    /**
     * 模型说的话走这条：太长就按句断开，像人打字那样分几条发，中间停一下。
     * 系统文案（帮助、报错）仍走 reply，不该被切成好几段。
     */
    fun replyNatural(bot: Config.Bot, ev: BotClient.Event, text: String): Int {
        val chunks = if (Config.naturalTone) {
            MessageSplitter.splitNatural(text).flatMap { MessageSplitter.split(it) }
        } else {
            MessageSplitter.split(text)
        }
        return deliver(bot, ev, chunks, gapMs = if (chunks.size > 1) GAP_MS else 0L)
    }

    private fun deliver(
        bot: Config.Bot,
        ev: BotClient.Event,
        chunks: List<String>,
        gapMs: Long,
        seqStart: Int = 0
    ): Int {
        // seqStart=0 表示走统一分配，调用方不用关心序号
        var seq = if (seqStart > 0) seqStart else 0
        var sent = 0
        chunks.forEachIndexed { index, c ->
            if (index > 0 && gapMs > 0) {
                try {
                    Thread.sleep(gapMs)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                }
            }
            try {
                val mid = ev.messageId.ifEmpty { null }
                val use = if (seq > 0) seq else nextSeq(mid)
                val ok = when (ev.scene) {
                    "group" -> QqApi.sendGroup(bot, ev.groupOpenId, c, mid, use)
                    "c2c" -> QqApi.sendC2C(bot, ev.userOpenId, c, mid, use)
                    else -> false
                }
                if (ok) sent++
                seq++
            } catch (e: Exception) {
                Logger.w("Msg", "发送失败: ${e.message}")
            }
        }
        return sent
    }

    fun sendAskCardIfAny(
        bot: Config.Bot,
        ev: BotClient.Event,
        roundStart: Long,
        seq: Int
    ) {
        val p = runCatching {
            AskGate.latestCreatedSince(
                roundStart,
                AskGate.sessionKey(ev.scene, ev.userOpenId, ev.groupOpenId)
            )
        }.getOrNull() ?: return
        sendAskCardNow(bot, ev, p, seq)
    }

    fun sendAskCardNow(
        bot: Config.Bot,
        ev: BotClient.Event,
        p: AskGate.Pending,
        seq: Int = 1
    ): Boolean {
        val target = when (ev.scene) {
            "group" -> ev.groupOpenId
            "c2c" -> ev.userOpenId
            else -> return false
        }
        if (target.isEmpty()) return false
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
        return ok
    }

    fun sendMediaIfAny(
        bot: Config.Bot,
        ev: BotClient.Event,
        roundStart: Long,
        seq: Int
    ): Int {
        val to = MediaOutbox.Recipient.of(ev.scene, ev.userOpenId, ev.groupOpenId) ?: return 0
        val target = when (ev.scene) {
            "group" -> ev.groupOpenId
            "c2c" -> ev.userOpenId
            else -> return 0
        }
        if (target.isEmpty()) return 0
        val items = runCatching {
            MediaOutbox.claimAllFor(to, bot.id, roundStart, ev.messageId)
        }.getOrElse {
            Logger.w("Media", "认领待发队列失败: ${it.message}")
            return 0
        }
        if (items.isEmpty()) return 0
        Logger.i(
            "Media",
            "本轮认领 ${items.size} 个，接收方 ${ev.scene}:$target，roundStart=$roundStart，msg_seq 起点 $seq"
        )
        val msgId = ev.messageId.ifEmpty { null }
        var index = 0
        var sent = 0
        var failedName = ""
        var failedReason = ""
        for (item in items) {
            index++
            val failure = try {
                val bytes = item.file.readBytes()
                val ok = when (item.kind) {
                    MediaOutbox.Kind.IMAGE ->
                        QqApi.sendImage(bot, ev.scene, target, item.name, bytes, msgId, allocSeq(msgId))
                    MediaOutbox.Kind.FILE ->
                        QqApi.sendFile(bot, ev.scene, target, item.name, bytes, msgId, allocSeq(msgId))
                }
                if (ok) null else Txt.MEDIA_FAIL_REJECTED
            } catch (e: Exception) {
                e.javaClass.simpleName + ": " + (e.message ?: Txt.MEDIA_FAIL_NO_REASON)
            }
            if (failure == null) {
                MediaOutbox.markSent(item)
                sent++
                val why = if (item.note.isBlank()) "" else "（说明：${item.note}）"
                Logger.i("Media", "已发送 ${item.kind} ${item.name}$why")
            } else {
                MediaOutbox.markFailed(item, failure)
                if (failedName.isEmpty()) {
                    failedName = item.name
                    failedReason = failure
                }
                Logger.w(
                    "Media",
                    String.format(Txt.MEDIA_SEND_FAIL_LOG_FMT, item.kind.name, item.name, failure)
                )
            }
        }
        if (failedName.isNotEmpty()) {
            index++
            val notice = String.format(Txt.MEDIA_FAIL_NOTICE_FMT, failedName, failedReason)
            val told = runCatching {
                when (ev.scene) {
                    "group" -> QqApi.sendGroup(bot, target, notice, msgId, allocSeq(msgId))
                    "c2c" -> QqApi.sendC2C(bot, target, notice, msgId, allocSeq(msgId))
                    else -> false
                }
            }.getOrDefault(false)
            if (told) {
                Logger.i("Media", "已在本轮会话提示附件发送失败：$failedName")
            } else {
                Logger.w("Media", "附件发送失败提示也没发出去：$failedName（$failedReason）")
            }
        }
        return sent
    }
}