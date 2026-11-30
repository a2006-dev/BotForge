package com.ajx.botforge.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.content.Context
import com.ajx.botforge.ai.AiEngine
import com.ajx.botforge.ai.tool.AgentLoop
import com.ajx.botforge.ai.tool.AuditContext
import com.ajx.botforge.ai.tool.BuiltinTools
import com.ajx.botforge.ai.tool.PackageRegistry
import com.ajx.botforge.ai.tool.Tool
import com.ajx.botforge.ai.tool.ToolResult
import com.ajx.botforge.data.Config
import com.ajx.botforge.qq.BotClient
import com.ajx.botforge.qq.ContextBuilder
import com.ajx.botforge.data.Logger
import com.ajx.botforge.ui.components.AppTextField
import com.ajx.botforge.ui.components.EmptyState
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.PickDialog
import com.ajx.botforge.ui.components.RiskConfirmSheet
import com.ajx.botforge.ui.components.RiskConfirmSpec
import com.ajx.botforge.ui.components.RiskLevel
import com.ajx.botforge.ui.components.SmallButton
import com.ajx.botforge.ui.data.BotForgeRepository
import com.ajx.botforge.ui.text.Txt
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private data class ToolTrace(
    val seq: Int,
    val name: String,
    val argsJson: String,
    val success: Boolean,
    val output: String,
    val error: String?,
    val durationMs: Long,
    val note: String
)

private data class ChatTurn(
    val role: String,
    val text: String,
    val isError: Boolean = false,
    val traces: List<ToolTrace> = emptyList(),
    val elapsedMs: Long = 0L,
    val errorDetail: String? = null,
    val toolSkip: AgentLoop.ToolSkip? = null
)

private data class SendOutcome(
    val reply: AgentLoop.RunResult?,
    val elapsedMs: Long,
    val traces: List<ToolTrace>,
    val thrown: String?
)

private class ToolSink {

    private val items = ArrayList<ToolTrace>()
    private var next = 1

    @Synchronized
    fun record(name: String, argsJson: String, result: ToolResult, durationMs: Long) {
        items.add(
            ToolTrace(
                seq = next,
                name = name,
                argsJson = argsJson,
                success = result.success,
                output = result.content,
                error = result.error,
                durationMs = durationMs,
                note = noteOf(result)
            )
        )
        next += 1
    }

    @Synchronized
    fun drain(): List<ToolTrace> {
        val out = items.toList()
        items.clear()
        return out
    }
}

private class RecordingTool(
    private val delegate: Tool,
    private val sink: ToolSink
) : Tool {

    override val name: String get() = delegate.name
    override val description: String get() = delegate.description
    override val parameters: JSONObject get() = delegate.parameters

    override val packageId: String? get() = delegate.packageId

    override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
        val argsJson = redactArgs(args)
        val started = System.currentTimeMillis()
        val result = try {
            delegate.run(ctx, args)
        } catch (e: Throwable) {
            ToolResult.fail("${e.javaClass.simpleName}: ${e.message ?: Txt.TEST_NO_DETAIL}")
        }
        sink.record(name, argsJson, result, System.currentTimeMillis() - started)
        return result
    }
}

private fun noteOf(result: ToolResult): String {
    if (result.success) return Txt.TEST_NOTE_OK
    val content = result.content
    if (content.contains("确认码") || content.contains("需要用户确认")) {
        return Txt.TEST_NOTE_ASK_BLOCKED
    }
    return Txt.TEST_NOTE_FAILED
}

private val SENSITIVE_KEYS = listOf(
    "key", "token", "secret", "password", "passwd", "authorization", "cookie", "credential"
)

private fun redactArgs(args: JSONObject): String {
    return try {
        val copy = JSONObject(args.toString())
        redactObject(copy)
        copy.toString(2)
    } catch (e: Exception) {
        args.toString()
    }
}

private fun redactObject(obj: JSONObject) {
    val keyIter = obj.keys()
    val keyList = ArrayList<String>()
    while (keyIter.hasNext()) keyList.add(keyIter.next())
    keyList.forEach { key ->
        when (val value = obj.opt(key)) {
            is JSONObject -> redactObject(value)
            is JSONArray -> redactArray(value)
            is String -> {
                val lowerKey = key.lowercase()
                val sensitive = SENSITIVE_KEYS.any { word -> lowerKey.contains(word) }
                if (sensitive) obj.put(key, Txt.TEST_ARGS_REDACTED)
            }
        }
    }
}

private fun redactArray(arr: JSONArray) {
    for (i in 0 until arr.length()) {
        when (val v = arr.opt(i)) {
            is JSONObject -> redactObject(v)
            is JSONArray -> redactArray(v)
        }
    }
}

