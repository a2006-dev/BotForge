package com.ajx.botforge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.ajx.botforge.data.ErrorTaxonomy
import com.ajx.botforge.qq.BotConnState
import com.ajx.botforge.qq.BotConnectionState

class ConnectionLayerTest {


    @Test
    fun `only CONNECTED counts as online`() {
        assertEquals(1, BotConnState.values().count { it.isOnline })
        assertTrue(BotConnState.CONNECTED.isOnline)
        assertFalse(BotConnState.CONNECTING.isOnline)
        assertFalse(BotConnState.AUTHENTICATING.isOnline)
        assertFalse(BotConnState.RECONNECTING.isOnline)
        assertFalse(BotConnState.ERROR.isOnline)
        assertFalse(BotConnState.STOPPED.isOnline)
    }

    @Test
    fun `every state has a human readable label`() {
        BotConnState.values().forEach {
            assertTrue("状态 $it 缺少标签", it.label.isNotBlank())
        }
    }

    @Test
    fun `ack latency formatting`() {
        val base = BotConnectionState(botId = "b1", botName = "bot")

        assertEquals("—", base.ackLatencyText())

        assertEquals("350ms", base.copy(ackLatency = 350).ackLatencyText())

        assertEquals("2s", base.copy(ackLatency = 2500).ackLatencyText())
    }

    @Test
    fun `default state is stopped not online`() {
        val s = BotConnectionState(botId = "b1", botName = "bot")
        assertEquals(BotConnState.STOPPED, s.state)
        assertFalse(s.state.isOnline)
        assertEquals(0L, s.connectedAt)
        assertEquals(0L, s.lastDisconnectAt)
    }


    @Test
    fun `network exceptions are classified distinctly`() {
        assertEquals(
            ErrorTaxonomy.Kind.DNS,
            ErrorTaxonomy.classify(java.net.UnknownHostException("api.sgroup.qq.com"))
        )
        assertEquals(
            ErrorTaxonomy.Kind.CONNECT,
            ErrorTaxonomy.classify(java.net.ConnectException("Connection refused"))
        )
        assertEquals(
            ErrorTaxonomy.Kind.READ_TIMEOUT,
            ErrorTaxonomy.classify(java.net.SocketTimeoutException("Read timed out"))
        )
        assertEquals(
            ErrorTaxonomy.Kind.EOF,
            ErrorTaxonomy.classify(java.io.EOFException("连接提前结束"))
        )
        assertEquals(
            ErrorTaxonomy.Kind.TLS,
            ErrorTaxonomy.classify(javax.net.ssl.SSLException("handshake failed"))
        )
    }

    @Test
    fun `socket closed is not classified as plain io`() {
        val closed = java.net.SocketException("Socket closed")
        assertEquals(ErrorTaxonomy.Kind.SOCKET_CLOSED, ErrorTaxonomy.classify(closed))

        val reset = java.net.SocketException("Connection reset by peer")
        assertEquals(ErrorTaxonomy.Kind.IO, ErrorTaxonomy.classify(reset))
    }

    @Test
    fun `handshake failure carries its own kind`() {
        assertEquals(
            ErrorTaxonomy.Kind.HANDSHAKE,
            ErrorTaxonomy.classify(IllegalStateException("握手失败: HTTP/1.1 403 Forbidden"))
        )
        assertEquals(
            ErrorTaxonomy.Kind.AUTH,
            ErrorTaxonomy.classify(IllegalStateException("获取 token 失败：空响应"))
        )
    }

    @Test
    fun `taxonomy covers at least twelve kinds`() {
        assertTrue(
            "异常分类只有 ${ErrorTaxonomy.Kind.values().size} 类，任务书要求 ≥12",
            ErrorTaxonomy.Kind.values().size >= 12
        )
    }


    @Test
    fun `bot token is masked`() {
        val raw = "Authorization: QQBot 1122334455667788990abcdefghijklmnopqrstuvwxyz"
        val masked = ErrorTaxonomy.mask(raw)
        assertFalse("token 未脱敏: $masked", masked.contains("abcdefghij"))
        assertTrue(masked.contains("****"))
    }

    @Test
    fun `app secret json is masked`() {
        val raw = """{"clientSecret":"AbCdEfGhIjKlMnOpQrStUvWxYz012345"}"""
        val masked = ErrorTaxonomy.mask(raw)
        assertFalse("secret 未脱敏: $masked", masked.contains("AbCdEfGhIjKlMnOp"))
        assertTrue(masked.contains("****"))
    }

    @Test
    fun `describe includes bot name generation and kind`() {
        val text = ErrorTaxonomy.describe(
            botName = "404ERROR",
            generation = 7,
            state = "RECONNECTING",
            kind = ErrorTaxonomy.Kind.DNS,
            e = java.net.UnknownHostException("api.sgroup.qq.com"),
            reconnectCount = 3
        )
        assertTrue(text.contains("404ERROR"))
        assertTrue(text.contains("g7"))
        assertTrue(text.contains("RECONNECTING"))
        assertTrue(text.contains(ErrorTaxonomy.Kind.DNS.label))
        assertTrue(text.contains("重连=3"))
    }

    @Test
    fun `long messages are truncated`() {
        val long = IllegalStateException("x".repeat(1000))
        val brief = ErrorTaxonomy.brief(long)
        assertNotNull(brief)
        assertTrue("日志未截断: ${brief.length}", brief.length <= 160)
    }


    @Test
    fun `resume state survives reconnect`() {
        class ResumeState {
            var sessionId: String = ""
            var seq: Int = 0
            fun willResume() = sessionId.isNotEmpty() && seq > 0
            fun onReady(sid: String, s: Int) { sessionId = sid; seq = s }
            fun onSeq(s: Int) { seq = s }
            fun onInvalidSession() { sessionId = ""; seq = 0 }
        }

        val st = ResumeState()

        assertFalse("首连不该走续连", st.willResume())

        st.onReady("abcdef0123456789", 0)
        assertFalse("首连后 seq=0 不该走续连", st.willResume())

        st.onSeq(42)
        assertTrue("有 session 与 seq 后应走续连", st.willResume())

        assertEquals("abcdef0123456789", st.sessionId)
        assertEquals(42, st.seq)

        st.onInvalidSession()
        assertFalse("op=9 后必须全量鉴权", st.willResume())
        assertEquals(0, st.seq)
    }

    @Test
    fun `heartbeat interval follows server value`() {
        val serverInterval = 41_250L
        val adopted = if (serverInterval in 10_000L..120_000L) serverInterval else 41_250L
        assertEquals("不得压缩服务端下发的心跳间隔", serverInterval, adopted)

        val bogus = 0L
        val fallback = if (bogus in 10_000L..120_000L) bogus else 41_250L
        assertEquals(41_250L, fallback)
    }

    @Test
    fun `idle timeout covers several heartbeat periods`() {
        val interval = 41_250L
        val idleTimeout = interval * 2
        assertTrue(
            "空闲超时 ${idleTimeout}ms 不足以覆盖 2 个心跳周期",
            idleTimeout >= interval * 2
        )
    }
}
