package com.ajx.botforge.data

import android.content.SharedPreferences

object GroupRegistry {
    private const val KEY_PREFIX = "grp_reg_"

    enum class Membership {
        JOINED,
        LEFT,
        UNKNOWN
    }

    enum class Toggle {
        ON,
        OFF,
        UNKNOWN
    }

    enum class Source {
        GROUP_ADD_ROBOT,
        GROUP_DEL_ROBOT,
        GROUP_MESSAGE,
        MANUAL,
        UNKNOWN
    }

    private lateinit var sp: SharedPreferences

    fun init(prefs: SharedPreferences) {
        sp = prefs
    }

    data class SeenGroup(
        val botId: String,
        val groupOpenId: String,

        val firstSeenAt: Long,

        val lastSeenAt: Long,

        val lastUserOpenId: String = "",

        val messageCount: Int = 0,

        val membership: Membership = Membership.UNKNOWN,

        val source: Source = Source.UNKNOWN,

        val opMemberOpenId: String = "",

        val alias: String = "",

        val allMsg: Toggle = Toggle.UNKNOWN
    ) {
        fun shortId(): String = groupOpenId.takeLast(6)

        fun displayName(): String = alias.ifBlank { "群 " + shortId() }

        fun hasLeft(): Boolean = membership == Membership.LEFT
    }

    private fun key(botId: String) = KEY_PREFIX + botId

    fun noteGroupEvent(
        botId: String,
        groupOpenId: String,
        userOpenId: String,
        now: Long = System.currentTimeMillis()
    ) {
        if (!canRecord(botId, groupOpenId)) return
        val list = rawList(botId)
        val idx = list.indexOfFirst { it.groupOpenId == groupOpenId }
        val updated = if (idx >= 0) {
            list[idx] = applyMessage(list[idx], userOpenId, now)
            list
        } else {
            list + SeenGroup(
                botId = botId,
                groupOpenId = groupOpenId,
                firstSeenAt = now,
                lastSeenAt = now,
                lastUserOpenId = userOpenId,
                messageCount = 1,
                source = Source.GROUP_MESSAGE
            )
        }
        write(botId, updated)
    }

    fun noteMembership(
        botId: String,
        groupOpenId: String,
        membership: Membership,
        source: Source,
        opMemberOpenId: String,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        val list = rawList(botId)
        val idx = list.indexOfFirst { it.groupOpenId == groupOpenId }
        val old = if (idx >= 0) list[idx] else null
        val updated = eventRecord(
            old = old,
            botId = botId,
            groupOpenId = groupOpenId,
            membership = membership,
            source = source,
            opMemberOpenId = opMemberOpenId,
            now = now
        ) ?: return false
        if (idx >= 0) {
            list[idx] = updated
        } else {
            list.add(updated)
        }
        write(botId, list)
        return true
    }

    fun noteAllMsg(
        botId: String,
        groupOpenId: String,
        on: Boolean,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        if (!canRecord(botId, groupOpenId)) return false
        val list = rawList(botId)
        val idx = list.indexOfFirst { it.groupOpenId == groupOpenId }
        val toggle = if (on) Toggle.ON else Toggle.OFF
        if (idx >= 0) {
            list[idx] = list[idx].copy(allMsg = toggle)
        } else {
            list.add(
                SeenGroup(
                    botId = botId,
                    groupOpenId = groupOpenId,
                    firstSeenAt = now,
                    lastSeenAt = now,
                    allMsg = toggle
                )
            )
        }
        write(botId, list)
        return true
    }

    fun membershipOf(botId: String, groupOpenId: String): Membership =
        rawList(botId)
            .firstOrNull { it.groupOpenId == groupOpenId }
            ?.membership
            ?: Membership.UNKNOWN

    fun groupsOf(botId: String): List<SeenGroup> =
        rawList(botId).sortedByDescending { it.lastSeenAt }

    fun allGroups(): List<SeenGroup> =
        botIds().flatMap { groupsOf(it) }.sortedByDescending { it.lastSeenAt }