private fun lastHttpProblem(mark: Int): String? {
    val all = Logger.snapshot()
    val fresh = if (mark in 0..all.size) all.drop(mark) else all
    for (i in fresh.indices.reversed()) {
        val t = fresh[i].text
        if (t.contains("HTTP ") || t.contains("请求失败") ||
            t.contains("响应缺少") || t.contains("响应 choices 为空") ||
            t.contains("tool_calls 结构异常")
        ) return t
    }
    return null
}

private fun buildSystemPrompt(
    ctx: Context,
    persona: Config.Persona?,
    tools: List<Tool>
): String {
    val ev = BotClient.Event("internal", "", "", "", "", JSONObject())
    val blocks = ArrayList<String>(7)
    blocks.add(ContextBuilder.identity(null, ev))
    blocks.add(ContextBuilder.permissions(Txt.PROMPT_ROLE_OWNER, tools.isNotEmpty()))
    if (tools.isNotEmpty()) {
        blocks.add(ContextBuilder.toolList(tools))
        blocks.add(ContextBuilder.pluginList())
    }
    blocks.add(ContextBuilder.dataPaths(ctx))
    blocks.add(ContextBuilder.personaBlock(persona))
    blocks.add(Txt.PROMPT_OUTPUT_RULE)
    return blocks.joinToString("\n\n")
}

