package com.ajx.botforge.qq

import com.ajx.botforge.data.Config

/**
 * 群消息判定层：只回答“这条要不要回、为什么”，不发消息也不写记忆。
 * 收集（进上下文）由 MessageHandler 在调用本类之前完成，两条路互不影响。
 */
object GroupGate {

    enum class Reason(val code: String, val note: String) {
        AT_ME("at-me", "被 @ 了"),
        QUIET_HOURS("quiet-hours", "在静音时段"),
        OTHER_MENTIONS("other-mentions", "这条在 @ 别人"),
        SAMPLED_OUT("sampled-out", "掷骰未中"),
        SAMPLED_IN("sampled-in", "掷骰命中"),
        ALWAYS("always", "全量回复");
    }

    data class Decision(val reply: Boolean, val reason: Reason)

    private const val SAMPLE_BASE = 1000

    /**
     * @param atMe 这条消息是否 @ 了机器人（由事件类型判定，不看正文）
     * @param mentionsOther 正文里 @ 了别的成员
     * @param roll 0..999 的掷骰结果，调用方提供以便测试
     */
    fun decide(
        cfg: Config.GroupCfg?,
        atMe: Boolean,
        mentionsOther: Boolean,
        hour: Int,
        minute: Int,
        roll: Int
    ): Decision {
        if (atMe) return Decision(true, Reason.AT_ME)
        if (cfg == null) return Decision(true, Reason.ALWAYS)
        if (cfg.inQuietRange(hour, minute)) return Decision(false, Reason.QUIET_HOURS)
        if (mentionsOther) return Decision(false, Reason.OTHER_MENTIONS)
        val chance = cfg.replyChanceSane
        if (chance <= 0) return Decision(false, Reason.SAMPLED_OUT)
        if (chance >= 100) return Decision(true, Reason.ALWAYS)
        return if (roll % SAMPLE_BASE < chance * SAMPLE_BASE / 100) {
            Decision(true, Reason.SAMPLED_IN)
        } else {
            Decision(false, Reason.SAMPLED_OUT)
        }
    }

    // ---- 回完一句之后的冷却，避免连着刷 ----

    private val lastReply = java.util.concurrent.ConcurrentHashMap<String, Long>()

    fun markReplied(key: String, now: Long = System.currentTimeMillis()) {
        if (lastReply.size > 512) lastReply.clear()
        lastReply[key] = now
    }

    fun repliedRecently(key: String, windowMs: Int, now: Long = System.currentTimeMillis()): Boolean {
        if (windowMs <= 0) return false
        val last = lastReply[key] ?: return false
        return now - last < windowMs
    }
}
