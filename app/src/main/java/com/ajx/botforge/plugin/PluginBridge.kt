package com.ajx.botforge.plugin

import android.content.Context
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import com.ajx.botforge.pkg.PermissionTag
import com.ajx.botforge.qq.QqApi
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object PluginBridge {

    const val DIR_NAME = ".bridge"

    const val HELPER_NAME = "bf_api.sh"

    const val ENV_DIR = "BF_BRIDGE_DIR"

    const val ENV_HELPER = "BF_BRIDGE_SH"

    const val VERSION = 1

    private const val POLL_MS = 30L

    private const val MAX_REQ_BYTES = 64 * 1024

    private const val REQ_PREFIX = "req."

    private const val RES_PREFIX = "res."

    val ACTIONS: List<String> = listOf(
        "bot.info",
        "reply.text",
        "reply.card",
        "reply.image",
        "group.kick",
        "group.mute",
        "group.unmute",
        "group.recall",
        "group.join_list",
        "group.join_review",
        "device.info",
        "device.time",
        "device.location",
        "device.permissions",
        "device.settings",
        "plugin.list",
        "plugin.invoke"
    )

    class Ctx(
        val bot: Config.Bot?,
        val scene: String = "",
        val groupOpenId: String = "",
        val userOpenId: String = "",
        val messageId: String = "",
        val text: String = "",
        val appContext: Context,
        val images: List<String> = emptyList()
    )

    fun dirOf(hostDir: File): File = File(hostDir, DIR_NAME)

    fun env(hostDir: File): List<Pair<String, String>> {
        val dir = dirOf(hostDir).absolutePath
        return listOf(
            ENV_DIR to dir,
            ENV_HELPER to (dir + "/" + HELPER_NAME)
        )
    }

    fun prepare(context: Context, hostDir: File): File? {
        val dir = dirOf(hostDir)
        if (!dir.exists() && !dir.mkdirs()) {
            Logger.w("Plugin", "桥接目录创建失败：${dir.absolutePath}")
            return null
        }
        val helper = File(dir, HELPER_NAME)
        val copied = runCatching {
            context.assets.open("plugin_bridge.sh").use { input ->
                helper.outputStream().use { output -> input.copyTo(output) }
            }
        }.isSuccess
        if (!copied) {
            Logger.w("Plugin", "桥接脚本写入失败")
            return null
        }
        dir.listFiles()?.forEach { f ->
            if (f.name.endsWith(".json")) f.delete()
        }
        return dir
    }

    class Server(
        private val dir: File,
        private val ctx: Ctx
    ) {
        @Volatile private var stopped = false

        private val worker = Thread({ loop() }, "plugin-bridge").also {
            it.isDaemon = true
        }

        fun start() {
            worker.start()
        }

        fun stop() {
            stopped = true
            runCatching { worker.join(400) }
        }

        private fun loop() {
            while (!stopped) {
                runCatching { drain() }
                runCatching { Thread.sleep(POLL_MS) }
            }
        }

        private fun drain() {
            val files = dir.listFiles() ?: return
            for (f in files) {
                if (!f.isFile) continue
                if (!f.name.startsWith(REQ_PREFIX) || !f.name.endsWith(".json")) continue
                val seq = f.name.removePrefix(REQ_PREFIX).removeSuffix(".json")
                if (seq.isEmpty() || seq.any { it !in '0'..'9' }) continue
                val raw = if (f.length() > MAX_REQ_BYTES) "" else runCatching {
                    f.readText(Charsets.UTF_8)
                }.getOrDefault("")
                f.delete()
                val res = runCatching { handle(raw) }.getOrElse { e ->
                    error(e.message ?: "调用异常")
                }
                runCatching {
                    File(dir, RES_PREFIX + seq + ".json").writeText(res, Charsets.UTF_8)
                }
            }
        }

        private fun handle(raw: String): String {
            if (raw.isEmpty()) return error("请求为空或过大")
            val req = runCatching { JSONObject(raw) }.getOrNull() ?: return error("请求不是合法 JSON")
            val action = req.optString("action").trim()
            if (action.isEmpty()) return error("缺少 action")
            val args = req.optJSONObject("args") ?: JSONObject()
            val need = requiredPermission(action)
            if (need != null) {
                val hostDir = dir.parentFile
                val declared = if (hostDir != null) declaredPermissions(hostDir) else emptySet()
                if (!declared.contains(need)) {
                    Logger.w("Plugin", "拒绝 $action：包未声明权限 ${need.tag}")
                    return error(deniedReason(need))
                }
            }
            return call(ctx, action, args)
        }
    }

    /** 桥接里真正会动别人/读设备状态的 action，都要先对得上清单里的权限声明。 */
    private fun requiredPermission(action: String): PermissionTag? = when (action) {
        "group.kick",
        "group.mute",
        "group.unmute",
        "group.recall",
        "group.join_review",
        "device.info",
        "device.time",
        "device.location",
        "device.permissions",
        "device.settings" -> PermissionTag.SENSITIVE_DATA
        else -> null
    }

    private fun declaredPermissions(hostDir: File): Set<PermissionTag> {
        val spec = runCatching {
            PluginRegistry.v2Packages().firstOrNull {
                it.dir.absolutePath == hostDir.absolutePath
            }
        }.getOrNull()
        if (spec != null) return spec.permissions.map { it.tag }.toSet()
        val legacy = runCatching {
            PluginRegistry.all().firstOrNull { it.dir.absolutePath == hostDir.absolutePath }
        }.getOrNull() ?: return emptySet()
        return legacy.permissions.mapNotNull { PermissionTag.parse(it) }.toSet()
    }

    private fun deniedReason(tag: PermissionTag): String =
        "这个包没有声明「${tag.tag}」权限，本次调用被拒绝。" +
            "把 permissions 里的 ${tag.tag} 补上并重新安装后再试。"

    private fun error(reason: String): String =
        JSONObject().put("ok", false).put("error", reason).toString()

    private fun done(data: String): String {
        val out = JSONObject().put("ok", true)
        val parsed = runCatching { JSONObject(data) }.getOrNull()
        if (parsed != null) {
            out.put("data", parsed)
        } else if (data.isEmpty()) {
            out.put("data", JSONObject())
        } else {
            out.put("data", data)
        }
        return out.toString()
    }

    fun call(ctx: Ctx, action: String, args: JSONObject): String {
        val device = DeviceBridge.call(ctx.appContext, action, args)
        if (device != null) return done(device)
        if (action == "plugin.invoke") {
            val target = args.optString("package").trim()
            val command = args.optString("command").trim().removePrefix("/")
            if (target.isEmpty() || command.isEmpty()) return error("package 与 command 不能为空")
            val out = PluginRelay.invoke(ctx, target, command, args.optString("args"))
            if (out == null) return error("调用失败：$target")
            return done(JSONObject().put("output", out).toString())
        }
        if (action == "plugin.list") {
            return done(JSONObject().put("packages", PluginRelay.listPackageIds()).toString())
        }
        val bot = ctx.bot ?: return error("当前没有关联的机器人")
        return try {
            val body = when (action) {
                "bot.info" -> botInfo(ctx).toString()
                "reply.text" -> replyText(bot, ctx, args)
                "reply.card" -> replyCard(bot, ctx, args)
                "reply.image" -> replyImage(bot, ctx, args)
                "group.kick" -> {
                    needGroup(ctx)
                    okOf(QqApi.kickGroupMembers(bot, ctx.groupOpenId, args.optString("members")))
                }
                "group.mute" -> {
                    needGroup(ctx)
                    okOf(
                        QqApi.muteGroupMembers(
                            bot, ctx.groupOpenId, args.optString("members"), args.optLong("seconds", 600L)
                        )
                    )
                }
                "group.unmute" -> {
                    needGroup(ctx)
                    okOf(QqApi.unmuteGroupMembers(bot, ctx.groupOpenId, args.optString("members")))
                }
                "group.recall" -> {
                    needGroup(ctx)
                    val mid = args.optString("message_id").ifEmpty { ctx.messageId }
                    okOf(QqApi.recallGroupMessage(bot, ctx.groupOpenId, mid))
                }
                "group.join_list" -> {
                    needGroup(ctx)
                    okOf(
                        QqApi.listJoinRequests(
                            bot, ctx.groupOpenId, args.optString("cursor"), args.optInt("limit", 20)
                        )
                    )
                }
                "group.join_review" -> {
                    needGroup(ctx)
                    okOf(
                        QqApi.reviewJoinRequest(
                            bot,
                            ctx.groupOpenId,
                            args.optString("member_openid"),
                            args.optString("join_request_id"),
                            args.optString("op") == "approve",
                            args.optString("reject_reason")
                        )
                    )
                }
                else -> return error("未知能力：$action")
            }
            done(body)
        } catch (e: Exception) {
            Logger.w("Plugin", "桥接 $action 失败：${e.message}")
            error(e.message ?: "调用异常")
        }
    }

    private fun botInfo(ctx: Ctx): JSONObject = JSONObject()
        .put("appId", ctx.bot?.appId ?: "")
        .put("name", ctx.bot?.name ?: "")
        .put("scene", ctx.scene)
        .put("groupOpenId", ctx.groupOpenId)
        .put("userOpenId", ctx.userOpenId)
        .put("messageId", ctx.messageId)
        .put("text", ctx.text)
        .put("images", JSONArray(ctx.images))
        .put("actions", JSONArray(ACTIONS))
        .put("bridgeVersion", VERSION)

    private fun needGroup(ctx: Ctx) {
        if (ctx.scene != "group" || ctx.groupOpenId.isEmpty()) {
            throw IllegalStateException("该能力仅在群聊场景可用")
        }
    }

    private fun okOf(r: QqApi.CallResult): String {
        if (!r.ok) throw IllegalStateException(r.describe())
        return r.body
    }

    private fun replyText(bot: Config.Bot, ctx: Ctx, args: JSONObject): String {
        val text = args.optString("text")
        if (text.isEmpty()) throw IllegalStateException("text 不能为空")
        val private = args.optString("target") == "private"
        val quoteOff = args.optString("quote") == "false"
        val mid = if (private || quoteOff) null else ctx.messageId.ifEmpty { null }
        val ok = when {
            private && ctx.userOpenId.isNotEmpty() ->
                QqApi.sendC2C(bot, ctx.userOpenId, text, null, 1)
            ctx.scene == "group" -> QqApi.sendGroup(bot, ctx.groupOpenId, text, mid, 1)
            ctx.scene == "c2c" -> QqApi.sendC2C(bot, ctx.userOpenId, text, mid, 1)
            else -> false
        }
        if (!ok) throw IllegalStateException("消息发送失败")
        return ""
    }

    private fun replyImage(bot: Config.Bot, ctx: Ctx, args: JSONObject): String {
        val path = args.optString("path").trim()
        if (path.isEmpty()) throw IllegalStateException("path 不能为空")
        val f = java.io.File(path)
        if (!f.isFile) throw IllegalStateException("文件不存在：$path")
        if (f.length() > 10L * 1024 * 1024) throw IllegalStateException("图片超过 10MB，发不出去")
        val target = if (ctx.scene == "group") ctx.groupOpenId else ctx.userOpenId
        if (target.isEmpty()) throw IllegalStateException("缺少发送目标")
        val bytes = f.readBytes()
        val ok = QqApi.sendImage(
            bot = bot,
            scene = ctx.scene,
            targetOpenId = target,
            fileName = f.name,
            bytes = bytes,
            msgId = ctx.messageId.ifEmpty { null },
            msgSeq = 1
        )
        if (!ok) throw IllegalStateException("图片发送失败")
        return ""
    }

    private fun replyCard(bot: Config.Bot, ctx: Ctx, args: JSONObject): String {
        val markdown = args.optString("markdown")
        val plain = args.optString("plain").ifEmpty { markdown }
        if (plain.isEmpty()) throw IllegalStateException("plain 与 markdown 不能同时为空")
        val target = if (ctx.scene == "group") ctx.groupOpenId else ctx.userOpenId
        if (target.isEmpty()) throw IllegalStateException("缺少发送目标")
        val ok = QqApi.sendCard(
            bot = bot,
            scene = ctx.scene,
            targetOpenId = target,
            msgType = if (markdown.isEmpty()) 0 else 2,
            content = if (markdown.isEmpty()) plain else markdown,
            keyboard = args.optJSONObject("keyboard"),
            msgId = ctx.messageId.ifEmpty { null },
            seq = 1
        )
        if (!ok) throw IllegalStateException("卡片发送失败")
        return ""
    }
}