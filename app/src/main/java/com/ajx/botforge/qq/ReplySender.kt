package com.ajx.botforge.qq

import com.ajx.botforge.ai.tool.AskGate
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger

object ReplySender {

    fun reply(bot: Config.Bot, ev: BotClient.Event, text: String): Int {
        val chunks = MessageSplitter.split(text)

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

    fun sendMediaIfAny(
        bot: Config.Bot,
        ev: BotClient.Event,
        roundStart: Long,
        seq: Int
    ) {

        val to = MediaOutbox.Recipient.of(ev.scene, ev.userOpenId, ev.groupOpenId) ?: return
        val items = runCatching { MediaOutbox.pendingFor(to, roundStart) }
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

                val why = if (item.note.isBlank()) "" else "（说明：${item.note}）"
                Logger.i("Media", "已发送 ${item.kind} ${item.name}$why")
            } else {

                Logger.w("Media", "发送失败 ${item.kind} ${item.name}（留在队列待过期）")
            }
        }
    }
}
