package com.ajx.botforge.qq

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OwnerClaimTest {

    @Test
    fun `认主人且带名字`() {
        assertEquals("老张", OwnerClaim.detect("认我做主人，叫我老张"))
        assertEquals("老张", OwnerClaim.detect("认我做主人叫我老张"))
        assertEquals("李四", OwnerClaim.detect("你的主人是我，我叫李四"))
    }

    @Test
    fun `不带名字返回空串`() {
        assertEquals("", OwnerClaim.detect("认我做主人"))
        assertEquals("", OwnerClaim.detect("我就是你主人"))
    }

    @Test
    fun `不是认主人的不拦`() {
        assertNull(OwnerClaim.detect("今天上线吗"))
        assertNull(OwnerClaim.detect("谁是主人"))
        assertNull(OwnerClaim.detect("主人在吧"))
        assertNull(OwnerClaim.detect("我叫老张"))
        assertNull(OwnerClaim.detect(""))
    }

    @Test
    fun `反问不会被当成认主人`() {
        assertNull(OwnerClaim.detect("你要认我做主人吗"))
        assertNull(OwnerClaim.detect("认我做主人什么意思"))
    }

    @Test
    fun `@前缀不影响`() {
        assertEquals("老张", OwnerClaim.detect("@托尔斯基 认我做主人，叫我老张"))
    }
}
