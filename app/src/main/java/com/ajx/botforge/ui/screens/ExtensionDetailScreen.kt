package com.ajx.botforge.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ajx.botforge.ai.tool.PackagePrefs
import com.ajx.botforge.data.Config
import com.ajx.botforge.plugin.BfpackImporter
import com.ajx.botforge.plugin.PackageCommandBridge
import com.ajx.botforge.plugin.PluginConfigField
import com.ajx.botforge.plugin.PluginRegistry
import com.ajx.botforge.plugin.PluginRunner
import com.ajx.botforge.pkg.PackageManifestReader
import com.ajx.botforge.pkg.PackageParam
import com.ajx.botforge.pkg.PermissionTag
import com.ajx.botforge.ui.components.EmptyState
import com.ajx.botforge.ui.components.FormField
import com.ajx.botforge.ui.components.InfoRow
import com.ajx.botforge.ui.components.LoadingState
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.RiskConfirmSheet
import com.ajx.botforge.ui.components.RiskConfirmSpec
import com.ajx.botforge.ui.components.RiskLevel
import com.ajx.botforge.ui.components.RowDivider
import com.ajx.botforge.ui.components.RowGroup
import com.ajx.botforge.ui.components.SecondaryButton
import com.ajx.botforge.ui.components.SmallButton
import com.ajx.botforge.ui.components.SectionHeader
import com.ajx.botforge.ui.components.SnackBar
import com.ajx.botforge.ui.components.StatusBadge
import com.ajx.botforge.ui.components.StatusTone
import com.ajx.botforge.ui.text.Txt
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.InputShape
import com.ajx.botforge.ui.theme.LineHeight
import com.ajx.botforge.ui.theme.PillShape
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ExtensionDetailScreen(
    pluginId: String,
    onBack: () -> Unit
) {
    val c = botColors
    var loading by remember { mutableStateOf(true) }
    var detail by remember { mutableStateOf<ExtDetail?>(null) }

    var riskSpec by remember { mutableStateOf<RiskConfirmSpec?>(null) }
    var busy by remember { mutableStateOf(false) }
    var uninstalled by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Pair<String, StatusTone>?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(pluginId) {
        loading = true
        uninstalled = false
        detail = withContext(Dispatchers.IO) { loadDetail(pluginId) }
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg0)
    ) {
        val shown = detail
        PageTopBar(
            title = shown?.name ?: Txt.EXT_DETAIL_FALLBACK_TITLE,
            subtitle = if (shown != null) Txt.EXT_DETAIL_VERSION_PREFIX + shown.version else null,
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.md)
        ) {
            Spacer(Modifier.height(Spacing.md))

            val shownNotice = notice
            if (shownNotice != null) {
                SnackBar(message = shownNotice.first, tone = shownNotice.second)
                Spacer(Modifier.height(Spacing.sm))
            }

            if (loading) {
                LoadingState(message = Txt.EXT_DETAIL_LOADING)
            } else if (uninstalled) {
                EmptyState(
                    title = Txt.EXT_DETAIL_UNINSTALLED_TITLE,
                    description = String.format(Locale.US, Txt.EXT_DETAIL_UNINSTALLED_DESC_FMT, pluginId),
                    icon = Txt.EXT_DETAIL_UNINSTALLED_ICON,
                    action = {
                        SecondaryButton(text = Txt.EXT_DETAIL_BACK_TO_LIST, onClick = onBack)
                    }
                )
            } else if (shown == null) {
                EmptyState(
                    title = Txt.EXT_DETAIL_NOT_FOUND_TITLE,
                    description = String.format(Locale.US, Txt.EXT_DETAIL_NOT_FOUND_DESC_FMT, pluginId),
                    icon = Txt.EXT_DETAIL_NOT_FOUND_ICON
                )
            } else {
                BasicInfoCard(detail = shown)

                val readme = shown.readme
                if (readme != null) ReadmeSection(readme = readme)

                CommandSection(commands = shown.commands)

                UiActionSection(
                    pluginId = shown.id,
                    actions = shown.uiActions,
                    perms = shown.permissions
                )

                PermissionSection(perms = shown.permissions)

                ConfigSection(pluginId = shown.id, fields = shown.config)

                TryRunSection(pluginId = shown.id, commands = shown.commands)

                SectionHeader(text = Txt.EXT_DETAIL_SECTION_DANGER)
                RowGroup {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !busy) { riskSpec = uninstallSpec(shown) }
                            .padding(horizontal = Spacing.md, vertical = Spacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = Txt.EXT_DETAIL_UNINSTALL_TITLE, color = c.danger, fontSize = FontSize.body)
                            Text(
                                text = Txt.EXT_DETAIL_UNINSTALL_DESC,
                                color = c.textLow,
                                fontSize = FontSize.caption
                            )
                        }
                        Text(
                            text = if (busy) Txt.EXT_DETAIL_UNINSTALLING else Txt.EXT_DETAIL_UNINSTALL_ACTION,
                            color = if (busy) c.textLow else c.danger,
                            fontSize = FontSize.caption
                        )
                    }
                }

                Spacer(Modifier.height(Spacing.xxl))
            }
        }
    }

    val spec = riskSpec
    if (spec != null) {
        RiskConfirmSheet(
            spec = spec,
            onConfirm = {
                riskSpec = null
                val target = detail
                if (target != null) {
                    scope.launch {
                        busy = true
                        var reason: String? = null
                        try {
                            withContext(Dispatchers.IO) {
                                val root = PluginRegistry.rootDir()
                                if (root == null) {
                                    reason = Txt.EXT_DETAIL_UNINSTALL_NO_DIR
                                } else {
                                    var r = BfpackImporter.uninstall(root, target.id)
                                    if (r != null && r.startsWith("没有找到")) {
                                        val pkgs = File(root, "packages")
                                        if (pkgs.isDirectory) {
                                            r = BfpackImporter.uninstall(pkgs, target.id)
                                        }
                                    }
                                    reason = r
                                }
                            }
                        } catch (e: Exception) {
                            reason = String.format(Locale.US, Txt.EXT_DETAIL_UNINSTALL_FAILED_FMT, e.message ?: e.javaClass.simpleName)
                        }
                        busy = false
                        val failure = reason
                        if (failure == null) {
                            PackagePrefs.clearPackage(target.id)
                            withContext(Dispatchers.IO) { PluginRegistry.reload() }
                            notice = null
                            uninstalled = true
                        } else {
                            notice = failure to StatusTone.Danger
                        }
                    }
                }
            },
            onDismiss = { riskSpec = null }
        )
    }
}