@Composable
fun TestChatScreen(onBack: () -> Unit) {
    val c = botColors
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val repo = remember { BotForgeRepository() }
    val lifecycleOwner = LocalLifecycleOwner.current

    remember { BuiltinTools.ensureRegistered(); 0 }

    var personas by remember { mutableStateOf<List<Config.Persona>>(emptyList()) }
    var models by remember { mutableStateOf<List<Config.Model>>(emptyList()) }
    var listError by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }

    var personaId by remember { mutableStateOf("") }
    var modelId by remember { mutableStateOf("") }
    var toolsArmed by remember { mutableStateOf(false) }
    var armPending by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    var turns by remember { mutableStateOf<List<ChatTurn>>(emptyList()) }
    var showPersonaPick by remember { mutableStateOf(false) }
    var showModelPick by remember { mutableStateOf(false) }
    var armSpec by remember { mutableStateOf<RiskConfirmSpec?>(null) }

    val history = remember { mutableStateListOf<AiEngine.Msg>() }
    val listState = rememberLazyListState()

    suspend fun reloadLists() {
        refreshing = true
        try {
            val fresh = withContext(Dispatchers.IO) {
                repo.models() to repo.personas()
            }
            models = fresh.first
            personas = fresh.second
            listError = null
            if (models.none { it.id == modelId }) {
                modelId = models.firstOrNull()?.id.orEmpty()
            }
            if (personaId.isNotEmpty() && personas.none { it.id == personaId }) {
                personaId = ""
            }
        } catch (e: Exception) {
            listError = e.message ?: Txt.READ_FAILED
        } finally {
            refreshing = false
        }
    }

    LaunchedEffect(Unit) {
        reloadLists()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch { reloadLists() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(turns.size) {
        if (turns.isNotEmpty()) listState.animateScrollToItem(turns.size - 1)
    }

    val selectedModel = models.firstOrNull { it.id == modelId }
    val selectedPersona = personas.firstOrNull { it.id == personaId }
    val toolCount = remember(toolsArmed) {
        if (toolsArmed) PackageRegistry.activeTools().size else 0
    }

    fun push(t: ChatTurn) {
        turns = turns + t
    }

    fun send() {
        val text = input.trim()
        if (text.isEmpty() || running) return
        val model = selectedModel
        if (model == null) {
            push(ChatTurn(role = "ai", text = Txt.TEST_NO_MODEL_CONFIG, isError = true))
            return
        }
        val persona = selectedPersona
        val useTools = toolsArmed
        input = ""
        push(ChatTurn(role = "user", text = text))
        running = true

        val sink = ToolSink()
        val logMark = Logger.snapshot().size
        val historySnapshot = history.toList()

        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                try {
                    val raw: List<Tool> = if (useTools) PackageRegistry.activeTools() else emptyList()
                    val wrapped = raw.map { RecordingTool(it, sink) }
                    val system = buildSystemPrompt(
                        ctx = ctx,
                        persona = persona,
                        tools = wrapped
                    )
                    val started = System.currentTimeMillis()
                    val r = AgentLoop.run(
                        model = model,
                        system = system,
                        history = historySnapshot,
                        user = text,
                        temperature = persona?.temperature ?: 0.8f,
                        maxTokens = persona?.maxTokens ?: model.maxTokens,
                        tools = wrapped,
                        auditCtx = AuditContext(
                            botId = "test_chat",
                            scene = "internal",
                            userOpenId = null
                        )
                    )
                    SendOutcome(r, System.currentTimeMillis() - started, sink.drain(), null)
                } catch (e: Throwable) {
                    SendOutcome(
                        null, 0L, sink.drain(),
                        "${e.javaClass.simpleName}: ${e.message ?: Txt.TEST_NO_DETAIL}"
                    )
                }
            }
            running = false

            if (outcome.thrown != null) {
                push(
                    ChatTurn(
                        role = "ai",
                        text = Txt.TEST_THROWN,
                        isError = true,
                        traces = outcome.traces,
                        errorDetail = outcome.thrown
                    )
                )
                return@launch
            }

            val reply = outcome.reply
            if (reply == null) {
                push(
                    ChatTurn(
                        role = "ai",
                        text = Txt.TEST_NO_REPLY,
                        isError = true,
                        traces = outcome.traces,
                        elapsedMs = outcome.elapsedMs,
                        errorDetail = lastHttpProblem(logMark)
                            ?: Txt.TEST_NO_HTTP_STATUS
                    )
                )
                return@launch
            }

            val answerText = reply.text.ifEmpty { Txt.TEST_TOOLCALL_ONLY_BODY }
            history.add(AiEngine.Msg("user", text))
            history.add(AiEngine.Msg("assistant", answerText))
            while (history.size > 40) history.removeAt(0)

            push(
                ChatTurn(
                    role = "ai",
                    text = answerText,
                    traces = outcome.traces,
                    elapsedMs = outcome.elapsedMs,
                    toolSkip = reply.toolSkip
                )
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg1)
    ) {
        PageTopBar(
            title = Txt.SET_ACTION_TESTCHAT,
            subtitle = Txt.TEST_SUBTITLE,
            onBack = onBack,
            actions = {
                SmallButton(
                    text = Txt.CLEAR,
                    enabled = !running,
                    onClick = {
                        turns = emptyList()
                        history.clear()
                    }
                )
            }
        )

        if (listError != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = String.format(Locale.US, Txt.TEST_LIST_LOAD_FAILED_FMT, listError.orEmpty()),
                    color = c.danger,
                    fontSize = FontSize.caption,
                    modifier = Modifier.weight(1f)
                )
                SmallButton(
                    text = Txt.TEST_LIST_RETRY,
                    enabled = !refreshing,
                    onClick = { scope.launch { reloadLists() } }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            SmallButton(
                text = selectedPersona?.name ?: Txt.TEST_PERSONA_NONE,
                onClick = {
                    scope.launch { reloadLists() }
                    showPersonaPick = true
                }
            )
            SmallButton(
                text = selectedModel?.name ?: Txt.TEST_MODEL_PICK_REQUIRED,
                primary = selectedModel == null,
                onClick = {
                    scope.launch { reloadLists() }
                    showModelPick = true
                }
            )
            SmallButton(
                text = if (refreshing) Txt.TEST_LIST_REFRESHING else Txt.TEST_LIST_REFRESH,
                enabled = !refreshing,
                onClick = { scope.launch { reloadLists() } }
            )
            Spacer(Modifier.width(Spacing.xs))
            SmallButton(
                text = if (toolsArmed) String.format(Locale.US, Txt.TEST_TOOLS_ON_FMT, toolCount) else Txt.TEST_TOOLS_OFF,
                primary = toolsArmed,
                enabled = !running && (toolsArmed || selectedModel?.type != "anthropic"),
                onClick = {
                    if (toolsArmed) {
                        toolsArmed = false
                        armPending = false
                    } else if (armPending) {
                        armSpec = RiskConfirmSpec(
                            level = RiskLevel.L2,
                            action = Txt.TEST_ARM_ACTION,
                            consequence = Txt.TEST_ARM_CONSEQUENCE,
                            facts = listOf(
                                String.format(Locale.US, Txt.TEST_ARM_FACT_TOOL_COUNT_FMT, PackageRegistry.activeTools().size),
                                Txt.TEST_ARM_FACT_ASK,
                                Txt.TEST_ARM_FACT_TOGGLE_OFF
                            )
                        )
                    } else {
                        armPending = true
                    }
                }
            )
        }

        if (toolsArmed || armPending) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.md)
                    .background(c.dangerGhost, RoundedCornerShape(Radius.md))
                    .border(Sizes.hairline, c.danger.copy(alpha = 0.5f), RoundedCornerShape(Radius.md))
                    .padding(horizontal = Spacing.md, vertical = Spacing.sm)
            ) {
                Column {
                    Text(
                        text = if (toolsArmed) Txt.TEST_WARN_ARMED else Txt.TEST_WARN_ARM_PENDING,
                        color = c.danger,
                        fontSize = FontSize.small,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(Spacing.xxs))
                    Text(
                        text = if (toolsArmed) {
                            String.format(Locale.US, Txt.TEST_WARN_ARMED_DESC_FMT, toolCount)
                        } else {
                            Txt.TEST_WARN_ARM_PENDING_DESC
                        },
                        color = c.textMid,
                        fontSize = FontSize.caption
                    )
                }
            }
        }

        if (selectedModel?.type == "anthropic") {
            Text(
                text = Txt.TEST_ANTHROPIC_DISABLED,
                color = c.warning,
                fontSize = FontSize.caption,
                modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm)
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (turns.isEmpty()) {
                EmptyState(
                    title = Txt.TEST_EMPTY_TITLE,
                    description = Txt.TEST_EMPTY_DESC,
                    icon = "💬",
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    items(turns) { turn ->
                        if (turn.role == "user") {
                            UserBubble(turn.text)
                        } else {
                            AiBubble(turn)
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.bg2)
                .padding(Spacing.md)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.weight(1f)) {
                    AppTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = Txt.TEST_INPUT_HINT,
                        singleLine = false,
                        minHeight = 56.dp
                    )
                }
                Spacer(Modifier.width(Spacing.sm))
                SmallButton(
                    text = if (running) Txt.TEST_RUNNING else Txt.TEST_SEND,
                    primary = true,
                    enabled = !running && input.isNotBlank(),
                    onClick = { send() }
                )
            }
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = Txt.TEST_MEMORY_NOTE,
                color = c.textLow,
                fontSize = FontSize.caption
            )
        }
    }

    val armSpecNow = armSpec
    if (armSpecNow != null) {
        RiskConfirmSheet(
            spec = armSpecNow,
            onConfirm = {
                armSpec = null
                toolsArmed = true
                armPending = false
            },
            onDismiss = {
                armSpec = null
                armPending = false
            }
        )
    }

    if (showPersonaPick) {
        val options = listOf(Txt.TEST_PERSONA_NONE to Txt.TEST_PERSONA_NONE_DESC) +
            personas.map {
                it.name to String.format(Locale.US, Txt.TEST_PERSONA_META_FMT, it.temperature, it.maxTokens)
            }
        val current = if (selectedPersona == null) 0 else personas.indexOf(selectedPersona) + 1
        PickDialog(
            title = Txt.TEST_PERSONA_PICK_TITLE,
            options = options,
            selectedIndex = current,
            onPick = { idx ->
                personaId = if (idx == 0) "" else personas[idx - 1].id
                showPersonaPick = false
            },
            onDismiss = { showPersonaPick = false }
        )
    }

    if (showModelPick) {
        if (models.isEmpty()) {
            PickDialog(
                title = Txt.TEST_NO_MODEL_TITLE,
                options = listOf(Txt.TEST_EMPTY_VALUE to Txt.TEST_NO_MODEL_HINT),
                selectedIndex = -1,
                onPick = { showModelPick = false },
                onDismiss = { showModelPick = false }
            )
        } else {
            val options = models.map { it.name to "${it.model} · ${it.type}" }
            val current = models.indexOfFirst { it.id == modelId }
            PickDialog(
                title = Txt.TEST_MODEL_PICK_TITLE,
                options = options,
                selectedIndex = current,
                onPick = { idx ->
                    modelId = models[idx].id
                    if (models[idx].type == "anthropic") {
                        toolsArmed = false
                        armPending = false
                    }
                    showModelPick = false
                },
                onDismiss = { showModelPick = false }
            )
        }
    }
}

