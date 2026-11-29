package com.ajx.botforge.data

import android.content.SharedPreferences

object GroupRegistry {

    private const val KEY_PREFIX = "grp_reg_"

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

        val messageCount: Int = 0
    ) {

        fun shortId(): String = groupOpenId.takeLast(6)

        fun displayName(): String = "群 " + shortId()
    }

    private fun key(botId: String) = KEY_PREFIX + botId

    fun noteGroupEvent(
        botId: String,
        groupOpenId: String,
        userOpenId: String,
        now: Long = System.currentTimeMillis()
    ) {
        if (botId.isEmpty() || groupOpenId.isEmpty()) return
        val list = rawList(botId)
        val idx = list.indexOfFirst { it.groupOpenId == groupOpenId }
        val updated = if (idx >= 0) {
            val old = list[idx]
            list[idx] = old.copy(
                lastSeenAt = now,
                lastUserOpenId = userOpenId,
                messageCount = old.messageCount + 1
            )
            list
        } else {
            list + SeenGroup(
                botId = botId,
                groupOpenId = groupOpenId,
                firstSeenAt = now,
                lastSeenAt = now,
                lastUserOpenId = userOpenId,
                messageCount = 1
            )
        }
        write(botId, updated)
    }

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

    fun clear(botId: String) {
        sp.edit().remove(key(botId)).apply()
    }

    fun clearAll() {
        val edit = sp.edit()
        botIds().forEach { edit.remove(key(it)) }
        edit.apply()
    }

    private fun rawList(botId: String): MutableList<SeenGroup> {
        val raw = sp.getString(key(botId), "").orEmpty()
        if (raw.isEmpty()) return mutableListOf()
        val out = mutableListOf<SeenGroup>()
        for (line in raw.split("\n")) {
            if (line.isBlank()) continue
            val p = line.split("|")
            val gid = p.getOrNull(0)?.takeIf { it.isNotBlank() } ?: continue
            out.add(
                SeenGroup(
                    botId = botId,
                    groupOpenId = gid,
                    firstSeenAt = p.getOrNull(1)?.toLongOrNull() ?: 0L,
                    lastSeenAt = p.getOrNull(2)?.toLongOrNull() ?: 0L,
                    messageCount = p.getOrNull(3)?.toIntOrNull() ?: 0,
                    lastUserOpenId = p.getOrNull(4).orEmpty()
                )
            )
        }
        return out
    }

    private fun write(botId: String, list: List<SeenGroup>) {
        val text = list.joinToString("\n") { g ->
            listOf(
                g.groupOpenId,
                g.firstSeenAt.toString(),
                g.lastSeenAt.toString(),
                g.messageCount.toString(),
                g.lastUserOpenId
            ).joinToString("|")
        }
        sp.edit().putString(key(botId), text).apply()
    }
}