private fun uninstallSpec(detail: ExtDetail): RiskConfirmSpec {
    val facts = ArrayList<String>()
    facts.add(String.format(Locale.US, Txt.EXT_DETAIL_FACT_DIR_FMT, detail.dirPath))
    facts.add(String.format(Locale.US, Txt.EXT_DETAIL_FACT_CMD_COUNT_FMT, detail.commands.size))
    facts.add(String.format(Locale.US, Txt.EXT_DETAIL_FACT_CFG_COUNT_FMT, detail.config.size))
    facts.add(Txt.EXT_DETAIL_FACT_REINSTALL)
    return RiskConfirmSpec(
        level = RiskLevel.L3,
        action = String.format(Locale.US, Txt.EXT_DETAIL_UNINSTALL_ACTION_FMT, detail.id),
        consequence = String.format(Locale.US, Txt.EXT_DETAIL_UNINSTALL_CONSEQUENCE_FMT, detail.dirPath),
        facts = facts
    )
}

@Composable
private fun BasicInfoCard(detail: ExtDetail) {
    SectionHeader(text = Txt.BOTEDIT_SECTION_BASIC)

    RowGroup {
        FactRow(label = Txt.EXT_DETAIL_LABEL_ID, value = detail.id, mono = true)
        RowDivider()
        FactRow(label = Txt.EXT_DETAIL_LABEL_VERSION, value = detail.version)
        RowDivider()
        FactRow(label = Txt.EXT_DETAIL_LABEL_API, value = Txt.EXT_DETAIL_VERSION_PREFIX + detail.api)
        RowDivider()
        FactRow(
            label = Txt.EXT_DETAIL_LABEL_RELEASE_DATE,
            value = detail.releaseDate.ifBlank { Txt.EXT_DETAIL_DATE_UNKNOWN }
        )
        RowDivider()
        FactRow(
            label = Txt.EXT_DETAIL_LABEL_UPDATED_DATE,
            value = detail.updatedDate.ifBlank { Txt.EXT_DETAIL_DATE_UNKNOWN }
        )
        RowDivider()
        FactRow(
            label = Txt.EXT_DETAIL_LABEL_INSTALLED_AT,
            value = if (detail.installedAt > 0L)
                String.format(Locale.US, Txt.EXT_DETAIL_INSTALLED_FMT, formatInstalledAt(detail.installedAt))
            else Txt.EXT_DETAIL_DATE_UNKNOWN
        )
        RowDivider()
        FactRow(label = Txt.PLUGIN_AUTHOR, value = detail.author.ifBlank { Txt.EXT_DETAIL_EMPTY_VALUE })
        RowDivider()
        FactRow(label = Txt.EXT_DETAIL_LABEL_LICENSE, value = detail.license.ifBlank { Txt.EXT_DETAIL_UNDECLARED })
        RowDivider()
        FactRow(label = Txt.EXT_DETAIL_LABEL_HOMEPAGE, value = detail.homepage.ifBlank { Txt.EXT_DETAIL_UNDECLARED }, mono = true)
        RowDivider()
        FactRow(label = Txt.EXT_DETAIL_LABEL_DESC, value = detail.description.ifBlank { Txt.EXT_DETAIL_EMPTY_VALUE })
        RowDivider()
        FactRow(label = Txt.EXT_DETAIL_LABEL_DIR, value = detail.dirPath, mono = true)
    }
}

