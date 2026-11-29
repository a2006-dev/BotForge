package com.ajx.botforge.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupRegistryTest {

    private val bot = "bot-1"
    private val group = "G_OPENID_A"
    private val operator = "M_OPERATOR_B"

    @Test
    fun `add robot marks joined with event source`() {
        val rec = GroupRegistry.eventRecord(
            old = null,
            botId = bot,
            groupOpenId = group,
            membership = GroupRegistry.Membership.JOINED,
            source = GroupRegistry.Source.GROUP_ADD_ROBOT,
            opMemberOpenId = operator,
            now = 1_000L
        )
        assertNotNull(rec)
        assertEquals(GroupRegistry.Membership.JOINED, rec!!.membership)
        assertEquals(GroupRegistry.Source.GROUP_ADD_ROBOT, rec.source)
        assertEquals(1_000L, rec.firstSeenAt)
        assertEquals(1_000L, rec.lastSeenAt)
        assertEquals(group, rec.groupOpenId)
        assertEquals(operator, rec.opMemberOpenId)
    }

    @Test
    fun `del robot marks left and keeps existing facts`() {
        val joined = GroupRegistry.eventRecord(
            old = null,
            botId = bot,
            groupOpenId = group,
            membership = GroupRegistry.Membership.JOINED,
            source = GroupRegistry.Source.GROUP_ADD_ROBOT,
            opMemberOpenId = operator,
            now = 1_000L
        )
        val messaged = GroupRegistry.applyMessage(joined!!, "U_1", 2_000L)
        val left = GroupRegistry.eventRecord(
            old = messaged,
            botId = bot,
            groupOpenId = group,
            membership = GroupRegistry.Membership.LEFT,
            source = GroupRegistry.Source.GROUP_DEL_ROBOT,
            opMemberOpenId = operator,
            now = 3_000L
        )
        assertNotNull(left)
        assertEquals(GroupRegistry.Membership.LEFT, left!!.membership)
        assertEquals(GroupRegistry.Source.GROUP_DEL_ROBOT, left.source)
        assertEquals(1_000L, left.firstSeenAt)
        assertEquals(3_000L, left.lastSeenAt)
        assertEquals(1, left.messageCount)
        assertEquals("U_1", left.lastUserOpenId)
        assertTrue(left.hasLeft())
    }

    @Test
    fun `missing group openid records nothing and never falls back to operator`() {
        val byOperator = GroupRegistry.eventRecord(
            old = null,
            botId = bot,
            groupOpenId = "",
            membership = GroupRegistry.Membership.JOINED,
            source = GroupRegistry.Source.GROUP_ADD_ROBOT,
            opMemberOpenId = operator,
            now = 1_000L
        )
        assertNull(byOperator)

        val byEmptyBot = GroupRegistry.eventRecord(
            old = null,
            botId = "",
            groupOpenId = group,
            membership = GroupRegistry.Membership.JOINED,
            source = GroupRegistry.Source.GROUP_ADD_ROBOT,
            opMemberOpenId = operator,
            now = 1_000L
        )
        assertNull(byEmptyBot)
    }

    @Test
    fun `message event does not change membership`() {
        val joined = GroupRegistry.eventRecord(
            old = null,
            botId = bot,
            groupOpenId = group,
            membership = GroupRegistry.Membership.JOINED,
            source = GroupRegistry.Source.GROUP_ADD_ROBOT,
            opMemberOpenId = operator,
            now = 1_000L
        )
        val messaged = GroupRegistry.applyMessage(joined!!, "U_1", 2_000L)
        assertEquals(GroupRegistry.Membership.JOINED, messaged.membership)
        assertEquals(GroupRegistry.Source.GROUP_ADD_ROBOT, messaged.source)
        assertEquals(operator, messaged.opMemberOpenId)
        assertEquals(2_000L, messaged.lastSeenAt)
        assertEquals(1, messaged.messageCount)
    }

    @Test
    fun `encode and decode round trip keeps membership source and operator`() {
        val rec = GroupRegistry.SeenGroup(
            botId = bot,
            groupOpenId = group,
            firstSeenAt = 1_000L,
            lastSeenAt = 3_000L,
            lastUserOpenId = "U_1",
            messageCount = 7,
            membership = GroupRegistry.Membership.LEFT,
            source = GroupRegistry.Source.GROUP_DEL_ROBOT,
            opMemberOpenId = operator
        )
        val decoded = GroupRegistry.decode(bot, GroupRegistry.encode(rec))
        assertNotNull(decoded)
        assertEquals(rec, decoded)
    }

    @Test
    fun `legacy line without membership decodes as unknown`() {
        val decoded = GroupRegistry.decode(bot, "$group|1000|2000|5|U_1")
        assertNotNull(decoded)
        assertEquals(group, decoded!!.groupOpenId)
        assertEquals(1_000L, decoded.firstSeenAt)
        assertEquals(2_000L, decoded.lastSeenAt)
        assertEquals(5, decoded.messageCount)
        assertEquals("U_1", decoded.lastUserOpenId)
        assertEquals(GroupRegistry.Membership.UNKNOWN, decoded.membership)
        assertEquals(GroupRegistry.Source.UNKNOWN, decoded.source)
        assertEquals("", decoded.opMemberOpenId)
    }

    @Test
    fun `blank group line is skipped`() {
        assertNull(GroupRegistry.decode(bot, ""))
        assertNull(GroupRegistry.decode(bot, "|1000|2000|5"))
    }
}