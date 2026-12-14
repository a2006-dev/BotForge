package com.ajx.botforge.qq

import android.content.Context
import com.ajx.botforge.ai.Tts
import com.ajx.botforge.ai.TtsCloud
import com.ajx.botforge.ai.tool.AskGate
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import com.ajx.botforge.ui.text.Txt

object ReplySender {
    private const val GAP_MS = 450L

    const val QUOTA_MAX = 5

    private const val TTL_MS = 10 * 60_000L

    private val seqs = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger>()

    private val quota = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger>()

    fun quotaUsed(msgId: String): Int = if (msgId.isEmpty()) 0 else quota[msgId]?.get() ?: 0

    fun quotaLeft(msgId: String): Int = (QUOTA_MAX - quotaUsed(msgId)).coerceAtLeast(0)

    private val quotaAt = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private fun consumeQuota(msgId: String): Boolean {
        if (msgId.isEmpty()) return true
        val now = System.currentTimeMillis()
        if (quota.size > 256) {
            val it = quota.keys.iterator()
            while (it.hasNext()) {
                val k = it.next()
                if (now - (quotaAt[k] ?: 0L) > TTL_MS) {
                    it.remove()
                    quotaAt.remove(k)
                }
            }
        }
        quotaAt[msgId] = now
        val c = quota.getOrPut(msgId) { java.util.concurrent.atomic.AtomicInteger() }
        if (c.get() >= QUOTA_MAX) return false
        c.incrementAndGet()
        return true
    }

    fun allocSeq(msgId: String?): Int = nextSeq(msgId)

    private val seqAt = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private fun nextSeq(msgId: String?): Int {
        if (msgId.isNullOrEmpty()) return 1
        val now = System.currentTimeMillis()
        if (seqs.size > 256) pruneExpired(now)
        seqAt[msgId] = now
        return seqs.getOrPut(msgId) { java.util.concurrent.atomic.AtomicInteger(1) }.getAndIncrement()
    }

    private fun pruneExpired(now: Long) {
        val it = seqs.keys.iterator()
        while (it.hasNext()) {
            val k = it.next()
            val at = seqAt[k] ?: 0L
            if (now - at > TTL_MS) {
                it.remove()
                seqAt.remove(k)
            }
        }
    }