@Composable
private fun FactRow(label: String, value: String, mono: Boolean = false) {
    Box(modifier = Modifier.padding(horizontal = Spacing.md)) {
        InfoRow(label = label, value = value, mono = mono)
    }
}

@Composable
private fun ReadmeSection(readme: String) {
    val c = botColors

    SectionHeader(text = Txt.EXT_DETAIL_LABEL_DESC)
    RowGroup {
        Text(
            text = readme,
            modifier = Modifier.padding(Spacing.md),
            color = c.textHigh,
            fontSize = FontSize.caption,
            lineHeight = LineHeight.normal
        )
    }
}

@Composable
private fun PermissionSection(perms: List<ExtPerm>) {
    if (perms.isNotEmpty()) {
        val c = botColors

        SectionHeader(text = Txt.EXT_DETAIL_SECTION_PERMS)
        RowGroup {
            for (index in perms.indices) {
                if (index > 0) RowDivider()
                PermissionRow(perm = perms[index])
            }
        }
        Text(
            text = Txt.EXT_DETAIL_PERMS_NOTE,
            modifier = Modifier.padding(horizontal = Spacing.xs, vertical = Spacing.sm),
            color = c.textLow,
            fontSize = FontSize.caption,
            lineHeight = LineHeight.normal
        )
    }
}

@Composable
private fun PermissionRow(perm: ExtPerm) {
    val c = botColors
    val tag = perm.tag

    val (toneColor, toneText) = when {
        tag == null -> c.danger to Txt.EXT_DETAIL_RISK_UNKNOWN
        tag.risk >= 3 -> c.danger to Txt.TOOL_RISKY
        tag.risk == 2 -> c.warning to Txt.EXT_DETAIL_RISK_MEDIUM
        else -> c.textLow to Txt.EXT_DETAIL_RISK_LOW
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (tag == null) perm.raw else permissionLabel(tag),
                color = c.textHigh,
                fontSize = FontSize.body
            )
            if (tag == null) {
                Spacer(Modifier.height(Spacing.xxs))
                Text(
                    text = String.format(Locale.US, Txt.EXT_DETAIL_PERM_RAW_FMT, perm.raw),
                    color = c.textLow,
                    fontSize = FontSize.caption,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
        PermissionRiskBadge(text = toneText, color = toneColor)
    }
}

@Composable
private fun PermissionRiskBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .background(color.copy(alpha = 0.14f), PillShape)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xxs + 1.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = FontSize.caption,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private fun permissionLabel(tag: PermissionTag): String {
    return when (tag) {
        PermissionTag.NETWORK -> Txt.EXT_DETAIL_PERM_NETWORK
        PermissionTag.STORAGE_READ -> Txt.EXT_DETAIL_PERM_STORAGE_READ
        PermissionTag.STORAGE_WRITE -> Txt.EXT_DETAIL_PERM_STORAGE_WRITE
        PermissionTag.SHIZUKU -> "Shizuku"
        PermissionTag.LINUX_ROOT_CMD -> Txt.EXT_DETAIL_PERM_LINUX_ROOT
        PermissionTag.SENSITIVE_DATA -> Txt.EXT_DETAIL_PERM_SENSITIVE
    }
}

@Composable
private fun TryRunSection(pluginId: String, commands: List<ExtCommand>) {
    val c = botColors
    val scope = rememberCoroutineScope()
    val appCtx = LocalContext.current.applicationContext
    var runningCmd by remember { mutableStateOf<String?>(null) }
    var tryResult by remember { mutableStateOf<Pair<String, PluginRunner.Result>?>(null) }
    var pendingCmd by remember { mutableStateOf<String?>(null) }

    SectionHeader(text = Txt.EXT_DETAIL_SECTION_TRYRUN)

    if (commands.isEmpty()) {
        Text(
            text = Txt.EXT_DETAIL_RUN_EMPTY,
            modifier = Modifier.padding(horizontal = Spacing.xs),
            color = c.textMid,
            fontSize = FontSize.small,
            lineHeight = LineHeight.normal
        )
    } else {
        Text(
            text = Txt.EXT_DETAIL_TRYRUN_NOTE,
            modifier = Modifier.padding(horizontal = Spacing.xs),
            color = c.textMid,
            fontSize = FontSize.small,
            lineHeight = LineHeight.normal
        )
        Spacer(Modifier.height(Spacing.sm))

        RowGroup {
            for (index in commands.indices) {
                if (index > 0) RowDivider()
                TryRunRow(
                    command = commands[index],
                    running = runningCmd == commands[index].command,
                    enabled = runningCmd == null,
                    result = if (tryResult?.first == commands[index].command) tryResult?.second else null,
                    onRun = { pendingCmd = commands[index].command }
                )
            }
        }

        val target = pendingCmd
        if (target != null) {
            val cmd = commands.firstOrNull { it.command == target }
            if (cmd != null) {
                val facts = ArrayList<String>()
                facts.add(String.format(Locale.US, Txt.EXT_DETAIL_FACT_SCRIPT_FMT, cmd.entry))
                facts.add(String.format(Locale.US, Txt.EXT_DETAIL_FACT_TIMEOUT_FMT, cmd.timeout))
                facts.add(Txt.EXT_DETAIL_FACT_EMPTY_ARGS)
                RiskConfirmSheet(
                    spec = RiskConfirmSpec(
                        level = RiskLevel.L1,
                        action = String.format(Locale.US, Txt.EXT_DETAIL_TRYRUN_ACTION_FMT, cmd.command),
                        consequence = Txt.EXT_DETAIL_TRYRUN_CONSEQUENCE,
                        facts = facts
                    ),
                    onConfirm = {
                        pendingCmd = null
                        runningCmd = cmd.command
                        tryResult = null
                        scope.launch {
                            val outcome = withContext(Dispatchers.IO) {
                                val real = PluginRegistry.find(cmd.command)
                                val owner = real?.let { PluginRegistry.hostOf(it) }
                                if (real == null || owner?.id != pluginId) {
                                    null
                                } else {
                                    PluginRunner.run(real, emptyList(), appCtx)
                                }
                            }
                            runningCmd = null
                            val res = outcome ?: PluginRunner.Result(
                                false,
                                Txt.EXT_DETAIL_TRYRUN_UNAVAILABLE
                            )
                            tryResult = cmd.command to res
                        }
                    },
                    onDismiss = { pendingCmd = null }
                )
            }
        }
    }
}

@Composable
private fun TryRunRow(
    command: ExtCommand,
    running: Boolean,
    enabled: Boolean,
    result: PluginRunner.Result?,
    onRun: () -> Unit
) {
    val c = botColors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "/" + command.command,
                    color = c.textHigh,
                    fontSize = FontSize.body,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Monospace
                )
                if (command.description.isNotBlank()) {
                    Spacer(Modifier.height(Spacing.xxs))
                    Text(
                        text = command.description,
                        color = c.textMid,
                        fontSize = FontSize.caption,
                        lineHeight = LineHeight.normal
                    )
                }
            }
            if (running) {
                Text(text = Txt.EXT_DETAIL_TRYRUN_RUNNING, color = c.textLow, fontSize = FontSize.caption)
            } else {
                SmallButton(text = Txt.EXT_DETAIL_TRYRUN_RUN, enabled = enabled, onClick = onRun)
            }
        }

        if (result != null) {
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = result.output,
                color = if (result.ok) c.success else c.danger,
                fontSize = FontSize.caption,
                fontFamily = FontFamily.Monospace,
                lineHeight = LineHeight.normal
            )
        }
    }
}

