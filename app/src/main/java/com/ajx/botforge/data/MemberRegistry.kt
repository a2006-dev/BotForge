package com.ajx.botforge.data

import android.content.SharedPreferences

object MemberRegistry {
    private const val KEY_PREFIX = "mem_reg_"

    private lateinit var sp: SharedPreferences

    fun init(prefs: SharedPreferences) {
        sp = prefs
    }

    data class Member(
        val botId: String,
        val groupOpenId: String,

        val memberOpenId: String,
        val firstSeenAt: Long,
        val lastSeenAt: Long,
        val messageCount: Int = 0,

        val note: String = "",

        /** QQ 官方昵称，来自群成员列表接口。可能为空：该接口仅白名单机器人可用。 */
        val nick: String = "",

        val leftAt: Long = 0L
    ) {
        fun shortId(): String = memberOpenId.takeLast(6)

        /** 人工备注优先，其次官方昵称，都没有才退回 openid 尾号。 */
        fun displayName(): String = when {
            note.isNotBlank() -> note
            nick.isNotBlank() -> nick
            else -> "成员 " + shortId()
        }

        fun hasLeft(): Boolean = leftAt > 0L
    }

    private fun key(botId: String) = KEY_PREFIX + botId

    fun noteMember(
        botId: String,
        groupOpenId: String,
        memberOpenId: String,
        now: Long = System.currentTimeMillis()
    ) {
        if (botId.isEmpty() || groupOpenId.isEmpty() || memberOpenId.isEmpty()) return
        val list = rawList(botId)
        val idx = list.indexOfFirst {
            it.groupOpenId == groupOpenId && it.memberOpenId == memberOpenId
        }
        val updated = if (idx >= 0) {
            val old = list[idx]
            list[idx] = old.copy(
                lastSeenAt = now,
                messageCount = old.messageCount + 1,
                leftAt = 0L
            )
            list
        } else {
            list + Member(
                botId = botId,
                groupOpenId = groupOpenId,
                memberOpenId = memberOpenId,
                firstSeenAt = now,
                lastSeenAt = now,
                messageCount = 1
            )
        }
        write(botId, updated)
    }

    fun markLeft(
        botId: String,
        groupOpenId: String,
        memberOpenId: String,
        now: Long = System.currentTimeMillis()
    ) {
        if (botId.isEmpty() || groupOpenId.isEmpty() || memberOpenId.isEmpty()) return
        val list = rawList(botId)
        val idx = list.indexOfFirst {
            it.groupOpenId == groupOpenId && it.memberOpenId == memberOpenId
        }
        val updated = if (idx >= 0) {
            list[idx] = list[idx].copy(leftAt = now)
            list
        } else {
            list + Member(
                botId = botId,
                groupOpenId = groupOpenId,
                memberOpenId = memberOpenId,
                firstSeenAt = now,
                lastSeenAt = now,
                messageCount = 0,
                leftAt = now
            )
        }
        write(botId, updated)
    }

    fun membersOf(botId: String, groupOpenId: String): List<Member> =
        rawList(botId)
            .filter { it.groupOpenId == groupOpenId }
            .sortedByDescending { it.lastSeenAt }

    fun member(botId: String, groupOpenId: String, memberOpenId: String): Member? =
        rawList(botId).firstOrNull {
            it.groupOpenId == groupOpenId && it.memberOpenId == memberOpenId
        }

    fun allMembers(botId: String): List<Member> =
        rawList(botId).sortedByDescending { it.lastSeenAt }

    fun setNote(
        botId: String,
        groupOpenId: String,
        memberOpenId: String,
        note: String
    ): Boolean {
        val list = rawList(botId)
        val idx = list.indexOfFirst {
            it.groupOpenId == groupOpenId && it.memberOpenId == memberOpenId
        }
        if (idx < 0) return false
        list[idx] = list[idx].copy(note = note.trim().replace("|", "｜").replace("\n", " "))
        write(botId, list)
        return true
    }

    fun setNick(
        botId: String,
        groupOpenId: String,
        memberOpenId: String,
        nick: String
    ): Boolean {
        val list = rawList(botId)
        val idx = list.indexOfFirst {
            it.groupOpenId == groupOpenId && it.memberOpenId == memberOpenId
        }
        if (idx < 0) return false
        val clean = nick.trim().replace("|", "｜").replace("\n", " ")
        if (list[idx].nick == clean) return true
        list[idx] = list[idx].copy(nick = clean)
        write(botId, list)
        return true
    }

