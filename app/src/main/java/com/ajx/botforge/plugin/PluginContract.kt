package com.ajx.botforge.plugin

import com.ajx.botforge.pkg.PermissionTag
import org.json.JSONArray
import org.json.JSONObject

/**
 * 框架自描述。
 *
 * 插件是独立子进程，模型也看不到宿主代码，两边都只能靠这份契约知道：
 * 自己跑在什么环境里、能调用哪些动作、每个动作的参数边界与副作用。
 *
 * 动作清单、权限要求、数量上限都只在这里定义一份，
 * PluginBridge 的 ACTIONS 与权限判定都从它派生，避免三处各写一遍后对不上。
 */
object PluginContract {
    const val VERSION = 2

    const val MAX_MUTE_SECONDS = 2592000L

    const val MAX_KICK_PER_CALL = 20

    const val MAX_MUTE_PER_CALL = 10

    const val MAX_IMAGE_BYTES = 10L * 1024 * 1024

    const val EVENT_GROUP_MESSAGE = "group.message"

    const val EVENT_GROUP_MEMBER_ADD = "group.member.add"

    private const val NOTE =
        "插件以独立子进程运行，通过 bf_call 向宿主提交动作，宿主代发 QQ 接口调用。" +
            "动作失败时返回 ok=false 与可直接展示的原因，不要假设调用成功。"

    data class ParamSpec(
        val name: String,
        val type: String,
        val required: Boolean,
        val desc: String,
        val min: Long? = null,
        val max: Long? = null,
        val default: String = "",
        val options: List<String> = emptyList()
    )

    data class ActionSpec(
        val name: String,
        val summary: String,
        val scene: String,
        val permission: PermissionTag?,
        val params: List<ParamSpec> = emptyList(),
        val effects: String = ""
    )