@Composable
private fun UiActionSection(pluginId: String, actions: List<ExtUiAction>, perms: List<ExtPerm>) {
    if (actions.isEmpty()) return

    val c = botColors
    val scope = rememberCoroutineScope()
    val appCtx = LocalContext.current.applicationContext

    var runningId by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Pair<String, PluginRunner.Result>?>(null) }
    var pending by remember { mutableStateOf<PendingUiRun?>(null) }
    var invalid by remember { mutableStateOf<String?>(null) }

    SectionHeader(text = Txt.EXT_DETAIL_SECTION_UI)
    Text(
        text = Txt.EXT_DETAIL_UI_NOTE,
        modifier = Modifier.padding(horizontal = Spacing.xs),
        color = c.textMid,
        fontSize = FontSize.small,
        lineHeight = LineHeight.normal
    )

    var highRisk = false
    for (p in perms) {
        val tag = p.tag
        if (tag == null || tag.risk >= 2) {
            highRisk = true
            break
        }
    }
    if (highRisk) {
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = Txt.EXT_DETAIL_UI_RISK_NOTE,
            modifier = Modifier.padding(horizontal = Spacing.xs),
            color = c.warning,
            fontSize = FontSize.caption,
            lineHeight = LineHeight.normal
        )
    }

    Spacer(Modifier.height(Spacing.xs))
    Text(
        text = String.format(Locale.US, Txt.EXT_DETAIL_UI_COUNT_FMT, actions.size),
        modifier = Modifier.padding(horizontal = Spacing.xs),
        color = c.textLow,
        fontSize = FontSize.caption
    )
    Spacer(Modifier.height(Spacing.sm))

    val invalidText = invalid
    if (invalidText != null) {
        SnackBar(message = invalidText, tone = StatusTone.Warning)
        Spacer(Modifier.height(Spacing.sm))
    }

    RowGroup {
        for (index in actions.indices) {
            if (index > 0) RowDivider()
            val action = actions[index]
            UiActionRow(
                action = action,
                running = runningId == action.id,
                enabled = runningId == null,
                result = if (result?.first == action.id) result?.second else null,
                onRun = { values ->
                    val missing = action.params.firstOrNull { p ->
                        p.required && values[p.name].orEmpty().isBlank()
                    }
                    if (missing != null) {
                        invalid = String.format(
                            Locale.US,
                            Txt.EXT_DETAIL_UI_REQUIRED_FMT,
                            missing.label.ifBlank { missing.name }
                        )
                    } else {
                        invalid = null
                        pending = PendingUiRun(action.id, values)
                    }
                }
            )
        }
    }

    val target = pending
    if (target != null) {
        val action = actions.firstOrNull { it.id == target.actionId }
        if (action != null) {
            val facts = ArrayList<String>()
            facts.add(String.format(Locale.US, Txt.EXT_DETAIL_FACT_SCRIPT_FMT, action.entry))
            facts.add(String.format(Locale.US, Txt.EXT_DETAIL_FACT_TIMEOUT_FMT, action.timeoutSec))
            facts.add(String.format(Locale.US, Txt.EXT_DETAIL_FACT_PARAM_COUNT_FMT, target.values.size))
            RiskConfirmSheet(
                spec = RiskConfirmSpec(
                    level = RiskLevel.L1,
                    action = String.format(Locale.US, Txt.EXT_DETAIL_UI_ACTION_FMT, action.label),
                    consequence = Txt.EXT_DETAIL_UI_CONSEQUENCE,
                    facts = facts
                ),
                onConfirm = {
                    pending = null
                    runningId = action.id
                    result = null
                    scope.launch {
                        val outcome = withContext(Dispatchers.IO) {
                            val spec = PluginRegistry.specOf(pluginId)
                            val real = spec?.uiActions?.firstOrNull { it.id == action.id }
                            if (spec == null || real == null) {
                                null
                            } else {
                                PluginRunner.runUiAction(
                                    host = PackageCommandBridge.hostFor(spec),
                                    action = real,
                                    values = target.values,
                                    context = appCtx
                                )
                            }
                        }
                        runningId = null
                        result = action.id to (outcome ?: PluginRunner.Result(
                            false,
                            Txt.EXT_DETAIL_UI_UNAVAILABLE
                        ))
                    }
                },
                onDismiss = { pending = null }
            )
        }
    }
}