    fun botIds(): List<String> =
        sp.all.keys
            .filter { it.startsWith(KEY_PREFIX) }
            .map { it.removePrefix(KEY_PREFIX) }

    fun removeGroup(botId: String, groupOpenId: String) {
        val list = rawList(botId).filterNot { it.groupOpenId == groupOpenId }
        write(botId, list)
    }

    fun setAlias(botId: String, groupOpenId: String, alias: String) {
        val list = rawList(botId)
        val idx = list.indexOfFirst { it.groupOpenId == groupOpenId }
        if (idx < 0) return
        list[idx] = list[idx].copy(alias = alias.trim().take(40))
        write(botId, list)
    }

    fun clear(botId: String) {
        sp.edit().remove(key(botId)).apply()
    }

    fun clearAll() {
        val edit = sp.edit()
        botIds().forEach { edit.remove(key(it)) }
        edit.apply()
    }

    internal fun canRecord(botId: String, groupOpenId: String): Boolean =
        botId.isNotEmpty() && groupOpenId.isNotEmpty()

    internal fun eventRecord(
        old: SeenGroup?,
        botId: String,
        groupOpenId: String,
        membership: Membership,
        source: Source,
        opMemberOpenId: String,
        now: Long
    ): SeenGroup? {
        if (!canRecord(botId, groupOpenId)) return null
        if (old == null) {
            return SeenGroup(
                botId = botId,
                groupOpenId = groupOpenId,
                firstSeenAt = now,
                lastSeenAt = now,
                membership = membership,
                source = source,
                opMemberOpenId = opMemberOpenId
            )
        }
        return old.copy(
            membership = membership,
            source = source,
            opMemberOpenId = opMemberOpenId,
            lastSeenAt = now
        )
    }

    internal fun applyMessage(old: SeenGroup, userOpenId: String, now: Long): SeenGroup =
        old.copy(
            lastSeenAt = now,
            lastUserOpenId = userOpenId,
            messageCount = old.messageCount + 1
        )

    internal fun encode(g: SeenGroup): String =
        listOf(
            g.groupOpenId,
            g.firstSeenAt.toString(),
            g.lastSeenAt.toString(),
            g.messageCount.toString(),
            g.lastUserOpenId,
            g.membership.name,
            g.source.name,
            g.opMemberOpenId,
            g.alias.replace("|", "｜").replace("\n", " "),
            g.allMsg.name
        ).joinToString("|")

    internal fun decode(botId: String, line: String): SeenGroup? {
        if (line.isBlank()) return null
        val p = line.split("|")
        val gid = p.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return null
        return SeenGroup(
            botId = botId,
            groupOpenId = gid,
            firstSeenAt = p.getOrNull(1)?.toLongOrNull() ?: 0L,
            lastSeenAt = p.getOrNull(2)?.toLongOrNull() ?: 0L,
            messageCount = p.getOrNull(3)?.toIntOrNull() ?: 0,
            lastUserOpenId = p.getOrNull(4).orEmpty(),
            membership = p.getOrNull(5)?.let { name ->
                Membership.values().firstOrNull { it.name == name }
            } ?: Membership.UNKNOWN,
            source = p.getOrNull(6)?.let { name ->
                Source.values().firstOrNull { it.name == name }
            } ?: Source.UNKNOWN,
            opMemberOpenId = p.getOrNull(7).orEmpty(),
            alias = p.getOrNull(8).orEmpty(),
            allMsg = p.getOrNull(9)?.let { name ->
                Toggle.values().firstOrNull { it.name == name }
            } ?: Toggle.UNKNOWN
        )
    }

    private fun rawList(botId: String): MutableList<SeenGroup> {
        val raw = sp.getString(key(botId), "").orEmpty()
        if (raw.isEmpty()) return mutableListOf()
        val out = mutableListOf<SeenGroup>()
        for (line in raw.split("\n")) {
            val rec = decode(botId, line) ?: continue
            out.add(rec)
        }
        return out
    }

    private fun write(botId: String, list: List<SeenGroup>) {
        val text = list.joinToString("\n") { encode(it) }
        sp.edit().putString(key(botId), text).apply()
    }
}
