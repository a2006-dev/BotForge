package com.ajx.botforge.qq

import android.content.Context
import com.ajx.botforge.ai.Intent
import com.ajx.botforge.ai.LearnedProfile
import com.ajx.botforge.ai.Mood
import com.ajx.botforge.ai.Memory
import com.ajx.botforge.ai.tool.Tool
import com.ajx.botforge.ai.tool.ToolSignature
import com.ajx.botforge.data.AuthStore
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.GroupRegistry
import com.ajx.botforge.data.MemberRegistry
import com.ajx.botforge.plugin.PluginGuard
import com.ajx.botforge.plugin.PluginRegistry
import com.ajx.botforge.ui.text.Txt

object ContextBuilder {
    private const val TOOL_DESC_MAX = 300
    private const val PLUGIN_CMD_MAX = 40
    private const val SPEAKER_MAX = 24

    fun escapeXml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun safe(raw: String, limit: Int): String {
        val flat = raw.replace(Regex("\\s+"), " ").trim()
        val cut = if (flat.length <= limit) flat else flat.take(limit) + "…"
        return escapeXml(cut)
    }

    fun botAllowedTools(bot: Config.Bot, ev: BotClient.Event): Boolean {
        if (ev.scene == "c2c") {
            if (!Config.agentEnabled) return false
            if (AuthStore.isOwnerOnly(ev.userOpenId)) return true

            return PluginGuard.check(ev.scene, ev.userOpenId, ev.groupOpenId) == null
        }
        if (ev.scene == "group") {
            if (!Config.agentEnabled) return false

            val cfg = groupCfg(bot, ev.groupOpenId)
            if (cfg != null && !cfg.toolsEnabled) return false
            if (PluginGuard.check(ev.scene, ev.userOpenId, ev.groupOpenId) != null) return false

            return AuthStore.isPrivileged(ev.userOpenId, ev.groupOpenId)
        }

        return false
    }

    fun groupCfg(bot: Config.Bot?, groupOpenId: String): Config.GroupCfg? {
        if (bot == null || groupOpenId.isEmpty()) return null
        return bot.groups.firstOrNull { it.groupOpenId == groupOpenId }
    }

    fun toolsFor(bot: Config.Bot, ev: BotClient.Event, all: List<Tool>): List<Tool> {
        if (ev.scene != "group") return all
        val cfg = groupCfg(bot, ev.groupOpenId) ?: return all
        if (!cfg.toolsEnabled) return emptyList()
        return all.filter { cfg.toolAllowed(it.name) }
    }

    fun pluginAllowed(bot: Config.Bot, ev: BotClient.Event, command: String, packageId: String): Boolean {
        val cfg = groupCfg(bot, ev.groupOpenId) ?: return true
        return cfg.pluginAllowed(command) || cfg.pluginAllowed(packageId)
    }

    fun toolBlockedReason(bot: Config.Bot, ev: BotClient.Event): String? {
        if (ev.scene != "group") return null
        if (!Config.agentEnabled) return Txt.PROMPT_TOOL_OFF_AGENT
        val cfg = groupCfg(bot, ev.groupOpenId) ?: return null
        if (!cfg.toolsEnabled) return Txt.PROMPT_TOOL_OFF_GROUP
        return null
    }

    fun roleLabel(ev: BotClient.Event): String {
        return when (AuthStore.roleOf(ev.userOpenId, ev.groupOpenId)) {
            AuthStore.Role.OWNER -> Txt.PROMPT_ROLE_OWNER
            AuthStore.Role.ADMIN -> Txt.PROMPT_ROLE_ADMIN
            else -> if (ev.scene == "group") Txt.PROMPT_ROLE_USER else Txt.PROMPT_ROLE_STRANGER
        }
    }

    fun systemPrompt(
        ctx: Context,
        bot: Config.Bot,
        persona: Config.Persona?,
        ev: BotClient.Event,
        tools: List<Tool>,
        hint: String,
        mood: String = ""
    ): String {
        val blocks = ArrayList<String>(8)
        blocks.add(identity(bot, ev))
        blocks.add(permissions(roleLabel(ev), tools.isNotEmpty()))
        if (tools.isNotEmpty()) {
            blocks.add(toolList(tools))
            val groupCfg = groupCfg(bot, ev.groupOpenId)
            val filtered = ev.scene == "group" && groupCfg != null &&
                (groupCfg.toolAllow.trim().isNotEmpty() || groupCfg.pluginAllow.trim().isNotEmpty())
            if (filtered) blocks.add(Txt.PROMPT_TOOL_FILTERED_GROUP)
            blocks.add(pluginList(ev, bot))
        }
        blocks.add(dataPaths(ctx))
        blocks.add(personaBlock(persona))
        if (persona != null) {
            val learned = learnedBlock(ctx, persona.id)
            if (learned.isNotBlank()) blocks.add(learned)
        }
        if (hint.isNotBlank()) blocks.add(String.format(Txt.PROMPT_HINT_FMT, hint))
        if (Config.naturalTone) blocks.add(naturalBlock())
        if (persona != null) {
            blocks.add(
                String.format(
                    Txt.PROMPT_PERSONA_VOICE_FMT,
                    persona.name.ifBlank { Txt.PROMPT_PERSONA_THIS_ONE },
                    persona.address.ifBlank { Txt.PROMPT_PERSONA_YOU }
                )
            )
        }
        blocks.add(Txt.PROMPT_OUTPUT_RULE)
        if (Config.moodEnabled) blocks.add(Mood.block(mood))
        return blocks.joinToString("\n\n")
    }