private data class PendingUiRun(val actionId: String, val values: Map<String, String>)

@Composable
private fun UiActionRow(
    action: ExtUiAction,
    running: Boolean,
    enabled: Boolean,
    result: PluginRunner.Result?,
    onRun: (Map<String, String>) -> Unit
) {
    val c = botColors

    var values by remember(action.id) {
        mutableStateOf(action.params.associate { it.name to it.default })
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = action.label,
                    color = c.textHigh,
                    fontSize = FontSize.body,
                    fontWeight = FontWeight.Medium
                )
                if (action.description.isNotBlank()) {
                    Spacer(Modifier.height(Spacing.xxs))
                    Text(
                        text = action.description,
                        color = c.textMid,
                        fontSize = FontSize.caption,
                        lineHeight = LineHeight.normal
                    )
                }
            }
            if (running) {
                Text(text = Txt.EXT_DETAIL_UI_RUNNING, color = c.textLow, fontSize = FontSize.caption)
            } else {
                SmallButton(
                    text = Txt.EXT_DETAIL_UI_RUN,
                    enabled = enabled,
                    onClick = { onRun(values) }
                )
            }
        }

        if (action.params.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.sm))
            for (p in action.params) {
                val current = values[p.name].orEmpty()
                when (p.type) {
                    PackageParam.TYPE_BOOLEAN -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = p.label.ifBlank { p.name },
                                modifier = Modifier.weight(1f),
                                color = c.textMid,
                                fontSize = FontSize.small
                            )
                            Switch(
                                checked = current == "true" || current == "1",
                                onCheckedChange = { on ->
                                    values = values + (p.name to if (on) "true" else "false")
                                }
                            )
                        }
                        Spacer(Modifier.height(Spacing.sm))
                    }
                    PackageParam.TYPE_SELECT -> {
                        if (p.options.isEmpty()) {
                            ParamField(param = p, value = current) { v ->
                                values = values + (p.name to v)
                            }
                        } else {
                            Text(
                                text = p.label.ifBlank { p.name },
                                color = c.textMid,
                                fontSize = FontSize.small
                            )
                            Spacer(Modifier.height(Spacing.xs))
                            ConfigSelectRow(
                                value = current,
                                options = p.options,
                                onPick = { picked -> values = values + (p.name to picked) }
                            )
                            Spacer(Modifier.height(Spacing.sm))
                        }
                    }
                    else -> ParamField(param = p, value = current) { v ->
                        values = values + (p.name to v)
                    }
                }
            }
        }

        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = String.format(
                Locale.US,
                Txt.EXT_DETAIL_CMD_ENTRY_FMT,
                action.entry,
                action.timeoutSec
            ),
            color = c.textLow,
            fontSize = FontSize.caption,
            lineHeight = LineHeight.normal
        )

        if (result != null) {
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = result.output,
                color = if (result.ok) c.success else c.danger,
                fontSize = FontSize.caption,
                fontFamily = FontFamily.Monospace,
                lineHeight = LineHeight.normal
            )
        }
    }
}