    /** 批量写入昵称，只落一条盘。接口一次能回 30 条，逐条写会重复序列化整表。 */
    fun setNicks(
        botId: String,
        groupOpenId: String,
        pairs: Map<String, String>
    ) {
        if (pairs.isEmpty()) return
        val list = rawList(botId)
        var changed = false
        for ((mid, nick) in pairs) {
            val idx = list.indexOfFirst {
                it.groupOpenId == groupOpenId && it.memberOpenId == mid
            }
            if (idx < 0) continue
            val clean = nick.trim().replace("|", "｜").replace("\n", " ")
            if (clean.isEmpty() || list[idx].nick == clean) continue
            list[idx] = list[idx].copy(nick = clean)
            changed = true
        }
        if (changed) write(botId, list)
    }

    /**
     * 按名字找成员。
     *
     * 模型和用户都只会说「把小明禁言」，不会说 openid。这里按 备注 > 昵称 > 尾号
     * 的优先级匹配，重名时返回全部候选，让调用方决定而不是替用户猜。
     */
    fun findByName(botId: String, groupOpenId: String, query: String): List<Member> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val pool = rawList(botId).filter {
            it.groupOpenId == groupOpenId && !it.hasLeft()
        }
        val exact = pool.filter {
            it.note.equals(q, ignoreCase = true) ||
                it.nick.equals(q, ignoreCase = true) ||
                it.memberOpenId.equals(q, ignoreCase = true)
        }
        if (exact.isNotEmpty()) return exact
        val loose = pool.filter {
            (it.note.isNotEmpty() && it.note.contains(q, ignoreCase = true)) ||
                (it.nick.isNotEmpty() && it.nick.contains(q, ignoreCase = true)) ||
                it.memberOpenId.endsWith(q, ignoreCase = true)
        }
        return loose
    }

    fun removeMember(botId: String, groupOpenId: String, memberOpenId: String) {
        val list = rawList(botId).filterNot {
            it.groupOpenId == groupOpenId && it.memberOpenId == memberOpenId
        }
        write(botId, list)
    }

    fun clearGroup(botId: String, groupOpenId: String) {
        write(botId, rawList(botId).filterNot { it.groupOpenId == groupOpenId })
    }

    fun clear(botId: String) {
        sp.edit().remove(key(botId)).apply()
    }

    fun clearAll() {
        val edit = sp.edit()
        botIds().forEach { edit.remove(key(it)) }
        edit.apply()
    }

    private fun rawList(botId: String): MutableList<Member> {
        val raw = sp.getString(key(botId), "").orEmpty()
        if (raw.isEmpty()) return mutableListOf()
        val out = mutableListOf<Member>()
        for (line in raw.split("\n")) {
            if (line.isBlank()) continue
            val p = line.split("|")
            val gid = p.getOrNull(0)?.takeIf { it.isNotBlank() } ?: continue
            val mid = p.getOrNull(1)?.takeIf { it.isNotBlank() } ?: continue
            out.add(
                Member(
                    botId = botId,
                    groupOpenId = gid,
                    memberOpenId = mid,
                    firstSeenAt = p.getOrNull(2)?.toLongOrNull() ?: 0L,
                    lastSeenAt = p.getOrNull(3)?.toLongOrNull() ?: 0L,
                    messageCount = p.getOrNull(4)?.toIntOrNull() ?: 0,
                    note = p.getOrNull(5).orEmpty(),
                    // 旧格式第 6 列是 leftAt；新增 nick 后整体后移一位。
                    // 用列数判断，旧数据按老位置读，不会把时间戳当成昵称。
                    nick = if (p.size >= 8) p.getOrNull(6).orEmpty() else "",
                    leftAt = (
                        if (p.size >= 8) p.getOrNull(7) else p.getOrNull(6)
                        )?.toLongOrNull() ?: 0L
                )
            )
        }
        return out
    }

    private fun write(botId: String, list: List<Member>) {
        val text = list.joinToString("\n") { m ->
            listOf(
                m.groupOpenId,
                m.memberOpenId,
                m.firstSeenAt.toString(),
                m.lastSeenAt.toString(),
                m.messageCount.toString(),
                m.note,
                m.nick,
                m.leftAt.toString()
            ).joinToString("|")
        }
        sp.edit().putString(key(botId), text).apply()
    }

    private fun botIds(): List<String> =
        sp.all.keys
            .filter { it.startsWith(KEY_PREFIX) }
            .map { it.removePrefix(KEY_PREFIX) }
}