    private val voiceWorker = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "voice-sender").also { it.isDaemon = true }
    }

    fun sendVoiceIfEnabled(ctx: Context, bot: Config.Bot, ev: BotClient.Event, text: String) {
        if (ev.scene == "group") {
            val g = bot.groups.firstOrNull { it.groupOpenId == ev.groupOpenId }
            if (g == null || !g.voiceEnabled) return
        }
        if (!Config.voiceReplyEnabled) return
        val clean = text.replace(Regex("[\r\n]+"), " ")
            .replace(Regex("[*`#>~|\\[\\]]"), "")
            .trim()
        if (clean.isEmpty()) return
        if (clean.length > Config.voiceReplyMaxChars) {
            Logger.i("Voice", "跳过语音：文本 ${clean.length} 字超过上限 ${Config.voiceReplyMaxChars}")
            return
        }
        voiceWorker.execute {
            val begin = System.currentTimeMillis()
            var err = ""
            val cloud = Config.ttsBackend == "cloud"
            var accountName = ""
            val bytes = if (cloud) {
                val accounts = Config.enabledTtsAccounts()
                val active = accounts.firstOrNull { it.id == Config.ttsActiveAccountId }
                    ?: accounts.firstOrNull()
                if (active == null) {
                    Logger.w("Voice", "语音合成失败：没有启用的 BreezeBlue 账号")
                    return@execute
                }
                accountName = active.name
                TtsCloud.synth(active, clean) { err = it }
            } else {
                Tts.synth(ctx, clean) { err = it }
            }
            if (bytes == null) {
                Logger.w("Voice", "语音合成失败：$err")
                return@execute
            }
            val synthMs = System.currentTimeMillis() - begin
            val target = when (ev.scene) {
                "group" -> ev.groupOpenId
                "c2c" -> ev.userOpenId
                else -> return@execute
            }
            if (target.isEmpty()) return@execute

            if (!consumeQuota(ev.messageId)) {
                Logger.w("Voice", "本条消息已回满 $QUOTA_MAX 条，语音不再发")
                return@execute
            }
            val name = "reply-${bot.name}.wav"
            val ok = runCatching {
                QqApi.sendVoice(bot, ev.scene, target, name, bytes, ev.messageId.ifEmpty { null }, allocSeq(ev.messageId))
            }.getOrElse { e ->
                Logger.w("Voice", "语音发送异常：${e.javaClass.simpleName}: ${e.message}")
                false
            }
            val totalMs = System.currentTimeMillis() - begin
            Logger.i(
                "Voice",
                if (ok) "语音已发 ${clean.length} 字 / ${bytes.size} 字节，" +
                    (if (cloud) "云端[$accountName]" else "本地") + "合成 ${synthMs}ms，合计 ${totalMs}ms"
                else "语音发送失败，合成 ${synthMs}ms"
            )
        }
    }

    /**
     * 是否该用引用回复。
     *
     * 只处理群聊被 @ 的情况：QQ 官方的 message_reference 在被动回复里生效，
     * 主动发消息（没有 msg_id）时引用会被服务端忽略，所以这里必须先有 messageId。
     */
    private fun quoteWanted(ev: BotClient.Event): Boolean =
        Config.replyByQuote && ev.scene == "group" && ev.atMe && ev.messageId.isNotEmpty()

    fun reply(bot: Config.Bot, ev: BotClient.Event, text: String, seqStart: Int = 0): Int =
        deliver(
            bot, ev, MessageSplitter.split(text),
            gapMs = 0L,
            seqStart = seqStart
        )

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
        var seq = if (seqStart > 0) seqStart else 0
        var sent = 0
        val budget = if (ev.messageId.isEmpty()) chunks.size else quotaLeft(ev.messageId)
        if (budget <= 0) {
            Logger.w("Msg", "本条消息已回满 $QUOTA_MAX 条，剩下的不再发")
            return 0
        }
        chunks.take(budget).forEachIndexed { index, c ->
            if (index > 0 && gapMs > 0) {
                try {
                    Thread.sleep(gapMs)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                }
            }
            try {
                consumeQuota(ev.messageId)
                val mid = ev.messageId.ifEmpty { null }
                val use = if (seq > 0) seq else nextSeq(mid)
                // 引用只挂在第一条上：每条都引用会把整屏刷成引用块。
                val quote = if (index == 0 && quoteWanted(ev)) mid else null
                val ok = when (ev.scene) {
                    "group" -> QqApi.sendGroup(bot, ev.groupOpenId, c, mid, use, quote)
                    "c2c" -> QqApi.sendC2C(bot, ev.userOpenId, c, mid, use)
                    else -> false
                }
                if (ok) sent++
                seq++
            } catch (e: Exception) {
                Logger.w("Msg", "发送失败：${e.message}")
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
        if (!consumeQuota(ev.messageId)) {
            Logger.w("Msg", "本条消息已回满 $QUOTA_MAX 条，确认卡片不再发")
            return false
        }
        val ok = runCatching {
            QqApi.sendAskCard(bot, ev.scene, target, md, plain, p.code, msgId, seq + 1)
        }.getOrDefault(false)
        if (ok) {
            Logger.i("Msg", "已发送确认卡片：${p.toolName} code=${p.code}")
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
            Logger.w("Media", "认领待发队列失败：${it.message}")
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
            if (!consumeQuota(ev.messageId)) {
                Logger.w("Media", "本条消息已回满 $QUOTA_MAX 条，附件留在队列里下轮再发")
                break
            }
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