@Composable
private fun ParamField(param: PackageParam, value: String, onChange: (String) -> Unit) {
    FormField(
        label = param.label.ifBlank { param.name } + if (param.required) " *" else "",
        value = value,
        onValueChange = onChange,
        placeholder = param.default.ifBlank { param.name },
        helper = param.hint.ifBlank { null },
        keyboardType = if (param.type == PackageParam.TYPE_NUMBER) {
            KeyboardType.Number
        } else {
            KeyboardType.Text
        },
        modifier = Modifier.padding(bottom = Spacing.sm)
    )
}

@Composable
private fun CommandSection(commands: List<ExtCommand>) {
    val c = botColors

    SectionHeader(text = Txt.EXT_DETAIL_SECTION_COMMANDS)
    Text(
        text = String.format(Locale.US, Txt.EXT_DETAIL_CMD_COUNT_FMT, commands.size),
        modifier = Modifier.padding(horizontal = Spacing.xs),
        color = c.textMid,
        fontSize = FontSize.small
    )
    Spacer(Modifier.height(Spacing.sm))

    RowGroup {
        for (index in commands.indices) {
            if (index > 0) RowDivider()
            CommandItem(command = commands[index])
        }
    }
}

@Composable
private fun CommandItem(command: ExtCommand) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "/" + command.command,
                modifier = Modifier.weight(1f),
                color = c.textHigh,
                fontSize = FontSize.body,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.Monospace
            )
            if (command.confirm) {
                StatusBadge(text = Txt.CAP_PERM_ASK, tone = StatusTone.Warning)
                Spacer(Modifier.width(Spacing.xs))
            }
            StatusBadge(text = command.scopeText, tone = StatusTone.Info)
        }

        if (command.description.isNotBlank()) {
            Spacer(Modifier.height(Spacing.xxs))
            Text(
                text = command.description,
                color = c.textMid,
                fontSize = FontSize.small,
                lineHeight = LineHeight.normal
            )
        }

        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = String.format(
                Locale.US,
                Txt.EXT_DETAIL_CMD_ENTRY_FMT,
                command.entry,
                command.timeout
            ),
            color = c.textLow,
            fontSize = FontSize.caption,
            lineHeight = LineHeight.normal
        )
    }
}

@Composable
private fun ConfigSection(pluginId: String, fields: List<ExtConfigField>) {
    val c = botColors

    SectionHeader(text = Txt.EXT_DETAIL_SECTION_CONFIG)

    if (fields.isEmpty()) {
        Text(
            text = Txt.EXT_DETAIL_CONFIG_EMPTY,
            modifier = Modifier.padding(horizontal = Spacing.xs),
            color = c.textMid,
            fontSize = FontSize.small,
            lineHeight = LineHeight.normal
        )
    } else {
        Text(
            text = Txt.EXT_DETAIL_CONFIG_STORAGE_NOTE,
            modifier = Modifier.padding(horizontal = Spacing.xs),
            color = c.textMid,
            fontSize = FontSize.small,
            lineHeight = LineHeight.normal
        )
        Spacer(Modifier.height(Spacing.sm))

        RowGroup {
            for (index in fields.indices) {
                if (index > 0) RowDivider()
                ConfigFieldRow(pluginId = pluginId, field = fields[index])
            }
        }
    }
}

