package com.ajx.botforge.qq

import com.ajx.botforge.data.Logger
import com.ajx.botforge.data.MemberRegistry
import com.ajx.botforge.ui.text.Txt

object SelfIntro {
    private const val SCAN_MAX = 40

    private val AT_ANGLE = Regex("<@[!&]?[^>]{0,64}>")
    private val SPACES = Regex("[\\s　]+")
    private val EDGE = Regex("^[\\s　\\p{Punct}、。，：]+|[\\s　\\p{Punct}、。，：]+$")

    private val SELF = listOf(
        "我叫",
        "叫我",
        "我的名字是",
        "我名字叫",
        "我名字是",
        "我这边是",
        "这里是",
        "我是"
    )

    private val TAIL = listOf(
        "好不好", "行不行",
        "告诉你", "告诉我", "记住", "记一下", "记下", "记着",
        "别忘了", "别忘", "好吗", "行吗", "可以吗",
        "啊", "呀", "哦", "嗯", "好", "吧", "了", "哈"
    )

    private val RESERVED = setOf(
        "主人", "管理员", "群主", "群管", "群友",
        "用户", "机器人", "助手", "小助手", "系统", "官方",
        "我", "你", "他", "她"
    )

    private const val BAD_HEAD = "不没别否真太就才也都还又要想会能很挺最更再已经确实当然果然"

    private val ASK = listOf(
        "谁", "什么", "怎么", "哪", "为什么",
        "干吗", "干什么", "为啥", "多少", "几"
    )

    fun clean(raw: String): String {
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '[' || ch == '\uff3b') {
                val close = if (ch == '[') ']' else '\uff3d'
                val end = raw.indexOf(close, i + 1)
                if (end > i && raw.substring(i + 1, end).startsWith("CQ:at")) {
                    sb.append(' ')
                    i = end + 1
                    continue
                }
            }
            if (ch == '<') {
                val m = AT_ANGLE.find(raw, i)
                if (m != null && m.range.first == i) {
                    sb.append(' ')
                    i = m.range.last + 1
                    continue
                }
            }
            if (ch == '@') {
                var j = i + 1
                while (j < raw.length && !raw[j].isWhitespace()) j++
                sb.append(' ')
                i = j
                continue
            }
            sb.append(ch)
            i++
        }
        return sb.toString().replace(SPACES, " ").trim()
    }

    private fun stripTail(src: String): String {
        var out = src
        var changed = true
        while (changed) {
            changed = false
            for (t in TAIL) {
                if (out.length > t.length && out.endsWith(t)) {
                    out = out.substring(0, out.length - t.length).trim()
                    changed = true
                }
            }
        }
        return out
    }

    fun extract(raw: String): String? {
        val text = clean(raw)
        if (text.isEmpty() || text.length > SCAN_MAX) return null
        for (k in SELF) {
            if (!text.startsWith(k)) continue
            val rest = text.substring(k.length).trim()
            if (rest.isEmpty()) return null
            val name = stripTail(rest).replace(EDGE, "").trim()
            if (name.isEmpty()) return null
            if (BAD_HEAD.indexOf(name[0]) >= 0) return null
            return normalize(name)
        }
        return null
    }

    fun normalize(raw: String): String? {
        val s = raw.replace("|", "｜").replace(SPACES, " ").trim()
        if (s.isEmpty()) return null
        if (s.length > Txt.ALIAS_MAX) return null
        if (s in RESERVED) return null
        for (a in ASK) {
            if (s.contains(a)) return null
        }
        return s
    }

    /**
     * 记下发言者名字，返回「刚做了什么」这件事本身，不返回给用户看的话。
     *
     * 措辞交给 AI：框架只负责把备注名写进 MemberRegistry，然后告诉模型这条事实，
     * 由模型按人设和当前语气决定怎么回应。这样就不会出现「不管上下文，永远同一句」。
     */
    fun apply(
        botId: String,
        groupOpenId: String,
        memberOpenId: String,
        raw: String
    ): String? {
        val name = extract(raw) ?: return null
        var ok = MemberRegistry.setNote(botId, groupOpenId, memberOpenId, name)
        if (!ok) {
            MemberRegistry.noteMember(botId, groupOpenId, memberOpenId)
            ok = MemberRegistry.setNote(botId, groupOpenId, memberOpenId, name)
        }
        if (!ok) return null
        Logger.i("Alias", "remember speaker alias, chars=" + name.length)
        return String.format(Txt.PROMPT_FACT_ALIAS_FMT, name)
    }
}
