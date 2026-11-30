package com.ajx.botforge

import com.ajx.botforge.ai.tool.AgentLoop
import com.ajx.botforge.ai.tool.AnswerReview
import org.junit.Assert.assertEquals
import org.junit.Test

class AnswerReviewTest {

    @Test
    fun `索要环境事实的消息判真`() {
        assertEquals(true, AnswerReview.needsEnvFacts("帮我看看 /sdcard 下有没有 svg"))
        assertEquals(true, AnswerReview.needsEnvFacts("搜一下这个目录"))
        assertEquals(true, AnswerReview.needsEnvFacts("进程在不在"))
    }

    @Test
    fun `闲聊创作不该触发预审`() {
        assertEquals(false, AnswerReview.needsEnvFacts("你好呀"))
        assertEquals(false, AnswerReview.needsEnvFacts("帮我想个名字"))
        assertEquals(false, AnswerReview.needsEnvFacts("我们一起去看电影吧"))
    }

    @Test
    fun `空消息不该触发预审`() {
        assertEquals(false, AnswerReview.needsEnvFacts(""))
        assertEquals(false, AnswerReview.needsEnvFacts("   "))
    }

    @Test
    fun `否定式结论必须被识别为环境事实断言`() {
        assertEquals(
            true,
            AgentLoop.claimsFacts("搜了 /sdcard 下所有 svg，一个都没有。整个存储里没有 .svg 文件")
        )
        assertEquals(true, AgentLoop.claimsFacts("搜了一圈，一个都没有"))
        assertEquals(true, AgentLoop.claimsFacts("这个目录里没有配置文件"))
    }

    @Test
    fun `否定式正则不该误判正常的未查询表述`() {
        assertEquals(false, AgentLoop.claimsFacts("如果目录里没有，我再查"))
        assertEquals(false, AgentLoop.claimsFacts("我还没有去查"))
        assertEquals(false, AgentLoop.claimsFacts("可能不在这个目录"))
        assertEquals(false, AgentLoop.claimsFacts("我可以帮你搜一下这个目录"))
    }

    @Test
    fun `证据详情截断到三百字`() {
        assertEquals(300, AnswerReview.DETAIL_LIMIT)
    }
}