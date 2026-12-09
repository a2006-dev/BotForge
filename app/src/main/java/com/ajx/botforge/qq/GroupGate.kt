package com.ajx.botforge.qq

import com.ajx.botforge.data.Config

object GroupGate {
    enum class Reason(val code: String, val note: String) {
        AT_ME("at-me", "被 @ 了"),
        QUIET_HOURS("quiet-hours", "在静音时段"),
        OTHER_MENTIONS("other-mentions", "这条在 @ 别人"),
        SAMPLED_OUT("sampled-out", "掷骰未中"),
        SAMPLED_IN("sampled-in", "掷骰命中"),
        ALWAYS("always", "全量回复"),
        GROUP_DISABLED("group-disabled", "群未启用"),
        REQUIRE_AT("require-at", "本群只接 @"),
        SPACING("spacing", "刚回过一句"),
        MUTED("muted", "只听不说");
    }

    data class Decision(val reply: Boolean, val reason: Reason)

    private const val SAMPLE_BASE = 1000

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
        if (chance <= 0) return Decision(false, Reason.MUTED)
        if (chance >= 100) return Decision(true, Reason.ALWAYS)
        return if (roll % SAMPLE_BASE < chance * SAMPLE_BASE / 100) {
            Decision(true, Reason.SAMPLED_IN)
        } else {
            Decision(false, Reason.SAMPLED_OUT)
        }
    }

    data class Outcome(
        val at: Long,
        val count: Int,
        val reason: Reason
    )

    private val lastOutcome = java.util.concurrent.ConcurrentHashMap<String, Outcome>()

    private const val OUTCOME_MERGE_MS = 60_000L

    fun noteOutcome(key: String, count: Int, reason: Reason, now: Long = System.currentTimeMillis()) {
        if (lastOutcome.size > 256) lastOutcome.clear()
        val prev = lastOutcome[key]
        if (prev != null && prev.reason == reason && now - prev.at < OUTCOME_MERGE_MS) {
            lastOutcome[key] = prev.copy(at = now, count = prev.count + count)
            return
        }
        lastOutcome[key] = Outcome(now, count, reason)
    }

    fun lastOutcomeOf(key: String): Outcome? = lastOutcome[key]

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
