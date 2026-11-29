package com.ajx.botforge.data

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FriendRegistryTest {

    private val bot = "bot-1"
    private val other = "bot-2"
    private val user = "U_OPENID_A"

    private class FakePrefs : SharedPreferences {

        private val map = mutableMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = map.toMutableMap()

        override fun getString(key: String, defValue: String?): String? =
            map[key] as? String ?: defValue

        override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? = defValues

        override fun getInt(key: String, defValue: Int): Int = map[key] as? Int ?: defValue

        override fun getLong(key: String, defValue: Long): Long = map[key] as? Long ?: defValue

        override fun getFloat(key: String, defValue: Float): Float = map[key] as? Float ?: defValue

        override fun getBoolean(key: String, defValue: Boolean): Boolean =
            map[key] as? Boolean ?: defValue

        override fun contains(key: String): Boolean = map.containsKey(key)

        override fun edit(): SharedPreferences.Editor = FakeEditor()

        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) {
        }

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) {
        }

        private inner class FakeEditor : SharedPreferences.Editor {

            private val pending = mutableMapOf<String, Any?>()
            private val removed = mutableSetOf<String>()
            private var clearing = false

            override fun putString(key: String, value: String?): SharedPreferences.Editor =
                set(key, value)

            override fun putStringSet(
                key: String,
                values: MutableSet<String>?
            ): SharedPreferences.Editor = set(key, values)

            override fun putInt(key: String, value: Int): SharedPreferences.Editor = set(key, value)

            override fun putLong(key: String, value: Long): SharedPreferences.Editor = set(key, value)

            override fun putFloat(key: String, value: Float): SharedPreferences.Editor = set(key, value)

            override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor =
                set(key, value)

            override fun remove(key: String): SharedPreferences.Editor {
                removed.add(key)
                pending.remove(key)
                return this
            }

            override fun clear(): SharedPreferences.Editor {
                clearing = true
                pending.clear()
                return this
            }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                if (clearing) map.clear()
                removed.forEach { map.remove(it) }
                pending.forEach { (k, v) ->
                    if (v == null) map.remove(k) else map[k] = v
                }
                pending.clear()
                removed.clear()
                clearing = false
            }

            private fun set(key: String, value: Any?): SharedPreferences.Editor {
                pending[key] = value
                removed.remove(key)
                return this
            }
        }
    }

    @Before
    fun setUp() {
        FriendRegistry.init(FakePrefs())
    }

    @Test
    fun `add friend records membership friend with add source`() {
        val saved = FriendRegistry.noteFriendEvent(
            botId = bot,
            userOpenId = user,
            membership = FriendRegistry.Membership.FRIEND,
            source = FriendRegistry.Source.FRIEND_ADD,
            now = 1_000L
        )
        assertTrue(saved)
        assertEquals(FriendRegistry.Membership.FRIEND, FriendRegistry.membershipOf(bot, user))

        val rec = FriendRegistry.friendsOf(bot).firstOrNull()
        assertNotNull(rec)
        assertEquals(user, rec!!.userOpenId)
        assertEquals(FriendRegistry.Source.FRIEND_ADD, rec.source)
        assertEquals(1_000L, rec.firstSeenAt)
        assertEquals(1_000L, rec.lastSeenAt)
        assertTrue(rec.isFriend())
    }

    @Test
    fun `unfriend marks unfriended and keeps the record`() {
        FriendRegistry.noteFriendEvent(
            botId = bot,
            userOpenId = user,
            membership = FriendRegistry.Membership.FRIEND,
            source = FriendRegistry.Source.FRIEND_ADD,
            now = 1_000L
        )
        FriendRegistry.noteFriendEvent(
            botId = bot,
            userOpenId = user,
            membership = FriendRegistry.Membership.UNFRIENDED,
            source = FriendRegistry.Source.FRIEND_DEL,
            now = 2_000L
        )
        val list = FriendRegistry.friendsOf(bot)
        assertEquals(1, list.size)
        assertEquals(FriendRegistry.Membership.UNFRIENDED, list[0].membership)
        assertEquals(FriendRegistry.Source.FRIEND_DEL, list[0].source)
        assertEquals(1_000L, list[0].firstSeenAt)
        assertEquals(2_000L, list[0].lastSeenAt)
        assertTrue(list[0].isUnfriended())
        assertEquals(
            FriendRegistry.Membership.UNFRIENDED,
            FriendRegistry.membershipOf(bot, user)
        )
    }

    @Test
    fun `c2c message alone never grants friend status`() {
        FriendRegistry.noteC2cActivity(
            botId = bot,
            userOpenId = user,
            now = 1_000L
        )
        assertEquals(FriendRegistry.Membership.UNKNOWN, FriendRegistry.membershipOf(bot, user))
        val rec = FriendRegistry.friendsOf(bot).first()
        assertEquals(FriendRegistry.Source.C2C_MESSAGE, rec.source)
        assertEquals(1, rec.messageCount)
        assertEquals(1_000L, rec.lastMessageAt)
        assertEquals(1_000L, rec.firstSeenAt)
    }

    @Test
    fun `c2c message keeps existing friend membership and bumps counters`() {
        FriendRegistry.noteFriendEvent(
            botId = bot,
            userOpenId = user,
            membership = FriendRegistry.Membership.FRIEND,
            source = FriendRegistry.Source.FRIEND_ADD,
            now = 1_000L
        )
        FriendRegistry.noteC2cActivity(botId = bot, userOpenId = user, now = 2_000L)
        FriendRegistry.noteC2cActivity(botId = bot, userOpenId = user, now = 3_000L)

        val rec = FriendRegistry.friendsOf(bot).first()
        assertEquals(FriendRegistry.Membership.FRIEND, rec.membership)
        assertEquals(FriendRegistry.Source.FRIEND_ADD, rec.source)
        assertEquals(1_000L, rec.firstSeenAt)
        assertEquals(3_000L, rec.lastSeenAt)
        assertEquals(3_000L, rec.lastMessageAt)
        assertEquals(2, rec.messageCount)
    }

    @Test
    fun `first seen is preserved while last seen refreshes`() {
        FriendRegistry.noteFriendEvent(
            botId = bot,
            userOpenId = user,
            membership = FriendRegistry.Membership.FRIEND,
            source = FriendRegistry.Source.FRIEND_ADD,
            now = 1_000L
        )
        FriendRegistry.noteFriendEvent(
            botId = bot,
            userOpenId = user,
            membership = FriendRegistry.Membership.FRIEND,
            source = FriendRegistry.Source.FRIEND_ADD,
            now = 5_000L
        )
        val rec = FriendRegistry.friendsOf(bot).first()
        assertEquals(1_000L, rec.firstSeenAt)
        assertEquals(5_000L, rec.lastSeenAt)
    }

    @Test
    fun `bots are isolated from each other`() {
        FriendRegistry.noteFriendEvent(
            botId = bot,
            userOpenId = user,
            membership = FriendRegistry.Membership.FRIEND,
            source = FriendRegistry.Source.FRIEND_ADD,
            now = 1_000L
        )
        FriendRegistry.noteFriendEvent(
            botId = other,
            userOpenId = user,
            membership = FriendRegistry.Membership.UNFRIENDED,
            source = FriendRegistry.Source.FRIEND_DEL,
            now = 2_000L
        )

        assertEquals(FriendRegistry.Membership.FRIEND, FriendRegistry.membershipOf(bot, user))
        assertEquals(
            FriendRegistry.Membership.UNFRIENDED,
            FriendRegistry.membershipOf(other, user)
        )
        assertEquals(1, FriendRegistry.friendsOf(bot).size)
        assertEquals(1, FriendRegistry.friendsOf(other).size)
        assertEquals(listOf(bot, other).sorted(), FriendRegistry.botIds().sorted())
        assertEquals(2, FriendRegistry.allFriends().size)

        FriendRegistry.clear(bot)
        assertTrue(FriendRegistry.friendsOf(bot).isEmpty())
        assertEquals(1, FriendRegistry.friendsOf(other).size)
    }

    @Test
    fun `remove friend deletes the record`() {
        FriendRegistry.noteFriendEvent(
            botId = bot,
            userOpenId = user,
            membership = FriendRegistry.Membership.FRIEND,
            source = FriendRegistry.Source.FRIEND_ADD,
            now = 1_000L
        )
        FriendRegistry.removeFriend(bot, user)
        assertTrue(FriendRegistry.friendsOf(bot).isEmpty())
        assertEquals(FriendRegistry.Membership.UNKNOWN, FriendRegistry.membershipOf(bot, user))
    }

    @Test
    fun `empty ids record nothing`() {
        assertTrue(
            !FriendRegistry.noteFriendEvent(
                botId = "",
                userOpenId = user,
                membership = FriendRegistry.Membership.FRIEND,
                source = FriendRegistry.Source.FRIEND_ADD,
                now = 1_000L
            )
        )
        assertTrue(
            !FriendRegistry.noteFriendEvent(
                botId = bot,
                userOpenId = "",
                membership = FriendRegistry.Membership.FRIEND,
                source = FriendRegistry.Source.FRIEND_ADD,
                now = 1_000L
            )
        )
        assertTrue(
            !FriendRegistry.noteC2cActivity(botId = bot, userOpenId = "", now = 1_000L)
        )
        assertTrue(FriendRegistry.allFriends().isEmpty())
    }

    @Test
    fun `encode and decode round trip keeps every field`() {
        val rec = FriendRegistry.SeenFriend(
            botId = bot,
            userOpenId = user,
            nickname = "张三",
            firstSeenAt = 1_000L,
            lastSeenAt = 3_000L,
            membership = FriendRegistry.Membership.UNFRIENDED,
            source = FriendRegistry.Source.FRIEND_DEL,
            lastMessageAt = 2_500L,
            messageCount = 7
        )
        val decoded = FriendRegistry.decode(bot, FriendRegistry.encode(rec))
        assertEquals(rec, decoded)
    }

    @Test
    fun `legacy line without membership decodes as unknown`() {
        val decoded = FriendRegistry.decode(bot, "$user|1000|2000|5")
        assertNotNull(decoded)
        assertEquals(user, decoded!!.userOpenId)
        assertEquals(1_000L, decoded.firstSeenAt)
        assertEquals(2_000L, decoded.lastSeenAt)
        assertEquals(5, decoded.messageCount)
        assertEquals(FriendRegistry.Membership.UNKNOWN, decoded.membership)
        assertEquals(FriendRegistry.Source.UNKNOWN, decoded.source)
        assertEquals(0L, decoded.lastMessageAt)
        assertEquals("", decoded.nickname)
    }

    @Test
    fun `blank line is skipped`() {
        assertNull(FriendRegistry.decode(bot, ""))
        assertNull(FriendRegistry.decode(bot, "|1000|2000|5"))
    }

    @Test
    fun `nickname is stored and survives later events without nickname`() {
        val rec = FriendRegistry.eventRecord(
            old = null,
            botId = bot,
            userOpenId = user,
            nickname = "李四",
            membership = FriendRegistry.Membership.FRIEND,
            source = FriendRegistry.Source.FRIEND_ADD,
            now = 1_000L
        )
        assertEquals("李四", rec!!.nickname)
        val next = FriendRegistry.c2cRecord(
            old = rec,
            botId = bot,
            userOpenId = user,
            now = 2_000L
        )
        assertEquals("李四", next.nickname)
        assertEquals(FriendRegistry.Membership.FRIEND, next.membership)
    }
}