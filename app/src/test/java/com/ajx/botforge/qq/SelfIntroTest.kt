package com.ajx.botforge.qq

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SelfIntroTest {

    @Test
    fun `我叫后面的名字被识别`() {
        assertEquals("张三", SelfIntro.extract("我叫张三"))
        assertEquals("李四", SelfIntro.extract("我叫 李四"))
        assertEquals("王五", SelfIntro.extract("叫我王五"))
        assertEquals("赵六", SelfIntro.extract("我的名字是赵六"))
        assertEquals("孙七", SelfIntro.extract("我是孙七"))
    }

    @Test
    fun `@机器人前缀不影响识别`() {
        assertEquals("张三", SelfIntro.extract("@托尔斯基 我叫张三"))
        assertEquals("张三", SelfIntro.extract("<@!123456> 我叫张三"))
        assertEquals("张三", SelfIntro.extract("[CQ:at,qq=123] 我叫张三"))
    }

    @Test
    fun `句尾语气词被剥掉`() {
        assertEquals("张三", SelfIntro.extract("我叫张三啊"))
        assertEquals("张三", SelfIntro.extract("我叫张三好吗"))
        assertEquals("张三", SelfIntro.extract("我叫张三，记住"))
        assertEquals("张三", SelfIntro.extract("我叫张三告诉你"))
    }

    @Test
    fun `不是自我介绍的不拦`() {
        assertNull(SelfIntro.extract("今天上线吗"))
        assertNull(SelfIntro.extract("我是谁"))
        assertNull(SelfIntro.extract("你是谁"))
        assertNull(SelfIntro.extract("我是不是该开工了"))
        assertNull(SelfIntro.extract("我叫什么"))
        assertNull(SelfIntro.extract("我叫"))
        assertNull(SelfIntro.extract(""))
    }

    @Test
    fun `身份词不能当昵称`() {
        assertNull(SelfIntro.extract("我是主人"))
        assertNull(SelfIntro.extract("我叫管理员"))
        assertNull(SelfIntro.extract("我叫机器人"))
    }

    @Test
    fun `超长昵称不接受`() {
        val long = "张".repeat(17)
        assertNull(SelfIntro.extract("我叫" + long))
        assertEquals(16, SelfIntro.extract("我叫" + "张".repeat(16))?.length)
    }

    @Test
    fun `竖线被替换避免破坏存储`() {
        assertEquals("张｜三", SelfIntro.normalize("张|三"))
    }

    @Test
    fun `清理后的文本可以匹配命令`() {
        assertEquals("/help", SelfIntro.clean("@托尔斯基 /help"))
        assertEquals("/帮助", SelfIntro.clean("<@!123> /帮助"))
        assertEquals("我叫张三", SelfIntro.clean("@bot 我叫张三"))
    }
}
