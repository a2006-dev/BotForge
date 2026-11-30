package com.ajx.botforge.plugin

import com.ajx.botforge.data.Logger

object PluginRelay {

    private const val MAX_CHAIN = 3

    private val depth = ThreadLocal.withInitial { 0 }

    fun listPackageIds(): List<String> {
        return runCatching {
            PluginRegistry.groups().map { it.id }.distinct()
        }.getOrDefault(emptyList())
    }

    fun invoke(parent: PluginBridge.Ctx, packageId: String, command: String, argText: String): String? {
        val level = depth.get()
        if (level >= MAX_CHAIN) {
            Logger.w("Relay", "联动层级超限，拒绝 $packageId / $command")
            return null
        }
        val target = command.trim().removePrefix("/").trim().lowercase()
        val cmd = CommandIndex.find(packageId, target)
        if (cmd == null) {
            Logger.w("Relay", "目标命令不存在：$packageId / $command")
            return null
        }
        val parts = argText.trim().let {
            if (it.isEmpty()) emptyList() else it.split(Regex("\\s+"))
        }
        val child = PluginBridge.Ctx(
            bot = parent.bot,
            scene = parent.scene,
            groupOpenId = parent.groupOpenId,
            userOpenId = parent.userOpenId,
            messageId = parent.messageId,
            text = argText,
            appContext = parent.appContext
        )
        depth.set(level + 1)
        return try {
            val r = PluginRunner.run(cmd, parts, parent.appContext, child)
            Logger.i("Relay", "$packageId / $command → ${if (r.ok) "ok" else "fail"}")
            r.output
        } catch (e: Exception) {
            Logger.w("Relay", "联动失败 $packageId / $command: ${e.message}")
            null
        } finally {
            depth.set(level)
        }
    }
}

private object CommandIndex {

    fun find(packageId: String, command: String): PluginCommand? {
        val groups = runCatching { PluginRegistry.groups() }.getOrDefault(emptyList())
        val group = groups.firstOrNull { it.id.equals(packageId, ignoreCase = true) }
            ?: return null
        return group.commands.firstOrNull { it.command.equals(command, ignoreCase = true) }
    }
}