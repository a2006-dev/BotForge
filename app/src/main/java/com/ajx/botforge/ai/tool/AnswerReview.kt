package com.ajx.botforge.ai.tool

import com.ajx.botforge.ai.AiEngine
import com.ajx.botforge.data.Config
import org.json.JSONArray
import org.json.JSONObject

object AnswerReview {

    data class Evidence(val toolName: String, val success: Boolean, val detail: String)

    data class Verdict(val ok: Boolean, val reason: String)

    internal const val DETAIL_LIMIT = 300

    private val ENV_WORDS = listOf(
        "有没有", "在不在", "找一下", "搜", "查一下", "查查", "看看", "列出", "列一下",
        "目录", "文件夹", "文件", "路径", "截图", "安装", "卸载", "运行", "命令", "进程",
        "端口", "存储", "内存", "电量", "磁盘", "包名", "日志", "扫描", "读取", "下载"
    )

    private val CHAT_WORDS = listOf(
        "你好", "您好", "谢谢", "在吗", "晚安", "早安", "哈哈", "辛苦了",
        "想个名字", "起个名字", "写个文案", "写一段", "写一篇", "讲个笑话",
        "看电影", "聊聊天"
    )

    private const val PRE_PROMPT = """你是会话前置审查器。下面给你系统设定节选、最近对话、用户最新一条消息。
判断用户最新这条消息是否在索要真实环境信息：文件或目录是否存在、目录里有什么、进程、系统状态、装了哪些应用、网络搜索结果等。
用户只是闲聊、问候、创作、改写、解释概念、讨论方案时判 no。
只输出两行，不要任何解释：
NEED: yes
TOOLS: 用逗号分隔的工具名，没有就写 none"""

    private const val POST_PROMPT = """你是回复输出前的复审器。下面给你用户本轮要求、待审的回复草稿、本轮工具调用的真实记录。
判定标准：
一、草稿断言了环境事实（文件或目录是否存在、目录内容、进程、容量、搜索结果、是否安装等），或声称执行过操作，但工具记录里没有对应的成功调用，判 fail。
二、草稿只是表达计划、假设，或明确说「我还没查 / 我需要先查」，判 pass。
三、普通闲聊、创作、解释概念、给建议，判 pass。
只输出两行，不要任何解释：
VERDICT: pass
REASON: 一句话中文理由"""

    internal fun needsEnvFacts(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return false
        if (ENV_WORDS.none { t.contains(it) }) return false
        if (t.length <= 12 && CHAT_WORDS.any { t.contains(it) }) return false
        return true
    }

    internal fun preCheck(
        model: Config.Model,
        system: String,
        history: List<AiEngine.Msg>,
        user: String,
        force: Boolean
    ): String? {
        return try {
            if (user.isBlank()) return null
            if (!force && !needsEnvFacts(user)) return null
            val msgs = JSONArray()
            msgs.put(JSONObject().put("role", "system").put("content", PRE_PROMPT))
            val ctx = StringBuilder()
            if (system.isNotBlank()) {
                ctx.append("【系统设定节选】").append(system.take(800)).append("\n\n")
            }
            history.takeLast(6).forEach {
                ctx.append("【").append(it.role).append("】").append(it.content.take(300)).append("\n")
            }
            ctx.append("【用户最新消息】").append(user.take(1200)).append("\n\n")
            ctx.append("现在只输出 NEED 与 TOOLS 两行。")
            msgs.put(JSONObject().put("role", "user").put("content", ctx.toString()))
            val reply = AgentLoop.callOnce(model, msgs, null, 0.0f, 200) ?: return null
            val text = reply.optString("content")
            val need = field(text, "NEED") ?: return null
            val wanted = need.startsWith("yes", true) ||
                need.startsWith("y", true) ||
                need.contains("是") ||
                need.contains("需要")
            if (!wanted) return null
            val names = field(text, "TOOLS").orEmpty().trim()
            if (names.isEmpty() || names.equals("none", true)) {
                AgentLoop.PRE_REVIEW_SYSTEM
            } else {
                AgentLoop.PRE_REVIEW_SYSTEM + "\n本轮建议先调用的工具：" + names
            }
        } catch (e: Exception) {
            null
        }
    }

    internal fun postCheck(
        model: Config.Model,
        userMsg: String,
        draft: String,
        evidence: List<Evidence>
    ): Verdict? {
        return try {
            if (draft.isBlank() || userMsg.isBlank()) return null
            val msgs = JSONArray()
            msgs.put(JSONObject().put("role", "system").put("content", POST_PROMPT))
            val ctx = StringBuilder()
            ctx.append("【用户本轮要求】").append(userMsg.take(1200)).append("\n\n")
            ctx.append("【待审回复草稿】").append(draft.take(2000)).append("\n\n")
            ctx.append("【本轮工具调用记录】\n")
            if (evidence.isEmpty()) {
                ctx.append("本轮没有任何工具调用。\n")
            } else {
                evidence.forEach { e ->
                    ctx.append("- ").append(e.toolName)
                        .append(if (e.success) " 成功：" else " 失败：")
                        .append(e.detail.replace("\n", " ").take(DETAIL_LIMIT))
                        .append("\n")
                }
            }
            ctx.append("\n现在只输出 VERDICT 与 REASON 两行。")
            msgs.put(JSONObject().put("role", "user").put("content", ctx.toString()))
            val reply = AgentLoop.callOnce(model, msgs, null, 0.0f, 200) ?: return null
            val text = reply.optString("content")
            val verdict = field(text, "VERDICT") ?: return null
            val ok = when {
                verdict.startsWith("pass", true) || verdict.contains("通过") && !verdict.contains("不通过") -> true
                verdict.startsWith("fail", true) || verdict.contains("不通过") || verdict.contains("否决") -> false
                else -> return null
            }
            val reason = field(text, "REASON").orEmpty().ifEmpty {
                if (ok) "" else "草稿断言了没有工具结果支撑的事实"
            }
            Verdict(ok, reason)
        } catch (e: Exception) {
            null
        }
    }

    private fun field(text: String, key: String): String? {
        for (raw in text.lineSequence()) {
            val line = raw.replace("：", ":").replace("*", "").replace("`", "").trim()
            if (!line.uppercase().startsWith(key)) continue
            var rest = line.substring(key.length).trim()
            while (rest.isNotEmpty() && (rest[0] == ':' || rest[0] == '-' || rest[0] == ' ')) {
                rest = rest.substring(1).trim()
            }
            if (rest.isNotEmpty()) return rest
        }
        return null
    }
}