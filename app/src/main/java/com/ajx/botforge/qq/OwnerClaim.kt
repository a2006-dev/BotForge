package com.ajx.botforge.qq

import com.ajx.botforge.data.AuthStore
import com.ajx.botforge.data.Logger
import com.ajx.botforge.ui.text.Txt

object OwnerClaim {
    private val pending = java.util.concurrent.ConcurrentHashMap<String, String>()

    private val SELF = listOf(
        "认我做主人",
        "认我当主人",
        "你的主人是我",
        "我就是你主人",
        "我就是主人",
        "当你主人",
        "成为你的主人"
    )

    private val NAME_LEAD = listOf("叫我", "我叫", "名字叫", "名字是", "叫做", "叫")

    private val ASK = listOf("谁", "什么", "怎么", "哪", "为什么", "吗", "么")

    private fun stripLead(s: String): Pair<Boolean, String> {
        for (k in SELF) {
            if (s.contains(k)) {
                val after = s.substring(s.indexOf(k) + k.length).trim()
                return true to after
            }
        }
        return false to s
    }

    private fun nameOf(rest: String): String? {
        var tail = rest.trimStart(' ', '　')
        if (tail.isEmpty()) return ""
        if (tail.startsWith("，") || tail.startsWith(",") || tail.startsWith("、")) {
            tail = tail.substring(1).trimStart(' ', '　')
            if (tail.isEmpty()) return ""
        }
        for (k in NAME_LEAD) {
            if (tail.startsWith(k)) {
                return tail.substring(k.length).trim()
            }
        }
        return ""
    }

    fun detect(raw: String): String? {
        val text = SelfIntro.clean(raw)
        if (text.isEmpty() || text.length > 60) return null
        for (a in ASK) {
            if (text.contains(a)) return null
        }
        val (hit, rest) = stripLead(text)
        if (!hit) return null
        return nameOf(rest)
    }

    /**
     * 直接发验证码完成绑定。
     *
     * 斜杠命令已全部下线，这是唯一的绑定入口：用户在 APP 的「主人绑定」页生成 8 位码，
     * 然后把码发给机器人。码一次性、5 分钟有效，且只有发码的这个人会成为主人 ——
     * 这一步不能交给 AI 代劳，否则等于让模型替用户点同意。
     */
    private fun bindByCode(botId: String, userOpenId: String, raw: String): String? {
        if (AuthStore.hasOwner) return null
        val p = AuthStore.pendingCode() ?: return null
        if (p.botId.isNotEmpty() && p.botId != botId) return null
        // 先判断像不像验证码，再消费。
        //
        // consumeCode 一旦匹配就清掉码，不能拿每条普通消息去试：
        // 别人随口一句话如果正好撞上，码就被烧掉了。所以先做等长同字符集校验。
        val guess = raw.trim().uppercase().replace(" ", "").replace("　", "")
        if (guess.length != p.code.length) return null
        if (!guess.all { it in "ABCDEFGHJKMNPQRSTUVWXYZ23456789" }) return null
        val hit = AuthStore.consumeCode(guess).getOrNull() ?: return null
        Logger.i("Owner", "code accepted, bot=" + hit.botId.ifEmpty { "-" })
        val name = pending.remove(userOpenId).orEmpty()
        val r = AuthStore.bindOwner(userOpenId, name)
        if (r.isFailure) return Txt.PROMPT_FACT_OWNER_TAKEN
        return String.format(Txt.PROMPT_FACT_OWNER_FMT, name.ifBlank { Txt.OWNER_CALL_NAME })
    }

    fun apply(
        botId: String,
        groupOpenId: String,
        userOpenId: String,
        raw: String
    ): String? {
        bindByCode(botId, userOpenId, raw)?.let { return it }
        val name = detect(raw) ?: return null
        val who = name.trim()
        if (who.isEmpty()) return Txt.PROMPT_FACT_OWNER_NEED_NAME
        val clean = SelfIntro.normalize(who)
        if (clean == null) return Txt.PROMPT_FACT_OWNER_NEED_NAME
        if (AuthStore.hasOwner) {
            return if (AuthStore.ownerOpenId == userOpenId) {
                String.format(
                    Txt.PROMPT_FACT_OWNER_FMT,
                    AuthStore.ownerName.ifBlank { Txt.OWNER_CALL_NAME }
                )
            } else {
                Txt.PROMPT_FACT_OWNER_TAKEN
            }
        }
        pending[userOpenId] = clean
        Logger.i("Owner", "claim requested, awaiting app-issued code")
        return Txt.PROMPT_FACT_OWNER_NEED_CODE
    }
}