    fun identity(bot: Config.Bot?, ev: BotClient.Event): String {
        val sb = StringBuilder()
        sb.append(Txt.PROMPT_IDENTITY_OPEN).append('\n')
        sb.append(Txt.PROMPT_IDENTITY_ROLE).append('\n')
        sb.append(Txt.PROMPT_IDENTITY_HOST).append('\n')
        if (bot != null) {
            sb.append(String.format(Txt.PROMPT_IDENTITY_NAME_FMT, safe(bot.name.ifBlank { bot.id }, 60)))
                .append('\n')
        }
        sb.append(sceneLine(bot, ev)).append('\n')
        if (bot != null && ev.scene == "group") {
            sb.append(speakerLine(bot, ev)).append('\n')
        }
        sb.append(ownerLine()).append('\n')
        sb.append(Txt.PROMPT_IDENTITY_CLOSE)
        return sb.toString()
    }

    private fun sceneLine(bot: Config.Bot?, ev: BotClient.Event): String {
        if (ev.scene == "group") {
            val g = bot?.let {
                GroupRegistry.groupsOf(it.id).firstOrNull { x -> x.groupOpenId == ev.groupOpenId }
            }
            val cfgNote = bot?.groups?.firstOrNull { it.groupOpenId == ev.groupOpenId }?.note.orEmpty()
            val title = cfgNote
            val memberCount = bot?.let {
                MemberRegistry.membersOf(it.id, ev.groupOpenId).count { m -> !m.hasLeft() }
            } ?: 0
            val short = if (ev.groupOpenId.length > 6) ev.groupOpenId.takeLast(6) else ev.groupOpenId
            return if (title.isNotBlank()) {
                String.format(
                    Txt.PROMPT_IDENTITY_GROUP_FMT,
                    safe(title, 40), safe(short, 20), g?.messageCount ?: 0, memberCount
                )
            } else {
                String.format(
                    Txt.PROMPT_IDENTITY_GROUP_PLAIN_FMT,
                    safe(short, 20), g?.messageCount ?: 0, memberCount
                )
            }
        }
        if (ev.scene == "c2c") {
            val isOwner = AuthStore.isOwnerOnly(ev.userOpenId)
            val name = if (isOwner && AuthStore.ownerName.isNotBlank()) AuthStore.ownerName
            else "用户 " + ev.userOpenId.takeLast(6)
            return if (isOwner) {
                String.format(Txt.PROMPT_IDENTITY_C2C_FMT, safe(name, 60), Txt.PROMPT_ROLE_OWNER)
            } else {
                String.format(Txt.PROMPT_IDENTITY_C2C_PLAIN_FMT, safe(name, 60))
            }
        }
        return Txt.PROMPT_IDENTITY_INTERNAL
    }

    private fun ownerLine(): String {
        if (!AuthStore.hasOwner) return Txt.PROMPT_IDENTITY_OWNER_UNBOUND
        val on = AuthStore.ownerName.ifBlank { "主人 " + AuthStore.ownerOpenId.takeLast(6) }
        return String.format(Txt.PROMPT_IDENTITY_OWNER_FMT, safe(on, 60))
    }

    fun speakerName(bot: Config.Bot, ev: BotClient.Event): String {
        val m = MemberRegistry.member(bot.id, ev.groupOpenId, ev.userOpenId)
        return when {
            m == null -> "群友 " + ev.userOpenId.takeLast(6)
            m.note.isNotBlank() -> m.note
            else -> "群友 " + m.shortId()
        }
    }

    fun withSpeaker(name: String, text: String): String {
        val flat = name.replace(Regex("\\s+"), " ").trim()
        if (flat.isEmpty()) return text
        val cut = if (flat.length <= SPEAKER_MAX) flat else flat.take(SPEAKER_MAX)
        return String.format(Txt.PROMPT_HISTORY_SPEAKER_FMT, cut, text)
    }