@Composable
private fun UserBubble(text: String) {
    val c = botColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .background(c.brand, RoundedCornerShape(Radius.lg))
                .padding(horizontal = Spacing.md, vertical = Spacing.sm)
        ) {
            Text(
                text = text,
                color = c.textInverse,
                fontSize = FontSize.body
            )
        }
    }
}

@Composable
private fun AiBubble(turn: ChatTurn) {
    val c = botColors
    var expanded by remember(turn) { mutableStateOf(false) }
    val hasTraces = turn.traces.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth(0.94f)
            .background(c.bg2, RoundedCornerShape(Radius.lg))
            .border(
                Sizes.hairline,
                if (turn.isError) c.danger.copy(alpha = 0.6f) else c.line,
                RoundedCornerShape(Radius.lg)
            )
            .padding(Spacing.md)
    ) {
        Text(
            text = turn.text,
            color = if (turn.isError) c.danger else c.textHigh,
            fontSize = FontSize.body
        )

        if (turn.errorDetail != null) {
            Spacer(Modifier.height(Spacing.sm))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.dangerGhost, RoundedCornerShape(Radius.sm))
                    .padding(Spacing.sm)
            ) {
                Column {
                    Text(
                        text = Txt.TEST_ERROR_DETAIL_TITLE,
                        color = c.danger,
                        fontSize = FontSize.caption,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(Spacing.xxs))
                    Text(
                        text = turn.errorDetail,
                        color = c.textMid,
                        fontSize = FontSize.caption,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        val skipNote = when (turn.toolSkip) {
            AgentLoop.ToolSkip.PROTOCOL_UNSUPPORTED -> Txt.TEST_TOOL_SKIP_ANTHROPIC
            AgentLoop.ToolSkip.NO_TOOLS_CONFIGURED -> Txt.TEST_TOOL_SKIP_NO_TOOLS
            null -> null
        }
        if (skipNote != null) {
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = skipNote,
                color = c.warning,
                fontSize = FontSize.caption
            )
        }

        if (hasTraces) {
            Spacer(Modifier.height(Spacing.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = (if (expanded) "▾ " else "▸ ") +
                        String.format(Locale.US, Txt.TEST_TRACE_COUNT_FMT, turn.traces.size),
                    color = c.brand,
                    fontSize = FontSize.small,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = String.format(Locale.US, Txt.TEST_TRACE_TOTAL_MS_FMT, turn.traces.sumOf { it.durationMs }),
                    color = c.textLow,
                    fontSize = FontSize.caption
                )
            }

            if (expanded) {
                for (trace in turn.traces) {
                    ToolTraceCard(trace)
                    Spacer(Modifier.height(Spacing.sm))
                }
            }
        }

        if (turn.elapsedMs > 0L) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = if (hasTraces) {
                    String.format(Locale.US, Txt.TEST_ELAPSED_WITH_TOOLS_FMT, turn.elapsedMs, turn.traces.size)
                } else {
                    String.format(Locale.US, Txt.TEST_ELAPSED_FMT, turn.elapsedMs)
                },
                color = c.textLow,
                fontSize = FontSize.caption
            )
        }
    }
}