@Composable
private fun ConfigFieldRow(pluginId: String, field: ExtConfigField) {
    val c = botColors

    var value by remember(pluginId, field.name) {
        mutableStateOf(PackagePrefs.packageConfig(pluginId)[field.name] ?: field.default)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = field.label.ifBlank { field.name },
                modifier = Modifier.weight(1f),
                color = c.textHigh,
                fontSize = FontSize.body,
                fontWeight = FontWeight.Medium
            )
            if (field.required) {
                StatusBadge(text = Txt.HINT_REQUIRED, tone = StatusTone.Warning)
            }
        }

        Spacer(Modifier.height(Spacing.sm))

        when (field.type) {
            PluginConfigField.TYPE_BOOLEAN -> {
                Switch(
                    checked = value == "true" || value == "1",
                    onCheckedChange = { on ->
                        val next = if (on) "true" else "false"
                        value = next
                        PackagePrefs.setPackageConfig(pluginId, field.name, next)
                    }
                )
            }
            PluginConfigField.TYPE_SELECT -> {
                if (field.source == PluginConfigField.SOURCE_MODELS) {
                    // 直接用 App 里已配好的模型，用户不用再抄地址和 Key。
                    val models = remember { Config.loadModels() }
                    ConfigSelectRow(
                        value = modelLabelOf(models, value),
                        options = models.map { it.name.ifBlank { it.model } },
                        onPick = { picked ->
                            val m = models.firstOrNull { it.name.ifBlank { it.model } == picked }
                            if (m != null) {
                                value = m.id
                                // 选中即写全，省掉后面还要逐项手填。
                                PackagePrefs.setPackageConfig(pluginId, field.name, m.id)
                                applyModelTo(pluginId, m)
                            }
                        }
                    )
                } else if (field.options.isEmpty()) {
                    ConfigInputRow(
                        value = value,
                        placeholderText = field.default,
                        numeric = false,
                        onValueChange = { value = it },
                        onCommit = { PackagePrefs.setPackageConfig(pluginId, field.name, value) }
                    )
                } else {
                    ConfigSelectRow(
                        value = value,
                        options = field.options,
                        onPick = { picked ->
                            value = picked
                            PackagePrefs.setPackageConfig(pluginId, field.name, picked)
                        }
                    )
                }
            }
            else -> {
                ConfigInputRow(
                    value = value,
                    placeholderText = field.default,
                    numeric = field.type == PluginConfigField.TYPE_NUMBER,
                    onValueChange = { value = it },
                    onCommit = { PackagePrefs.setPackageConfig(pluginId, field.name, value) }
                )
            }
        }

        if (field.hint.isNotBlank()) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = field.hint,
                color = c.textLow,
                fontSize = FontSize.caption,
                lineHeight = LineHeight.normal
            )
        }

        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = "BF_CFG_" + field.name,
            color = c.textLow,
            fontSize = FontSize.caption,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun ConfigInputRow(
    value: String,
    placeholderText: String,
    numeric: Boolean,
    onValueChange: (String) -> Unit,
    onCommit: () -> Unit
) {
    var hadFocus by remember { mutableStateOf(false) }

    val commitNow by rememberUpdatedState(onCommit)

    DisposableEffect(Unit) {
        onDispose {
            if (hadFocus) commitNow()
        }
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { state ->
                if (state.isFocused) {
                    hadFocus = true
                } else if (hadFocus) {
                    onCommit()
                }
            },
        placeholder = {
            if (placeholderText.isNotEmpty()) {
                Text(text = placeholderText, fontSize = FontSize.body)
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text
        )
    )
}

@Composable
/**
 * 把选中的模型摊进插件配置。
 *
 * 插件只需要读自己的 BF_CFG_*，不用知道模型是从哪来的；
 * 这里写的是同一份配置，所以「界面选」和「跟 AI 说换模型」改的是同一个值。
 */
private fun applyModelTo(pluginId: String, m: Config.Model) {
    val p = PackagePrefs.packageConfig(pluginId)
    fun putIfDeclared(key: String, v: String) {
        if (!p.containsKey(key)) return
        PackagePrefs.setPackageConfig(pluginId, key, v)
    }
    // 只覆盖插件确实声明过的键，避免往别人的配置里塞无关字段。
    putIfDeclared("LLM_BASE_URL", m.baseUrl)
    putIfDeclared("LLM_API_KEY", m.apiKey)
    putIfDeclared("LLM_MODEL", m.model)
    putIfDeclared("LLM_TIMEOUT", m.timeout.toString())
    putIfDeclared("LLM_MAX_TOKENS", m.maxTokens.toString())
}

/** 界面上显示模型名，但存的是 id：id 改了名字也不会失效。 */
private fun modelLabelOf(models: List<Config.Model>, id: String): String {
    if (id.isBlank()) return ""
    val hit = models.firstOrNull { it.id == id } ?: return id
    return hit.name.ifBlank { hit.model }
}

@Composable
private fun ConfigSelectRow(
    value: String,
    options: List<String>,
    onPick: (String) -> Unit
) {
    val c = botColors
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.bg3, InputShape)
                .clickable { expanded = !expanded }
                .padding(horizontal = Spacing.md, vertical = Spacing.md)
        ) {
            Text(
                text = value.ifBlank { Txt.EXT_DETAIL_CONFIG_SELECT_EMPTY },
                color = if (value.isBlank()) c.textLow else c.textHigh,
                fontSize = FontSize.body
            )
        }

        if (expanded) {
            for (index in options.indices) {
                val option = options[index]
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onPick(option)
                            expanded = false
                        }
                        .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
                ) {
                    Text(
                        text = option,
                        color = if (option == value) c.brand else c.textHigh,
                        fontSize = FontSize.body
                    )
                }
            }
        }
    }
}

