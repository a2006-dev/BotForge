package com.ajx.botforge.data

import android.content.SharedPreferences

object FriendRegistry {

    private const val KEY_PREFIX = "frn_reg_"

    private val lock = Any()

    enum class Membership {
        FRIEND,
        UNFRIENDED,
        UNKNOWN,
        REQUESTED,
        REJECTED
    }

    enum class Source {
        FRIEND_ADD,
        FRIEND_DEL,
        C2C_MESSAGE,
        UNKNOWN
    }

    private lateinit var sp: SharedPreferences

    fun init(prefs: SharedPreferences) {
        sp = prefs
    }

    data class SeenFriend(
        val botId: String,
        val userOpenId: String,

        val nickname: String = "",

        val firstSeenAt: Long,
        val lastSeenAt: Long,

        val membership: Membership = Membership.UNKNOWN,

        val source: Source = Source.UNKNOWN,

        val lastMessageAt: Long = 0L,

        val messageCount: Int = 0,

        val alias: String = ""
    ) {

        fun shortId(): String = userOpenId.takeLast(6)

        fun displayName(): String = alias.ifBlank {
            if (nickname.isNotBlank()) nickname else "用户 " + shortId()
        }

        fun isOwner(): Boolean = AuthStore.isOwnerOnly(userOpenId)

        fun isFriend(): Boolean = membership == Membership.FRIEND

        fun isUnfriended(): Boolean = membership == Membership.UNFRIENDED

        fun isRequest(): Boolean =
            membership == Membership.REQUESTED || membership == Membership.REJECTED
    }

    internal fun canRecord(botId: String, userOpenId: String): Boolean =
        botId.isNotEmpty() && userOpenId.isNotEmpty()

    private fun key(botId: String): String = KEY_PREFIX + botId

    fun noteFriendEvent(
        botId: String,
        userOpenId: String,
        nickname: String = "",
        membership: Membership,
        source: Source,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        if (!canRecord(botId, userOpenId)) return false
        synchronized(lock) {
            val list = rawList(botId)
            val idx = list.indexOfFirst { it.userOpenId == userOpenId }
            val old = if (idx >= 0) list[idx] else null
            val updated = eventRecord(
                old = old,
                botId = botId,
                userOpenId = userOpenId,
                nickname = nickname,
                membership = membership,
                source = source,
                now = now
            )
            if (updated == null) return false
            if (idx >= 0) list[idx] = updated else list.add(updated)
            write(botId, list)
        }
        return true
    }

    fun noteC2cActivity(
        botId: String,
        userOpenId: String,
        nickname: String = "",
        now: Long = System.currentTimeMillis()
    ): Boolean {
        if (!canRecord(botId, userOpenId)) return false
        synchronized(lock) {
            val list = rawList(botId)
            val idx = list.indexOfFirst { it.userOpenId == userOpenId }
            val old = if (idx >= 0) list[idx] else null
            val updated = c2cRecord(
                old = old,
                botId = botId,
                userOpenId = userOpenId,
                nickname = nickname,
                now = now
            )
            if (idx >= 0) list[idx] = updated else list.add(updated)
            write(botId, list)
        }
        return true
    }

    fun membershipOf(botId: String, userOpenId: String): Membership = synchronized(lock) {
        rawList(botId)
            .firstOrNull { it.userOpenId == userOpenId }
            ?.membership
            ?: Membership.UNKNOWN
    }

    fun friendsOf(botId: String): List<SeenFriend> = synchronized(lock) {
        rawList(botId).sortedByDescending { it.lastSeenAt }
    }

    fun allFriends(): List<SeenFriend> = synchronized(lock) {
        botIds().flatMap { friendsOf(it) }.sortedByDescending { it.lastSeenAt }
    }

    fun botIds(): List<String> = synchronized(lock) {
        sp.all.keys
            .filter { it.startsWith(KEY_PREFIX) }
            .map { it.removePrefix(KEY_PREFIX) }
    }

    fun removeFriend(botId: String, userOpenId: String) {
        synchronized(lock) {
            val list = rawList(botId).filterNot { it.userOpenId == userOpenId }
            write(botId, list)
        }
    }