    fun historyLine(turn: Memory.Turn): String {
        val flat = turn.content.replace(Regex("\\s+"), " ").trim()
        if (turn.role != "user") return flat
        return withSpeaker(turn.speaker, flat)
    }

    fun speakerLine(bot: Config.Bot, ev: BotClient.Event): String {
        val m = MemberRegistry.member(bot.id, ev.groupOpenId, ev.userOpenId)
        val name = speakerName(bot, ev)
        val role = roleLabel(ev)
        return if (m != null && m.messageCount > 0) {
            String.format(Txt.PROMPT_IDENTITY_SPEAKER_FMT, safe(name, 60), role, m.messageCount)
        } else {
            String.format(Txt.PROMPT_IDENTITY_SPEAKER_NEW_FMT, safe(name, 60), role)
        }
    }

    fun permissions(role: String, toolsMounted: Boolean): String {
        val sb = StringBuilder()
        sb.append(Txt.PROMPT_PERM_OPEN).append('\n')
        sb.append(
            if (toolsMounted) String.format(Txt.PROMPT_PERM_TOOL_ON_FMT, role)
            else String.format(Txt.PROMPT_PERM_TOOL_OFF_FMT, role)
        ).append('\n')
        if (toolsMounted) sb.append(Txt.PROMPT_PERM_OWNER_HINT).append('\n')
        sb.append(Txt.PROMPT_PERM_GUARD).append('\n')
        sb.append(Txt.PROMPT_PERM_CLOSE)
        return sb.toString()
    }

    fun toolList(tools: List<Tool>): String {
        val sb = StringBuilder()
        sb.append(Txt.PROMPT_TOOL_OPEN).append('\n')
        sb.append(String.format(Txt.PROMPT_TOOL_HEAD_FMT, tools.size)).append('\n')
        for (t in tools.distinctBy { it.name }) {
            val sig = ToolSignature.parse(t.parameters)
            sb.append(
                String.format(
                    Txt.PROMPT_TOOL_ITEM_FMT,
                    safe(t.name, 40),
                    safe(sig.fields, 200),
                    safe(t.description, TOOL_DESC_MAX)
                )
            ).append('\n')
            // 参数说明必须要给，否则模型只看到字段名，会自己编参数名和取值范围。
            if (sig.notes.isNotBlank()) {
                sb.append(String.format(Txt.PROMPT_TOOL_ARGS_FMT, safe(sig.notes, 400))).append('\n')
            }
        }
        sb.append(Txt.PROMPT_TOOL_RULE_HOW).append('\n')
        sb.append(Txt.PROMPT_TOOL_RULE_ARGS).append('\n')
        sb.append(Txt.PROMPT_TOOL_RULE_FAIL).append('\n')
        sb.append(Txt.PROMPT_TOOL_RULE_REPLY).append('\n')
        sb.append(Txt.PROMPT_TOOL_CLOSE)
        return sb.toString()
    }

    fun pluginList(ev: BotClient.Event? = null, bot: Config.Bot? = null): String {
        val all = PluginRegistry.groups()
        val groups = if (ev != null && bot != null && ev.scene == "group") {
            val cfg = groupCfg(bot, ev.groupOpenId)
            if (cfg == null) {
                all
            } else {
                all.mapNotNull { g ->
                    val keep = g.commands.filter { c ->
                        cfg.pluginAllowed(c.command) || cfg.pluginAllowed(g.id)
                    }
                    if (keep.isEmpty()) null else g.copy(commands = keep)
                }
            }
        } else {
            all
        }
        val sb = StringBuilder()
        sb.append(Txt.PROMPT_PLUGIN_OPEN).append('\n')
        if (groups.isEmpty()) {
            sb.append(Txt.PROMPT_PLUGIN_EMPTY).append('\n')
        } else {
            val total = groups.sumOf { it.commands.size }
            val detail = total <= PLUGIN_CMD_MAX
            sb.append(
                if (detail) String.format(Txt.PROMPT_PLUGIN_HEAD_FMT, groups.size)
                else String.format(Txt.PROMPT_PLUGIN_HEAD_BRIEF_FMT, groups.size)
            ).append('\n')
            for (p in groups) {
                sb.append(
                    String.format(
                        Txt.PROMPT_PLUGIN_ITEM_FMT,
                        safe(p.name.ifBlank { p.id }, 40),
                        safe(p.id, 40),
                        safe(p.version, 20),
                        safe(p.description, 120)
                    )
                ).append('\n')
                if (detail && p.commands.isNotEmpty()) {
                    for (c in p.commands) {
                        val desc = c.description.ifBlank { c.usage }
                        if (desc.isBlank()) {
                            sb.append(String.format(Txt.PROMPT_PLUGIN_CMD_FMT, safe(c.command, 24)))
                        } else {
                            sb.append(
                                String.format(
                                    Txt.PROMPT_PLUGIN_CMD_DESC_FMT,
                                    safe(c.command, 24),
                                    safe(desc, 60)
                                )
                            )
                        }
                        sb.append('\n')
                    }
                }
            }
        }
        if (groups.isNotEmpty()) sb.append(Txt.PROMPT_PLUGIN_MATCH_RULE).append('\n')
        sb.append(Txt.PROMPT_PLUGIN_CLOSE)
        return sb.toString()
    }