    private val SPECS: List<ActionSpec> = listOf(
        ActionSpec(
            name = "bot.info",
            summary = "读取当前会话上下文：机器人、场景、群、说话人、消息 id、触发文本",
            scene = "",
            permission = null,
            effects = "只读，无副作用"
        ),
        ActionSpec(
            name = "reply.text",
            summary = "在当前会话回一条纯文本",
            scene = "",
            permission = null,
            params = listOf(
                ParamSpec("text", "string", true, "要发送的文本，不能为空"),
                ParamSpec(
                    name = "target",
                    type = "string",
                    required = false,
                    desc = "填 private 改为私聊发给触发者",
                    options = listOf("private")
                ),
                ParamSpec(
                    name = "quote",
                    type = "string",
                    required = false,
                    desc = "填 false 不引用触发消息",
                    options = listOf("true", "false")
                )
            ),
            effects = "群聊里发出一条可见消息，默认引用触发消息"
        ),
        ActionSpec(
            name = "reply.card",
            summary = "发送 markdown 卡片，可带内联按钮",
            scene = "",
            permission = null,
            params = listOf(
                ParamSpec("markdown", "string", false, "卡片正文，markdown 格式"),
                ParamSpec("plain", "string", false, "纯文本兜底，markdown 为空时必填"),
                ParamSpec("keyboard", "object", false, "QQ 内联键盘结构")
            ),
            effects = "发出一条卡片消息，按钮点击会作为用户消息回传"
        ),
        ActionSpec(
            name = "reply.image",
            summary = "发送本地图片",
            scene = "",
            permission = null,
            params = listOf(
                ParamSpec(
                    name = "path",
                    type = "string",
                    required = true,
                    desc = "图片绝对路径，上限 10MB"
                )
            ),
            effects = "发出一条图片消息"
        ),
        ActionSpec(
            name = "member.find",
            summary = "按名字或备注查群成员，返回 openid 与当前称呼",
            scene = "group",
            permission = null,
            params = listOf(
                ParamSpec("name", "string", true, "昵称、备注或 openid 片段")
            ),
            effects = "只读，不会改动任何成员状态"
        ),
        ActionSpec(
            name = "member.nick",
            summary = "刷新群成员昵称表，之后就能按名字识别成员",
            scene = "group",
            permission = null,
            effects =
                "只读，会向 QQ 拉一次成员列表。该接口是内邀能力，机器人未被开放时返回失败原因"
        ),
        ActionSpec(
            name = "group.kick_name",
            summary = "按名字把群成员移出群，不用 openid",
            scene = "group",
            permission = PermissionTag.SENSITIVE_DATA,
            params = listOf(
                ParamSpec(
                    name = "names",
                    type = "string",
                    required = true,
                    desc = "成员昵称或备注，多个用逗号分隔",
                    min = 1,
                    max = MAX_KICK_PER_CALL.toLong()
                )
            ),
            effects = "成员被移出群，不可撤销。名字重名时会失败并列出候选，不会替你猜"
        ),
        ActionSpec(
            name = "group.mute_name",
            summary = "按名字禁言群成员，不用 openid",
            scene = "group",
            permission = PermissionTag.SENSITIVE_DATA,
            params = listOf(
                ParamSpec(
                    name = "names",
                    type = "string",
                    required = true,
                    desc = "成员昵称或备注，多个用逗号分隔",
                    min = 1,
                    max = MAX_MUTE_PER_CALL.toLong()
                ),
                ParamSpec(
                    name = "seconds",
                    type = "number",
                    required = false,
                    desc = "禁言秒数",
                    min = 1,
                    max = MAX_MUTE_SECONDS,
                    default = "600"
                )
            ),
            effects = "成员在指定秒数内不能发言。名字重名时会失败并列出候选，不会替你猜"
        ),
        ActionSpec(
            name = "group.kick",
            summary = "把群成员移出群",
            scene = "group",
            permission = PermissionTag.SENSITIVE_DATA,
            params = listOf(
                ParamSpec(
                    name = "members",
                    type = "string",
                    required = true,
                    desc = "成员 openid，多个用逗号分隔",
                    min = 1,
                    max = MAX_KICK_PER_CALL.toLong()
                )
            ),
            effects = "成员被移出群，不可撤销，会看到被移出提示"
        ),
        ActionSpec(
            name = "group.mute",
            summary = "禁言群成员",
            scene = "group",
            permission = PermissionTag.SENSITIVE_DATA,
            params = listOf(
                ParamSpec(
                    name = "members",
                    type = "string",
                    required = true,
                    desc = "成员 openid，多个用逗号分隔",
                    min = 1,
                    max = MAX_MUTE_PER_CALL.toLong()
                ),
                ParamSpec(
                    name = "seconds",
                    type = "number",
                    required = false,
                    desc = "禁言秒数",
                    min = 1,
                    max = MAX_MUTE_SECONDS,
                    default = "600"
                )
            ),
            effects = "成员在指定秒数内不能发言，到期自动解除"
        ),
        ActionSpec(
            name = "group.unmute",
            summary = "解除群成员禁言",
            scene = "group",
            permission = PermissionTag.SENSITIVE_DATA,
            params = listOf(
                ParamSpec(
                    name = "members",
                    type = "string",
                    required = true,
                    desc = "成员 openid，多个用逗号分隔",
                    min = 1,
                    max = MAX_MUTE_PER_CALL.toLong()
                )
            ),
            effects = "成员立即恢复发言"
        ),
        ActionSpec(
            name = "group.recall",
            summary = "撤回群消息",
            scene = "group",
            permission = PermissionTag.SENSITIVE_DATA,
            params = listOf(
                ParamSpec(
                    name = "message_id",
                    type = "string",
                    required = false,
                    desc = "要撤回的消息 id，省略时撤回触发消息"
                )
            ),
            effects = "消息从群里消失，QQ 限发出 2 分钟内且机器人需是管理员"
        ),
        ActionSpec(
            name = "group.join_list",
            summary = "拉取待审批的入群申请",
            scene = "group",
            permission = null,
            params = listOf(
                ParamSpec("cursor", "string", false, "翻页游标，首次留空"),
                ParamSpec(
                    name = "limit",
                    type = "number",
                    required = false,
                    desc = "单页条数",
                    min = 1,
                    max = 100,
                    default = "20"
                )
            ),
            effects = "只读，不改变审批状态"
        ),
        ActionSpec(
            name = "group.join_review",
            summary = "审批入群申请",
            scene = "group",
            permission = PermissionTag.SENSITIVE_DATA,
            params = listOf(
                ParamSpec("member_openid", "string", true, "申请人 openid"),
                ParamSpec("join_request_id", "string", true, "申请单 id"),
                ParamSpec(
                    name = "op",
                    type = "string",
                    required = true,
                    desc = "approve 同意，decline 拒绝",
                    options = listOf("approve", "decline")
                ),
                ParamSpec("reject_reason", "string", false, "拒绝理由，同意时忽略")
            ),
            effects = "申请人被放进群或被拒绝，不可撤销"
        ),
        ActionSpec(
            name = "device.info",
            summary = "读取设备型号、系统版本等硬件信息",
            scene = "",
            permission = PermissionTag.SENSITIVE_DATA,
            effects = "只读，无副作用"
        ),
        ActionSpec(
            name = "device.time",
            summary = "读取设备当前时间与时区",
            scene = "",
            permission = PermissionTag.SENSITIVE_DATA,
            effects = "只读，无副作用"
        ),
        ActionSpec(
            name = "device.location",
            summary = "读取设备当前位置",
            scene = "",
            permission = PermissionTag.SENSITIVE_DATA,
            effects = "只读，需要系统定位权限"
        ),
        ActionSpec(
            name = "device.permissions",
            summary = "读取应用已授予的系统权限",
            scene = "",
            permission = PermissionTag.SENSITIVE_DATA,
            effects = "只读，无副作用"
        ),
        ActionSpec(
            name = "device.settings",
            summary = "读取亮度、音量等系统设置快照",
            scene = "",
            permission = PermissionTag.SENSITIVE_DATA,
            effects = "只读，无副作用"
        ),
        ActionSpec(
            name = "plugin.list",
            summary = "列出已安装的包 id",
            scene = "",
            permission = null,
            effects = "只读，无副作用"
        ),
        ActionSpec(
            name = "plugin.invoke",
            summary = "调用另一个已安装包的指令",
            scene = "",
            permission = null,
            params = listOf(
                ParamSpec("package", "string", true, "目标包 id"),
                ParamSpec("command", "string", true, "目标指令名，不带斜杠"),
                ParamSpec("args", "string", false, "以空格分隔的参数串")
            ),
            effects = "目标包被真实执行，最多联动 3 层"
        )
    )

