package com.ajx.botforge.qq

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupEventWiringTest {

    private fun source(rel: String): String {
        val candidates = listOf(
            File("src/main/java/com/ajx/botforge/$rel"),
            File("app/src/main/java/com/ajx/botforge/$rel")
        )
        val f = candidates.firstOrNull { it.exists() }
        assertTrue(
            "找不到源文件 $rel，尝试过：${candidates.joinToString { it.absolutePath }}",
            f != null
        )
        return f!!.readText()
    }

    private fun botClient(): String = source("qq/BotClient.kt")

    @Test
    fun `两个群事件走各自的处理函数`() {
        val s = botClient()
        assertTrue(
            "GROUP_ADD_ROBOT 未接到 onGroupAddRobot",
            s.contains("\"GROUP_ADD_ROBOT\" -> onGroupAddRobot(obj)")
        )
        assertTrue(
            "GROUP_DEL_ROBOT 未接到 onGroupDelRobot",
            s.contains("\"GROUP_DEL_ROBOT\" -> onGroupDelRobot(obj)")
        )
        assertFalse(
            "仍在用同一个 onGroupAdd(action) 处理两个方向不同的事件",
            s.contains("onGroupAdd(obj,")
        )
    }

    @Test
    fun `加入与离开分别写入不同的成员资格`() {
        val s = botClient()
        val add = s.indexOf("private fun onGroupAddRobot")
        val del = s.indexOf("private fun onGroupDelRobot")
        assertTrue("缺少 onGroupAddRobot", add >= 0)
        assertTrue("缺少 onGroupDelRobot", del >= 0)
        assertTrue("两个处理函数顺序异常", add < del)

        val addBody = s.substring(add, del)
        val delBody = s.substring(del, s.indexOf("private fun groupEventText"))

        assertTrue("加入事件未写 JOINED", addBody.contains("Membership.JOINED"))
        assertTrue("加入事件来源未标 GROUP_ADD_ROBOT", addBody.contains("Source.GROUP_ADD_ROBOT"))
        assertTrue("离开事件未写 LEFT", delBody.contains("Membership.LEFT"))
        assertTrue("离开事件来源未标 GROUP_DEL_ROBOT", delBody.contains("Source.GROUP_DEL_ROBOT"))
        assertFalse("离开事件不应改动用户配置", delBody.contains("saveGroups"))
    }

    @Test
    fun `群 openid 缺失时不回退到操作者 openid`() {
        val s = botClient()
        assertFalse(
            "group_openid 仍存在 ifEmpty 回退写法",
            s.contains("optString(\"group_openid\").ifEmpty")
        )
        assertFalse(
            "仍在把 op_member_openid 当作群标识使用",
            s.contains("groupOpenId = opMemberOpenId")
        )
        val add = s.indexOf("private fun onGroupAddRobot")
        val text = s.indexOf("private fun groupEventText")
        val textBody = s.substring(text, s.indexOf("private fun onFriendAdd"))
        assertTrue(
            "群标识缺失时未如实标注缺失",
            textBody.contains("Txt.GROUP_EVENT_NO_OPENID_FMT")
        )
        assertTrue(
            "操作者 openid 未单独成文",
            textBody.contains("Txt.GROUP_EVENT_OP_MEMBER_FMT")
        )
        assertTrue("群标识与操作者应分别取字段", add > 0)
    }

    @Test
    fun `群消息处理器拦住已离开的群`() {
        val s = source("qq/MessageHandler.kt")
        val gate = s.indexOf("GroupRegistry.membershipOf")
        val enabled = s.indexOf("val g = bot.groups.firstOrNull")
        assertTrue("缺少成员资格判定", gate >= 0)
        assertTrue("缺少群启用判定", enabled >= 0)
        assertTrue("应先登记再判定成员资格", gate < enabled)
        assertTrue(
            "LEFT 状态未阻止后续处理",
            s.substring(gate, enabled).contains("return")
        )
        assertTrue(
            "LEFT 状态未使用明确日志文案",
            s.substring(gate, enabled).contains("Txt.GROUP_LEFT_IGNORE")
        )
    }
}