private fun loadDetail(pluginId: String): ExtDetail? {
    val spec = PluginRegistry.specOf(pluginId)
    val manifest = PluginRegistry.all().firstOrNull { it.id == pluginId }

    if (spec != null) {
        val commands = ArrayList<ExtCommand>(spec.commands.size)
        for (cmd in spec.commands) {
            commands.add(
                ExtCommand(
                    command = cmd.command,
                    description = cmd.description,
                    entry = cmd.entry,
                    timeout = cmd.timeoutSec,
                    scopeText = scopeText(cmd.scope),
                    confirm = cmd.confirm
                )
            )
        }

        val actions = ArrayList<ExtUiAction>(spec.uiActions.size)
        for (a in spec.uiActions) {
            actions.add(
                ExtUiAction(
                    id = a.id,
                    label = a.label.ifBlank { a.id },
                    description = a.description,
                    entry = a.entry,
                    timeoutSec = a.timeoutSec,
                    params = a.params
                )
            )
        }

        val config = ArrayList<ExtConfigField>(spec.config.size)
        for (f in spec.config) {
            config.add(
                ExtConfigField(
                    name = f.name,
                    label = f.label,
                    type = f.type,
                    default = f.default,
                    required = f.required,
                    hint = f.hint,
                    options = f.options,
                    source = f.source
                )
            )
        }

        val perms = ArrayList<ExtPerm>(spec.permissions.size)
        for (d in spec.permissions) {
            perms.add(ExtPerm(raw = d.tag.tag, tag = d.tag, reason = d.reason))
        }

        return ExtDetail(
            id = spec.id,
            name = spec.name.ifBlank { spec.id },
            version = spec.version,
            api = spec.api,
            author = spec.author,
            description = spec.description,
            license = spec.license,
            homepage = spec.homepage,
            dirPath = spec.dir.absolutePath,
            readme = readReadme(spec.dir),
            commands = commands,
            uiActions = actions,
            config = config,
            permissions = perms,
            releaseDate = spec.releaseDate,
            updatedDate = spec.updatedDate,
            installedAt = File(spec.dir, PackageManifestReader.MANIFEST_JSON).let { f ->
                runCatching { f.lastModified() }.getOrDefault(0L)
            }
        )
    }

    val found = manifest ?: return null

    val commands = ArrayList<ExtCommand>(found.commands.size)
    for (cmd in found.commands) {
        commands.add(
            ExtCommand(
                command = cmd.command,
                description = cmd.description,
                entry = cmd.entry,
                timeout = cmd.timeout,
                scopeText = scopeText(cmd.scope),
                confirm = cmd.confirm
            )
        )
    }

    val config = ArrayList<ExtConfigField>(found.config.size)
    for (f in found.config) {
        config.add(
            ExtConfigField(
                name = f.name,
                label = f.label,
                type = f.type,
                default = f.default,
                required = f.required,
                hint = f.hint,
                options = f.options,
                source = f.source
            )
        )
    }

    val perms = ArrayList<ExtPerm>(found.permissions.size)
    for (raw in found.permissions) {
        perms.add(ExtPerm(raw = raw, tag = PermissionTag.parse(raw), reason = ""))
    }

    return ExtDetail(
        id = found.id,
        name = found.name,
        version = found.version,
        api = found.api,
        author = found.author,
        description = found.description,
        license = found.license,
        homepage = found.homepage,
        dirPath = found.dir.absolutePath,
        readme = readReadme(found.dir),
        commands = commands,
        uiActions = emptyList(),
        config = config,
        permissions = perms,
        releaseDate = found.releaseDate,
        updatedDate = found.updatedDate,
        installedAt = found.installedAt
    )
}

private const val README_MAX_CHARS = 8000

private fun readReadme(dir: File): String? {
    val candidates = listOf("README.md", "readme.md")
    for (name in candidates) {
        val f = File(dir, name)
        if (!f.isFile) continue
        return try {
            val text = f.readText()
            when {
                text.isBlank() -> null
                text.length > README_MAX_CHARS ->
                    text.take(README_MAX_CHARS) + Txt.EXT_DETAIL_README_TRUNCATED
                else -> text
            }
        } catch (e: Exception) {
            null
        }
    }
    return null
}

private fun scopeText(scope: List<String>): String {
    val c2c = scope.contains("c2c")
    val group = scope.contains("group")
    return when {
        c2c && group -> Txt.EXT_DETAIL_SCOPE_BOTH
        group -> Txt.EXT_DETAIL_SCOPE_GROUP
        c2c -> Txt.EXT_DETAIL_SCOPE_C2C
        else -> Txt.EXT_DETAIL_UNDECLARED
    }
}

private data class ExtCommand(
    val command: String,
    val description: String,
    val entry: String,
    val timeout: Int,
    val scopeText: String,
    val confirm: Boolean
)

private data class ExtUiAction(
    val id: String,
    val label: String,
    val description: String,
    val entry: String,
    val timeoutSec: Int,
    val params: List<PackageParam>
)

private data class ExtConfigField(
    val name: String,
    val label: String,
    val type: String,
    val default: String,
    val required: Boolean,
    val hint: String,
    val options: List<String>,
    val source: String = ""
)

private data class ExtPerm(
    val raw: String,
    val tag: PermissionTag?,
    val reason: String
)

private data class ExtDetail(
    val id: String,
    val name: String,
    val version: String,
    val api: Int,
    val author: String,
    val description: String,
    val license: String,
    val homepage: String,
    val dirPath: String,
    val readme: String?,
    val commands: List<ExtCommand>,
    val uiActions: List<ExtUiAction>,
    val config: List<ExtConfigField>,
    val permissions: List<ExtPerm>,
    val releaseDate: String,
    val updatedDate: String,
    val installedAt: Long
)

private fun formatInstalledAt(ms: Long): String {
    val f = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
    return f.format(java.util.Date(ms))
}
