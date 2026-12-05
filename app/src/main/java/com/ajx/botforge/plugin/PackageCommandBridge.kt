package com.ajx.botforge.plugin

import com.ajx.botforge.pkg.PackageCommand
import com.ajx.botforge.pkg.PackageSpec
import com.ajx.botforge.pkg.Runtime
import java.io.File

class CommandHost(
    val id: String,
    val dir: File,
    val runtime: Runtime,
    val manifest: PluginManifest? = null
)

data class HookEntry(
    val host: CommandHost,
    val event: PluginEvent
)

object PackageCommandBridge {

    fun toPluginCommand(cmd: PackageCommand): PluginCommand {
        val name = cmd.command.trim().removePrefix("/").trim().lowercase()
        return PluginCommand(
            command = name,
            description = cmd.description,
            usage = cmd.usage.ifBlank { "/$name" },
            entry = cmd.entry,
            timeout = cmd.timeoutSec,
            scope = cmd.scope,
            confirm = cmd.confirm
        )
    }

    fun hostFor(spec: PackageSpec): CommandHost =
        CommandHost(id = spec.id, dir = spec.dir, runtime = spec.runtime)
}