@Composable
private fun ToolTraceCard(trace: ToolTrace) {
    val c = botColors
    val toneColor = when {
        !trace.success -> c.danger
        else -> c.success
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg3, RoundedCornerShape(Radius.sm))
            .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.sm))
            .padding(Spacing.sm)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "#" + trace.seq + " " + trace.name,
                color = c.textHigh,
                fontSize = FontSize.small,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(
                text = trace.note,
                color = toneColor,
                fontSize = FontSize.micro
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = trace.durationMs.toString() + " ms",
                color = if (trace.durationMs > 3000L) c.warning else c.textMid,
                fontSize = FontSize.micro,
                fontFamily = FontFamily.Monospace
            )
        }

        Spacer(Modifier.height(Spacing.xs))
        Text(text = Txt.TEST_TRACE_ARGS, color = c.textLow, fontSize = FontSize.micro)
        Spacer(Modifier.height(Spacing.xxs))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 200.dp)
                .background(c.bg1, RoundedCornerShape(Radius.xs))
                .padding(Spacing.sm)
        ) {
            Text(
                text = trace.argsJson,
                color = c.textMid,
                fontSize = FontSize.micro,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.verticalScroll(rememberScrollState())
            )
        }

        Spacer(Modifier.height(Spacing.sm))
        Text(
            text = if (trace.success) Txt.TEST_TRACE_RESULT_OK else Txt.TEST_TRACE_RESULT_FAIL,
            color = c.textLow,
            fontSize = FontSize.micro
        )
        Spacer(Modifier.height(Spacing.xxs))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 240.dp)
                .background(c.bg1, RoundedCornerShape(Radius.xs))
                .padding(Spacing.sm)
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (trace.error != null && trace.error.isNotBlank()) {
                    Text(
                        text = trace.error,
                        color = c.danger,
                        fontSize = FontSize.micro,
                        fontFamily = FontFamily.Monospace
                    )
                    if (trace.output.isNotBlank()) Spacer(Modifier.height(Spacing.xs))
                }
                Text(
                    text = trace.output.ifBlank { Txt.TEST_EMPTY_VALUE },
                    color = c.textMid,
                    fontSize = FontSize.micro,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}