    private val EVENTS: List<Pair<String, String>> = listOf(
        EVENT_GROUP_MESSAGE to "群里出现一条消息，每条都会触发",
        EVENT_GROUP_MEMBER_ADD to "有新成员入群，只在新成员加入时触发"
    )

    /** 注入给子进程的环境变量里有哪些事件字段。 */
    private val EVENT_FIELDS: List<Pair<String, String>> = listOf(
        "BF_EVENT" to "触发的事件名",
        "BF_TEXT" to "触发消息正文，入群事件为空",
        "BF_MSG_ID" to "触发消息 id，入群事件为空",
        "BF_GROUP" to "群 openid",
        "BF_USER" to "触发者 openid，入群事件是新成员",
        "BF_SCENE" to "group 或 c2c",
        "BF_BOT_ID" to "机器人 appId",
        "BF_BOT_NAME" to "机器人名字",
        "BF_IMAGES" to "消息里的图片地址，空格分隔",
        "BF_IMAGE_COUNT" to "图片数量"
    )

    fun actionNames(): List<String> = SPECS.map { it.name }

    fun permissionOf(action: String): PermissionTag? =
        SPECS.firstOrNull { it.name == action }?.permission

    fun specOf(action: String): ActionSpec? = SPECS.firstOrNull { it.name == action }

    private fun ParamSpec.toJson(): JSONObject {
        val o = JSONObject()
            .put("name", name)
            .put("type", type)
            .put("required", required)
            .put("desc", desc)
        if (min != null) o.put("min", min)
        if (max != null) o.put("max", max)
        if (default.isNotEmpty()) o.put("default", default)
        if (options.isNotEmpty()) o.put("options", JSONArray(options))
        return o
    }

    private fun ActionSpec.toJson(): JSONObject {
        val o = JSONObject()
            .put("name", name)
            .put("summary", summary)
            .put("effects", effects)
        if (scene.isNotEmpty()) o.put("scene", scene)
        if (permission != null) o.put("permission", permission.tag)
        if (params.isNotEmpty()) {
            val arr = JSONArray()
            for (p in params) arr.put(p.toJson())
            o.put("params", arr)
        }
        return o
    }

    private fun limits(): JSONObject = JSONObject()
        .put("maxKickPerCall", MAX_KICK_PER_CALL)
        .put("maxMutePerCall", MAX_MUTE_PER_CALL)
        .put("maxMuteSeconds", MAX_MUTE_SECONDS)
        .put("maxImageBytes", MAX_IMAGE_BYTES)
        .put("maxInvokeDepth", 3)

    private fun eventList(): JSONArray {
        val arr = JSONArray()
        for ((name, desc) in EVENTS) {
            arr.put(JSONObject().put("name", name).put("desc", desc))
        }
        return arr
    }

    private fun eventFields(): JSONArray {
        val arr = JSONArray()
        for ((name, desc) in EVENT_FIELDS) {
            arr.put(JSONObject().put("name", name).put("desc", desc))
        }
        return arr
    }

    /** 完整自描述，注入为 BF_FRAMEWORK，也由 bot.info 的 framework 字段返回。 */
    fun describe(): JSONObject {
        val actions = JSONArray()
        for (s in SPECS) actions.put(s.toJson())
        return JSONObject()
            .put("framework", "BotForge")
            .put("contractVersion", VERSION)
            .put("runtime", "shell")
            .put("host", "Android 手机本地进程，不是云端服务器")
            .put("entryModel", "插件是独立子进程，通过 bf_call 向宿主提交动作，宿主代发 QQ 接口调用")
            .put("actions", actions)
            .put("events", eventList())
            .put("eventFields", eventFields())
            .put("limits", limits())
            .put("permissions", JSONArray(PermissionTag.values().map { it.tag }))
            .put("note", NOTE)
    }

    @Volatile
    private var cachedJson: String? = null

    /** 注入用字符串，构建一次后复用，避免每个事件都重新序列化。 */
    fun describeJson(): String {
        cachedJson?.let { return it }
        synchronized(this) {
            cachedJson?.let { return it }
            val s = describe().toString()
            cachedJson = s
            return s
        }
    }
}
