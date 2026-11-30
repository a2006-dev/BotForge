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

        val leftAt: Long = 0L
    ) {

        fun shortId(): String = memberOpenId.takeLast(6)

        fun displayName(): String =
            if (note.isNotBlank()) note else "成员 " + shortId()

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
                    leftAt = p.getOrNull(6)?.toLongOrNull() ?: 0L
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