    fun dataPaths(ctx: Context): String {
        val sb = StringBuilder()
        val guest = "/data/data/" + ctx.packageName + "/files"
        sb.append(Txt.PROMPT_DATA_OPEN).append('\n')
        sb.append(Txt.PROMPT_DATA_HEAD).append('\n')
        sb.append(String.format(Txt.PROMPT_DATA_FILES_FMT, guest)).append('\n')
        val root = PluginRegistry.containerDir()
        if (root.isNotBlank()) {
            sb.append(String.format(Txt.PROMPT_DATA_PLUGIN_FMT, root)).append('\n')
        }
        sb.append(Txt.PROMPT_DATA_SHARED).append('\n')
        sb.append(Txt.PROMPT_DATA_HOME).append('\n')
        sb.append(Txt.PROMPT_DATA_DIAG).append('\n')
        sb.append(Txt.PROMPT_DATA_CONFIG).append('\n')
        sb.append(Txt.PROMPT_DATA_CLOSE)
        return sb.toString()
    }

    fun personaBlock(persona: Config.Persona?): String {
        val sb = StringBuilder()
        sb.append(Txt.PROMPT_PERSONA_OPEN).append('\n')
        val prompt = persona?.prompt?.trim().orEmpty()
        sb.append(if (prompt.isEmpty()) Txt.PROMPT_PERSONA_EMPTY else prompt).append('\n')
        val tone = persona?.tone?.trim().orEmpty()
        if (tone.isNotEmpty()) {
            sb.append(String.format(Txt.PROMPT_PERSONA_TONE_FMT, tone)).append('\n')
        }
        val address = persona?.address?.trim().orEmpty()
        if (address.isNotEmpty()) {
            sb.append(String.format(Txt.PROMPT_PERSONA_ADDRESS_FMT, address)).append('\n')
        }
        if (persona != null) {
            sb.append(
                if (persona.memoryEnabled) {
                    String.format(Txt.PROMPT_PERSONA_MEMORY_FMT, persona.memoryDepth)
                } else {
                    Txt.PROMPT_PERSONA_MEMORY_OFF
                }
            ).append('\n')
        }
        sb.append(Txt.PROMPT_PERSONA_SCOPE).append('\n')
        sb.append(Txt.PROMPT_PERSONA_CLOSE)
        return sb.toString()
    }

    fun learnedBlock(ctx: Context, personaId: String): String {
        val items = LearnedProfile.active(ctx, personaId)
        if (items.isEmpty()) return ""
        val sb = StringBuilder()
        sb.append(Txt.PROMPT_LEARNED_OPEN).append('\n')
        sb.append(Txt.PROMPT_LEARNED_HEAD).append('\n')
        for (e in items.take(40)) {
            sb.append(String.format(Txt.PROMPT_LEARNED_ITEM_FMT, safe(e.label(), 8), safe(e.content, 120)))
                .append('\n')
        }
        sb.append(Txt.PROMPT_LEARNED_RULE).append('\n')
        sb.append(Txt.PROMPT_LEARNED_CLOSE)
        return sb.toString()
    }

    fun naturalBlock(): String {
        val sb = StringBuilder()
        sb.append(Txt.PROMPT_NATURAL_OPEN).append('\n')
        sb.append(Txt.PROMPT_NATURAL_HEAD).append('\n')
        sb.append(Txt.PROMPT_NATURAL_ITEM_1).append('\n')
        sb.append(Txt.PROMPT_NATURAL_ITEM_2).append('\n')
        sb.append(Txt.PROMPT_NATURAL_ITEM_3).append('\n')
        sb.append(Txt.PROMPT_NATURAL_ITEM_4).append('\n')
        sb.append(Txt.PROMPT_NATURAL_ITEM_5).append('\n')
        sb.append(Txt.PROMPT_NATURAL_ITEM_6).append('\n')
        sb.append(Txt.PROMPT_NATURAL_RULE).append('\n')
        sb.append(Txt.PROMPT_NATURAL_CLOSE)
        return sb.toString()
    }

    fun shouldSearch(text: String): Boolean = when (Config.searchTrigger) {
        "always" -> true
        "never" -> false
        "keyword" -> Intent.maybeNeedsSearch(text)
        else -> Intent.maybeNeedsSearch(text)
    }
}
