package com.ajx.botforge

import com.ajx.botforge.qq.BotConnState
import com.ajx.botforge.ui.components.BotStatus
import com.ajx.botforge.ui.components.resolveBotStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusMappingTest {


    @Test
    fun `服务未运行且用户主动停止时是暂停`() {
        assertEquals(
            BotStatus.PAUSED,
            resolveBotStatus(running = false, connected = false, userStopped = true)
        )
    }

    @Test
    fun `服务未运行且非用户停止时是离线`() {
        assertEquals(
            BotStatus.OFFLINE,
            resolveBotStatus(running = false, connected = false, userStopped = false)
        )
    }

    @Test
    fun `服务未运行时残留的 connected 不得渲染为在线`() {
        val paused = resolveBotStatus(running = false, connected = true, userStopped = true)
        val offline = resolveBotStatus(running = false, connected = true, userStopped = false)

        assertEquals(BotStatus.PAUSED, paused)
        assertEquals(BotStatus.OFFLINE, offline)
        assertFalse("服务已停却给出 ONLINE，说明判定顺序被改坏了", paused == BotStatus.ONLINE)
        assertFalse("服务已停却给出 ONLINE，说明判定顺序被改坏了", offline == BotStatus.ONLINE)
    }


    @Test
    fun `运行且连接正常是在线`() {
        assertEquals(
            BotStatus.ONLINE,
            resolveBotStatus(running = true, connected = true)
        )
    }

    @Test
    fun `连接正常时忽略历史失败次数`() {
        assertEquals(
            BotStatus.ONLINE,
            resolveBotStatus(
                running = true, connected = true,
                generation = 5, failCount = 99
            )
        )
    }

    @Test
    fun `运行但连续失败三次进入错误`() {
        assertEquals(
            BotStatus.ERROR,
            resolveBotStatus(running = true, connected = false, failCount = 3)
        )
    }

    @Test
    fun `运行且失败不足三次时按代次判定重连或连接中`() {
        assertEquals(
            BotStatus.RECONNECTING,
            resolveBotStatus(running = true, connected = false, generation = 2)
        )
        assertEquals(
            BotStatus.CONNECTING,
            resolveBotStatus(running = true, connected = false, generation = 1)
        )
    }

    @Test
    fun `连续失败优先于重连代次`() {
        assertEquals(
            BotStatus.ERROR,
            resolveBotStatus(
                running = true, connected = false,
                generation = 9, failCount = 3
            )
        )
    }


    @Test
    fun `只有在线算健康`() {
        assertTrue(BotStatus.ONLINE.isHealthy)
        BotStatus.entries
            .filter { it != BotStatus.ONLINE }
            .forEach { assertFalse("${it.name} 不该算健康", it.isHealthy) }
    }

    @Test
    fun `只有错误与重连需要警示`() {
        assertEquals(
            setOf(BotStatus.ERROR, BotStatus.RECONNECTING),
            BotStatus.entries.filter { it.needsAttention }.toSet()
        )
    }

    @Test
    fun `连接状态里只有 CONNECTED 算在线`() {
        assertTrue(BotConnState.CONNECTED.isOnline)
        BotConnState.entries
            .filter { it != BotConnState.CONNECTED }
            .forEach { assertFalse("${it.name} 不该算在线", it.isOnline) }
    }
}