    fun setAlias(botId: String, userOpenId: String, alias: String) {
        synchronized(lock) {
            val list = rawList(botId)
            val idx = list.indexOfFirst { it.userOpenId == userOpenId }
            if (idx < 0) return
            list[idx] = list[idx].copy(alias = alias.trim().take(40))
            write(botId, list)
        }
    }

    fun clear(botId: String) {
        synchronized(lock) {
            sp.edit().remove(key(botId)).apply()
        }
    }

    fun clearAll() {
        synchronized(lock) {
            val edit = sp.edit()
            botIds().forEach { edit.remove(key(it)) }
            edit.apply()
        }
    }

    internal fun eventRecord(
        old: SeenFriend?,
        botId: String,
        userOpenId: String,
        nickname: String = "",
        membership: Membership,
        source: Source,
        now: Long
    ): SeenFriend? {
        if (!canRecord(botId, userOpenId)) return null
        if (old == null) {
            return SeenFriend(
                botId = botId,
                userOpenId = userOpenId,
                nickname = nickname.trim(),
                firstSeenAt = now,
                lastSeenAt = now,
                membership = membership,
                source = source,
                lastMessageAt = 0L,
                messageCount = 0
            )
        }
        return old.copy(
            nickname = if (nickname.isNotBlank()) nickname.trim() else old.nickname,
            membership = membership,
            source = source,
            lastSeenAt = now
        )
    }

    internal fun c2cRecord(
        old: SeenFriend?,
        botId: String,
        userOpenId: String,
        nickname: String = "",
        now: Long
    ): SeenFriend {
        if (old == null) {
            return SeenFriend(
                botId = botId,
                userOpenId = userOpenId,
                nickname = nickname.trim(),
                firstSeenAt = now,
                lastSeenAt = now,
                membership = Membership.UNKNOWN,
                source = Source.C2C_MESSAGE,
                lastMessageAt = now,
                messageCount = 1
            )
        }
        return old.copy(
            nickname = if (nickname.isNotBlank()) nickname.trim() else old.nickname,
            lastSeenAt = now,
            lastMessageAt = now,
            messageCount = old.messageCount + 1
        )
    }

    internal fun encode(f: SeenFriend): String =
        listOf(
            f.userOpenId,
            f.firstSeenAt.toString(),
            f.lastSeenAt.toString(),
            f.messageCount.toString(),
            f.lastMessageAt.toString(),
            f.membership.name,
            f.source.name,
            f.nickname.replace("|", "｜").replace("\n", " "),
            f.alias.replace("|", "｜").replace("\n", " ")
        ).joinToString("|")

    internal fun decode(botId: String, line: String): SeenFriend? {
        if (line.isBlank()) return null
        val p = line.split("|")
        val uid = p.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return null
        return SeenFriend(
            botId = botId,
            userOpenId = uid,
            nickname = p.getOrNull(7).orEmpty(),
            firstSeenAt = p.getOrNull(1)?.toLongOrNull() ?: 0L,
            lastSeenAt = p.getOrNull(2)?.toLongOrNull() ?: 0L,
            messageCount = p.getOrNull(3)?.toIntOrNull() ?: 0,
            lastMessageAt = p.getOrNull(4)?.toLongOrNull() ?: 0L,
            membership = p.getOrNull(5)?.let { name ->
                Membership.values().firstOrNull { it.name == name }
            } ?: Membership.UNKNOWN,
            source = p.getOrNull(6)?.let { name ->
                Source.values().firstOrNull { it.name == name }
            } ?: Source.UNKNOWN,
            alias = p.getOrNull(8).orEmpty()
        )
    }

    private fun rawList(botId: String): MutableList<SeenFriend> {
        val raw = sp.getString(key(botId), "").orEmpty()
        if (raw.isEmpty()) return mutableListOf()
        val out = mutableListOf<SeenFriend>()
        for (line in raw.split("\n")) {
            val rec = decode(botId, line) ?: continue
            out.add(rec)
        }
        return out
    }

    private fun write(botId: String, list: List<SeenFriend>) {
        val text = list.joinToString("\n") { encode(it) }
        sp.edit().putString(key(botId), text).apply()
    }
}