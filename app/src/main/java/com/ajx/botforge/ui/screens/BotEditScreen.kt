package com.ajx.botforge.ui.screens

import com.ajx.botforge.ui.text.Txt

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import com.ajx.botforge.data.Config
import com.ajx.botforge.qq.ConfigApplyCoordinator
import com.ajx.botforge.ui.components.InfoRow
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.ConfirmDialog
import com.ajx.botforge.ui.components.PasswordField
import com.ajx.botforge.ui.components.PickDialog
import com.ajx.botforge.ui.components.PrimaryButton
import com.ajx.botforge.ui.components.SectionHeader
import com.ajx.botforge.ui.components.SmallButton
import com.ajx.botforge.ui.components.StatusBadge
import com.ajx.botforge.ui.components.StatusTone
import com.ajx.botforge.ui.components.TextButton
import com.ajx.botforge.ui.components.ToggleRow
import com.ajx.botforge.ui.components.FormField
import com.ajx.botforge.ui.data.BotForgeRepository
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.LineHeight
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun BotEditScreen(
    botId: String,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val c = botColors
    val repo = remember { BotForgeRepository() }
    val scope = rememberCoroutineScope()

    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    var name by remember { mutableStateOf("") }
    var appId by remember { mutableStateOf("") }
    var appSecret by remember { mutableStateOf("") }
    var personaId by remember { mutableStateOf("") }
    var modelId by remember { mutableStateOf("") }
    var enabled by remember { mutableStateOf(true) }
    var intents by remember { mutableStateOf(Config.GROUP_INTENTS) }
    var memberEvent by remember { mutableStateOf(false) }
    var welcomeOn by remember { mutableStateOf(false) }
    var welcomeText by remember { mutableStateOf("") }
    var intentProbeFailed by remember { mutableStateOf(false) }

    var personas by remember { mutableStateOf<List<Config.Persona>>(emptyList()) }
    var models by remember { mutableStateOf<List<Config.Model>>(emptyList()) }
    var otherBots by remember { mutableStateOf<List<Config.Bot>>(emptyList()) }

    var showPersonaPick by remember { mutableStateOf(false) }
    var showModelPick by remember { mutableStateOf(false) }

    var savedId by remember { mutableStateOf("") }
    var savedBot by remember { mutableStateOf<Config.Bot?>(null) }
    var savedNotice by remember { mutableStateOf<String?>(null) }
    var savedStale by remember { mutableStateOf(false) }
    var runtimeRevision by remember { mutableStateOf(0) }

    var initialSnapshot by remember { mutableStateOf<String?>(null) }
    var showLeaveConfirm by remember { mutableStateOf(false) }
    var loadFailed by remember { mutableStateOf(false) }

    val isNew = botId.isEmpty()

    fun snapshotOf(): String = listOf(
        name,
        appId,
        appSecret,
        personaId,
        modelId,
        if (enabled) "1" else "0",
        if (memberEvent) "1" else "0",
        if (welcomeOn) "1" else "0",
        welcomeText
    ).joinToString("|")

    val dirty = initialSnapshot != null && initialSnapshot != snapshotOf()

    fun tryLeave() {
        if (saving) return
        if (dirty) showLeaveConfirm = true else onBack()
    }

    BackHandler(enabled = dirty || saving) { tryLeave() }

    LaunchedEffect(botId) {
        try {
            personas = repo.personas()
            models = repo.models()
            otherBots = repo.bots().filter { it.id != botId }
            if (botId.isNotEmpty()) {
                val b = repo.findBot(botId)
                if (b == null) {
                    error = Txt.BOTEDIT_NOT_FOUND
                    loadFailed = true
                } else {
                    name = b.name
                    appId = b.appId
                    appSecret = b.appSecret
                    personaId = b.personaId
                    modelId = b.modelId
                    enabled = b.enabled
                    intents = b.computedIntents
                    memberEvent = b.memberEventEnabled
                    welcomeOn = b.welcomeEnabled
                    welcomeText = b.welcomeText
                    intentProbeFailed = Config.intentProbeFailed(b.id)
                    savedId = b.id
                    savedBot = b
                }
            }
        } catch (e: Exception) {
            error = e.message ?: Txt.READ_FAILED
            loadFailed = true
        }
        initialSnapshot = snapshotOf()
    }

    val personaName = personas.firstOrNull { it.id == personaId }?.name
    val modelName = models.firstOrNull { it.id == modelId }?.name

    val appIdConflict = if (!enabled || appId.isBlank()) null else otherBots.firstOrNull {
        it.enabled && it.appId.trim() == appId.trim()
    }

    val secretMissing = enabled && appSecret.isBlank()

    val canSave = name.isNotBlank() && appId.isNotBlank() && !saving && !loadFailed &&
        appIdConflict == null && !secretMissing

    val persisted = savedBot
    val runtimeState = remember(persisted, runtimeRevision) {
        persisted?.let { ConfigApplyCoordinator.stateOf(it) }
    }
    val running = runtimeState?.running == true
    val runtimeStale = runtimeState?.stale == true

    fun doSave() {
        if (!canSave) return
        saving = true
        error = null
        scope.launch {
            try {
                val existing = if (botId.isNotEmpty()) repo.findBot(botId) else null
                val id = existing?.id ?: repo.newId("bot")
                val bot = Config.Bot(
                    id = id,
                    name = name.trim(),
                    appId = appId.trim(),
                    appSecret = appSecret.trim(),
                    personaId = personaId,
                    modelId = modelId,
                    enabled = enabled,
                    intents = Config.GROUP_INTENTS or (if (memberEvent) Config.GROUP_MEMBER_INTENT else 0L),
                    groups = existing?.groups ?: emptyList(),
                    memberEventEnabled = memberEvent,
                    welcomeEnabled = welcomeOn,
                    welcomeText = welcomeText.trim()
                )
                repo.saveBot(bot)
                savedId = id
                savedBot = bot
                runtimeRevision++
                val state = withContext(Dispatchers.IO) { ConfigApplyCoordinator.stateOf(bot) }
                savedNotice = when {
                    state.running && !state.stale -> Txt.APPLY_APPLIED_NOTICE
                    state.running -> Txt.APPLY_STALE_NOTICE
                    else -> Txt.APPLY_SAVED + " · " + Txt.APPLY_SAVE_ONLY_HINT
                }
                savedStale = state.stale
                saving = false
                initialSnapshot = snapshotOf()
                if (!(state.running && state.stale)) onSaved()
            } catch (e: Exception) {
                saving = false
                error = e.message ?: Txt.SAVE_FAILED
            }
        }
    }

    fun doApply() {
        if (savedId.isEmpty()) return
        saving = true
        error = null
        scope.launch {
            val result = withContext(Dispatchers.IO) { ConfigApplyCoordinator.apply(savedId) }
            savedNotice = if (result.applied) Txt.APPLY_SAVED + " · " + result.detail
            else Txt.APPLY_FAILED_FMT.format(result.reason ?: Txt.APPLY_REASON_START_FAILED)
            savedStale = !(result.applied && result.running)
            runtimeRevision++
            saving = false
            if (result.applied && result.running) onSaved()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg1)
    ) {
        PageTopBar(
            title = if (isNew) Txt.DASH_EMPTY_BOT_ACTION else Txt.BOTEDIT_TITLE,
            subtitle = if (isNew) null else name,
            onBack = { tryLeave() }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.md, vertical = Spacing.md)
        ) {
            if (error != null) {
                StatusBadge(text = error!!, tone = StatusTone.Danger)
                Spacer(Modifier.height(Spacing.md))
            }

            if (savedNotice != null) {
                StatusBadge(
                    text = savedNotice!!,
                    tone = if (savedStale) StatusTone.Warning else StatusTone.Success
                )
                Spacer(Modifier.height(Spacing.sm))
            }

            SectionHeader(Txt.BOTEDIT_SECTION_BASIC)
            Spacer(Modifier.height(Spacing.sm))
            FormField(
                label = Txt.BOTEDIT_NAME_LABEL,
                value = name,
                onValueChange = { name = it },
                placeholder = Txt.BOTEDIT_NAME_PLACEHOLDER
            )
            Spacer(Modifier.height(Spacing.md))
            FormField(
                label = Txt.FIELD_APPID_LABEL,
                value = appId,
                onValueChange = { appId = it.filter { c -> c.isDigit() } },
                placeholder = Txt.BOTEDIT_APPID_PLACEHOLDER,
                keyboardType = KeyboardType.Number,
                helper = Txt.FIELD_APPID_HELP
            )
            if (appIdConflict != null) {
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = String.format(
                        Locale.US,
                        Txt.BOT_DUP_APPID_FMT,
                        appId.trim(),
                        appIdConflict.name.ifBlank { appIdConflict.id }
                    ),
                    color = c.danger,
                    fontSize = FontSize.caption,
                    lineHeight = LineHeight.normal
                )
            }
            Spacer(Modifier.height(Spacing.md))
            PasswordField(
                label = Txt.FIELD_APPSECRET_LABEL,
                value = appSecret,
                onValueChange = { appSecret = it },
                placeholder = Txt.BOTEDIT_APPSECRET_PLACEHOLDER,
                helper = Txt.BOTEDIT_APPSECRET_HELP,
                error = if (secretMissing) Txt.BOT_SECRET_MISSING else null
            )

            Spacer(Modifier.height(Spacing.lg))
            SectionHeader(Txt.BOTEDIT_SECTION_BINDING)
            Spacer(Modifier.height(Spacing.sm))

            PickRow(
                label = Txt.LABEL_PERSONA,
                value = personaName ?: Txt.NOT_BOUND,
                empty = personaId.isEmpty(),
                onClick = { showPersonaPick = true }
            )
            Spacer(Modifier.height(Spacing.sm))
            PickRow(
                label = Txt.LABEL_MODEL,
                value = modelName ?: Txt.NOT_BOUND,
                empty = modelId.isEmpty(),
                onClick = { showModelPick = true }
            )

            Spacer(Modifier.height(Spacing.lg))
            SectionHeader(Txt.BOTEDIT_SECTION_RUNTIME)
            Spacer(Modifier.height(Spacing.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.bg2, RoundedCornerShape(Radius.md))
                    .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.md))
                    .clickable { enabled = !enabled }
                    .padding(horizontal = Spacing.md, vertical = Spacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Txt.BOTEDIT_TOGGLE_ENABLED,
                        color = c.textHigh,
                        fontSize = FontSize.body,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (enabled) Txt.BOT_ENABLED_DESC else Txt.BOT_DISABLED_DESC,
                        color = c.textLow,
                        fontSize = FontSize.caption
                    )
                }
                StatusBadge(
                    text = if (enabled) Txt.ENABLED else Txt.DISABLED,
                    tone = if (enabled) StatusTone.Success else StatusTone.Neutral
                )
            }

            if (persisted != null && (persisted.enabled || running)) {
                Spacer(Modifier.height(Spacing.lg))
                SectionHeader(Txt.APPLY_SECTION)
                Spacer(Modifier.height(Spacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusBadge(
                        text = when {
                            !running -> Txt.APPLY_NOT_RUNNING
                            runtimeStale -> Txt.APPLY_NOT_APPLIED
                            else -> Txt.APPLY_APPLIED
                        },
                        tone = when {
                            !running -> StatusTone.Neutral
                            runtimeStale -> StatusTone.Warning
                            else -> StatusTone.Success
                        }
                    )
                    Spacer(Modifier.weight(1f))
                    if (!running || runtimeStale) {
                        SmallButton(text = Txt.APPLY_NOW, onClick = { doApply() })
                    }
                }
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = when {
                        !running -> Txt.APPLY_SAVE_ONLY_HINT
                        runtimeStale -> Txt.APPLY_STALE_HINT
                        else -> Txt.APPLY_SAVED
                    },
                    color = c.textMid,
                    fontSize = FontSize.caption
                )
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = Txt.APPLY_IMPACT,
                    color = c.textLow,
                    fontSize = FontSize.caption
                )
            }

            Spacer(Modifier.height(Spacing.lg))
            SectionHeader(Txt.BOTEDIT_SECTION_INTENTS)
            Spacer(Modifier.height(Spacing.sm))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.bg2, RoundedCornerShape(Radius.md))
                    .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.md))
                    .padding(horizontal = Spacing.md, vertical = Spacing.sm)
            ) {
                InfoRow(label = "intents", value = intents.toString(), mono = true)
                Text(
                    text = Txt.BOT_INTENTS_DESC,
                    color = c.textMid,
                    fontSize = FontSize.caption
                )
                ToggleRow(
                    title = Txt.BOTEDIT_MEMBER_EVENT_TITLE,
                    subtitle = Txt.BOTEDIT_MEMBER_EVENT_DESC,
                    checked = memberEvent,
                    onCheckedChange = { v ->
                        memberEvent = v
                        intents = Config.GROUP_INTENTS or (if (v) Config.GROUP_MEMBER_INTENT else 0L)
                        if (!v) {
                            Config.clearIntentProbeFailed(botId)
                            intentProbeFailed = false
                        }
                    }
                )
                if (intentProbeFailed && memberEvent) {
                    Text(
                        text = Txt.BOTEDIT_MEMBER_EVENT_WARN,
                        color = c.textMid,
                        fontSize = FontSize.caption
                    )
                }
                Spacer(Modifier.height(Spacing.md))
                ToggleRow(
                    title = Txt.WELCOME_ENABLE,
                    subtitle = Txt.WELCOME_SECTION,
                    checked = welcomeOn,
                    onCheckedChange = { v ->
                        welcomeOn = v
                        if (v && !memberEvent) {
                            memberEvent = true
                            intents = Config.GROUP_INTENTS or Config.GROUP_MEMBER_INTENT
                        }
                    }
                )
                if (welcomeOn) {
                    Spacer(Modifier.height(Spacing.md))
                    FormField(
                        label = Txt.WELCOME_TEXT_LABEL,
                        value = welcomeText,
                        onValueChange = { welcomeText = it },
                        placeholder = Txt.WELCOME_DEFAULT,
                        helper = Txt.WELCOME_TEXT_HINT,
                        singleLine = false
                    )
                }
            }

            Spacer(Modifier.height(Spacing.xl))
            PrimaryButton(
                text = if (isNew) Txt.BOT_CREATE else Txt.SAVE,
                modifier = Modifier.fillMaxWidth(),
                enabled = canSave,
                loading = saving,
                onClick = { doSave() }
            )
            Spacer(Modifier.height(Spacing.sm))
            TextButton(
                text = Txt.CANCEL,
                modifier = Modifier.fillMaxWidth(),
                color = c.textMid,
                enabled = !saving,
                onClick = { tryLeave() }
            )
            Spacer(Modifier.height(Spacing.xl))
        }
    }

    if (showLeaveConfirm) {
        ConfirmDialog(
            title = Txt.EDIT_LEAVE_TITLE,
            message = Txt.EDIT_LEAVE_MESSAGE,
            confirmText = Txt.EDIT_LEAVE_DISCARD,
            dismissText = Txt.EDIT_LEAVE_KEEP_EDITING,
            danger = true,
            onConfirm = {
                showLeaveConfirm = false
                onBack()
            },
            onDismiss = { showLeaveConfirm = false }
        )
    }

    if (showPersonaPick) {
        val idx = personas.indexOfFirst { it.id == personaId }
        PickDialog(
            title = Txt.BOTEDIT_PICK_PERSONA,
            options = personas.map { it.id to it.name },
            selectedIndex = idx,
            onDismiss = { showPersonaPick = false },
            onPick = { i ->
                personaId = personas[i].id
                showPersonaPick = false
            }
        )
    }

    if (showModelPick) {
        val idx = models.indexOfFirst { it.id == modelId }
        PickDialog(
            title = Txt.MP_PICK_TITLE,
            options = models.map { it.id to it.name },
            selectedIndex = idx,
            onDismiss = { showModelPick = false },
            onPick = { i ->
                modelId = models[i].id
                showModelPick = false
            }
        )
    }
}

@Composable
private fun PickRow(
    label: String,
    value: String,
    empty: Boolean,
    onClick: () -> Unit
) {
    val c = botColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg2, RoundedCornerShape(Radius.md))
            .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.md))
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = c.textMid, fontSize = FontSize.body)
        Spacer(Modifier.weight(1f))
        Text(
            text = value,
            color = if (empty) c.textLow else c.textHigh,
            fontSize = FontSize.body
        )
        Text(text = "  ›", color = c.textLow, fontSize = FontSize.body)
    }
}
