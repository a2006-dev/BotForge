package com.ajx.botforge.qq

import com.ajx.botforge.data.AuthStore
import com.ajx.botforge.data.Logger
import com.ajx.botforge.ui.text.Txt

object OwnerClaim {

    private val pending = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun lastClaimName(userOpenId: String): String {
        return pending.remove(userOpenId).orEmpty()
    }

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

    fun apply(
        botId: String,
        groupOpenId: String,
        userOpenId: String,
        raw: String
    ): String? {
        val name = detect(raw) ?: return null
        val who = name.trim()
        if (who.isEmpty()) return Txt.OWNER_NEED_NAME
        val clean = SelfIntro.normalize(who)
        if (clean == null) return Txt.OWNER_NEED_NAME
        if (AuthStore.hasOwner) {
            return if (AuthStore.ownerOpenId == userOpenId) {
                String.format(Txt.OWNER_EXISTS_SELF_FMT, AuthStore.ownerName.ifBlank { Txt.OWNER_CALL_NAME })
            } else {
                Txt.OWNER_EXISTS_OTHER
            }
        }
        pending[userOpenId] = clean
        Logger.i("Owner", "claim requested, awaiting app-issued code")
        return Txt.OWNER_ASK_APP_ONLY + "\n" + Txt.OWNER_ASK_HINT
    }

}
