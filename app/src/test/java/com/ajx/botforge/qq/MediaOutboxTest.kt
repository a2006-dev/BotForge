package com.ajx.botforge.qq

import com.ajx.botforge.ui.text.Txt
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaOutboxTest {
    private val alice = MediaOutbox.Recipient("c2c", "U_ALICE")
    private val bob = MediaOutbox.Recipient("c2c", "U_BOB")
    private val groupA = MediaOutbox.Recipient("group", "G_A")

    private fun item(
        to: MediaOutbox.Recipient? = alice,
        requestId: String = "req-1",
        botId: String = "",
        createdAt: Long = 1_000L,
        name: String = "a.png"
    ): MediaOutbox.Item = MediaOutbox.Item(
        file = File("/tmp/operit-media-outbox-test/" + name),
        kind = MediaOutbox.Kind.IMAGE,
        name = name,
        createdAt = createdAt,
        note = "",
        to = to,
        requestId = requestId,
        botId = botId
    )

    @Test
    fun `pending item is claimed and becomes sending`() {
        val it0 = item()
        assertEquals(MediaOutbox.State.PENDING, it0.state)

        val claimed = MediaOutbox.claimInto(it0, alice, "req-1", "")

        assertTrue(claimed)
        assertEquals(MediaOutbox.State.SENDING, it0.state)
    }

    @Test
    fun `claimed item cannot be claimed twice`() {
        val it0 = item()
        assertTrue(MediaOutbox.claimInto(it0, alice, "req-1", ""))
        assertFalse(MediaOutbox.claimInto(it0, alice, "req-1", ""))
        assertEquals(MediaOutbox.State.SENDING, it0.state)
    }

    @Test
    fun `sent item is not claimable`() {
        val it0 = item()
        it0.state = MediaOutbox.State.SENT
        assertFalse(MediaOutbox.claimable(it0, alice, "req-1", ""))
        assertFalse(MediaOutbox.claimInto(it0, alice, "req-1", ""))
    }

    @Test
    fun `failed item is not claimable`() {
        val it0 = item()
        MediaOutbox.claimInto(it0, alice, "req-1", "")
        MediaOutbox.applyFailure(it0, "network down")
        assertEquals(MediaOutbox.State.FAILED, it0.state)
        assertFalse(MediaOutbox.claimable(it0, alice, "req-1", ""))
        assertFalse(MediaOutbox.claimInto(it0, alice, "req-1", ""))
    }

    @Test
    fun `request id selects only its own items`() {
        val mine = item(requestId = "req-A", name = "a.png")
        val other = item(requestId = "req-B", name = "b.png")

        assertTrue(MediaOutbox.claimable(mine, alice, "req-A", ""))
        assertFalse(MediaOutbox.claimable(other, alice, "req-A", ""))
        assertEquals(MediaOutbox.State.PENDING, other.state)

        assertTrue(MediaOutbox.claimInto(mine, alice, "req-A", ""))
        assertFalse(MediaOutbox.claimInto(other, alice, "req-A", ""))
    }

    @Test
    fun `empty request id matches any request of the same recipient`() {
        val a = item(requestId = "req-A", name = "a.png")
        val b = item(requestId = "req-B", name = "b.png")
        assertTrue(MediaOutbox.claimInto(a, alice, "", ""))
        assertTrue(MediaOutbox.claimInto(b, alice, "", ""))
        assertEquals(MediaOutbox.State.SENDING, a.state)
        assertEquals(MediaOutbox.State.SENDING, b.state)
    }

    @Test
    fun `items of another recipient never match`() {
        val forBob = item(to = bob, name = "for-bob.png")
        val unowned = item(to = null, name = "unowned.png")

        assertFalse(MediaOutbox.matches(forBob, alice, ""))
        assertFalse(MediaOutbox.claimable(forBob, alice, "", ""))
        assertFalse(MediaOutbox.claimInto(forBob, alice, "", ""))
        assertEquals(MediaOutbox.State.PENDING, forBob.state)

        assertFalse(MediaOutbox.matches(unowned, alice, ""))
        assertFalse(MediaOutbox.claimInto(unowned, alice, "", ""))

        assertTrue(MediaOutbox.claimInto(forBob, bob, "", ""))
        assertEquals(MediaOutbox.State.SENDING, forBob.state)
    }

    @Test
    fun `group and c2c with same openId do not match`() {
        val groupItem = item(to = groupA, name = "g.png")
        val sameIdC2c = MediaOutbox.Recipient("c2c", "G_A")
        assertFalse(MediaOutbox.matches(groupItem, sameIdC2c, ""))
        assertTrue(MediaOutbox.matches(groupItem, groupA, ""))
    }

    @Test
    fun `different bot id does not match when both known`() {
        val forBot1 = item(botId = "bot-1", name = "b1.png")
        assertTrue(MediaOutbox.matches(forBot1, alice, "bot-1"))
        assertFalse(MediaOutbox.matches(forBot1, alice, "bot-2"))
        assertTrue(MediaOutbox.matches(forBot1, alice, ""))
    }

    @Test
    fun `item created before round start is not claimed`() {
        val old = item(createdAt = 1_000L, name = "old.png")
        val fresh = item(createdAt = 5_000L, name = "fresh.png")

        assertFalse(MediaOutbox.claimInto(old, alice, "", "", 4_000L))
        assertEquals(MediaOutbox.State.PENDING, old.state)

        assertTrue(MediaOutbox.claimInto(fresh, alice, "", "", 4_000L))
        assertEquals(MediaOutbox.State.SENDING, fresh.state)
    }

    @Test
    fun `mark failed keeps state and reason`() {
        val it0 = item()
        MediaOutbox.claimInto(it0, alice, "req-1", "")

        val state = MediaOutbox.applyFailure(it0, "MediaOutboxTest: boom")

        assertEquals(MediaOutbox.State.FAILED, state)
        assertEquals(MediaOutbox.State.FAILED, it0.state)
        assertEquals("MediaOutboxTest: boom", it0.failReason)
    }

    @Test
    fun `mark failed without reason stores default text`() {
        val it0 = item()
        MediaOutbox.claimInto(it0, alice, "req-1", "")

        MediaOutbox.applyFailure(it0, "")

        assertEquals(MediaOutbox.State.FAILED, it0.state)
        assertEquals(Txt.MEDIA_FAIL_NO_REASON, it0.failReason)
    }

    @Test
    fun `ttl boundary`() {
        val it0 = item(createdAt = 1_000L)
        assertTrue(MediaOutbox.withinTtl(it0, 1_000L + MediaOutbox.TTL_MS))
        assertFalse(MediaOutbox.withinTtl(it0, 1_000L + MediaOutbox.TTL_MS + 1))
    }
}
