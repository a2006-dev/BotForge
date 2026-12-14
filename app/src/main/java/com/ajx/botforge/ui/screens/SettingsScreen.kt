package com.ajx.botforge.ui.screens

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.FileProvider
import com.ajx.botforge.BuildConfig
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.ConfigBundle
import com.ajx.botforge.data.ConfigLoadError
import com.ajx.botforge.data.SecretStore
import com.ajx.botforge.ai.TtsCloud
import com.ajx.botforge.ui.components.AppTextField
import com.ajx.botforge.ui.components.BotDialog
import com.ajx.botforge.ui.components.MultilineField
import com.ajx.botforge.ui.components.FormField
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.RiskConfirmSheet
import com.ajx.botforge.ui.components.RiskConfirmSpec
import com.ajx.botforge.ui.components.RiskLevel
import com.ajx.botforge.ui.components.SectionHeader
import com.ajx.botforge.ui.components.SmallButton
import com.ajx.botforge.ui.components.ToggleRow
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.ThemeMode
import com.ajx.botforge.ui.theme.botColors
import com.ajx.botforge.ui.data.UiPrefs
import com.ajx.botforge.ui.text.Txt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onRequestBattery: () -> Unit,
    onRequestOverlay: () -> Unit,
    onApplyShizuku: () -> Unit,
    onReloadBots: () -> Unit,
    onOpenTerminal: () -> Unit = {},
    onOpenToolPackages: () -> Unit = {},
    onOpenCapabilities: () -> Unit = {},
    onOpenPersonas: () -> Unit = {},
    onOpenModels: () -> Unit = {},
    onOpenPermissions: () -> Unit = {},
    onOpenTtsLogin: (String) -> Unit = {},
    onOpenTokenStats: () -> Unit = {},
    onExportConfig: (() -> Unit)? = null,
    onImportConfig: (() -> Unit)? = null
) {
    val c = botColors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val themeMode by UiPrefs.themeMode.collectAsState()
    var autoStart by remember { mutableStateOf(true) }
    var keepAlive by remember { mutableStateOf(true) }
    var autoRestart by remember { mutableStateOf(true) }
    var searchEnabled by remember { mutableStateOf(true) }
    var agentEnabled by remember { mutableStateOf(false) }
    var moodEnabled by remember { mutableStateOf(true) }
    var moodSendImage by remember { mutableStateOf(true) }
    var naturalTone by remember { mutableStateOf(true) }
    var replyByQuote by remember { mutableStateOf(true) }
    var voiceReply by remember { mutableStateOf(false) }
    var voiceChars by remember { mutableIntStateOf(40) }
    var ttsBackend by remember { mutableStateOf("local") }
    var ttsVoice by remember { mutableStateOf("") }
    var ttsIns by remember { mutableStateOf("") }
    var accounts by remember { mutableStateOf(Config.ttsAccounts()) }
    var activeAcct by remember { mutableStateOf(Config.ttsActiveAccountId) }
    var acctName by remember { mutableStateOf("") }
    var ttsKey by remember { mutableStateOf("") }
    var ttsKeyMsg by remember { mutableStateOf("") }
    var ttsChecking by remember { mutableStateOf(false) }
    var ttsCookie by remember { mutableStateOf("") }
    var ttsClaimMsg by remember { mutableStateOf("") }
    var msgFor by remember { mutableStateOf("") }
    var ttsClaiming by remember { mutableStateOf(false) }
    var creditAuto by remember { mutableStateOf(true) }
    var usageHead by remember { mutableStateOf("") }
    var usageRows by remember { mutableStateOf(listOf<String>()) }
    var proactiveEnabled by remember { mutableStateOf(false) }
    var proactiveWindow by remember { mutableStateOf("09:00-23:00") }
    var proactiveGap by remember { mutableIntStateOf(90) }
    var proactiveLimit by remember { mutableIntStateOf(3) }
    var proactiveQuiet by remember { mutableIntStateOf(20) }
    var proactiveChars by remember { mutableIntStateOf(12) }
    var proactiveTargets by remember { mutableStateOf("") }
    var proactivePrompt by remember { mutableStateOf("") }
    var toolRounds by remember { mutableIntStateOf(Config.toolMaxRounds) }
    var termMode by remember { mutableIntStateOf(Config.termMode) }
    var termChosen by remember { mutableStateOf(Config.termChosen) }
    var logEnabled by remember { mutableStateOf(true) }
    var searchTrigger by remember { mutableStateOf("model") }
    var wsIsolation by remember { mutableStateOf(false) }
    var storageIsolation by remember { mutableStateOf(false) }
    var storageRiskSpec by remember { mutableStateOf<RiskConfirmSpec?>(null) }
    var bundleResult by remember { mutableStateOf<ConfigBundle.Result?>(null) }
    var bundleFileName by remember { mutableStateOf("") }
    var secretMode by remember { mutableStateOf(SecretStore.storageMode()) }
    var secretPutFailure by remember { mutableStateOf<SecretStore.PutFailure?>(null) }
    var configError by remember { mutableStateOf<ConfigLoadError?>(null) }
    var showConfigError by remember { mutableStateOf(false) }
    var configErrorCount by remember { mutableIntStateOf(0) }
    val pendingDesc = remember(configErrorCount, configError) {
        val list = Config.pendingLoadErrors()
        if (list.isEmpty()) Txt.CONFIG_ERROR_DESC_NONE
        else Txt.CONFIG_ERROR_DESC_FMT.format(list.joinToString("、") { it.section })
    }

    LaunchedEffect(Unit) {
        autoStart = Config.autoStart
        keepAlive = Config.keepAlive
        autoRestart = Config.autoRestart
        searchEnabled = Config.searchEnabled
        agentEnabled = Config.agentEnabled
        moodEnabled = Config.moodEnabled
        moodSendImage = Config.moodSendImage
        naturalTone = Config.naturalTone
        replyByQuote = Config.replyByQuote
        voiceReply = Config.voiceReplyEnabled
        voiceChars = Config.voiceReplyMaxChars
        ttsBackend = Config.ttsBackend
        ttsVoice = Config.ttsVoiceId
        ttsIns = Config.ttsInstructions
        accounts = Config.ttsAccounts()
        activeAcct = Config.ttsActiveAccountId
        creditAuto = Config.creditAutoClaim
        proactiveEnabled = Config.proactiveEnabled
        proactiveWindow = Config.proactiveWindow
        proactiveGap = Config.proactiveMinGapMin
        proactiveLimit = Config.proactiveDailyLimit
        proactiveQuiet = Config.proactiveQuietMin
        proactiveChars = Config.proactiveMinChars
        proactiveTargets = Config.proactiveTargets
        proactivePrompt = Config.proactivePrompt
        toolRounds = Config.toolMaxRounds
        termMode = Config.termMode
        termChosen = Config.termChosen
        logEnabled = Config.logEnabled
        searchTrigger = Config.searchTrigger
        wsIsolation = Config.workspaceIsolation
        storageIsolation = Config.storageIsolation
        secretMode = SecretStore.storageMode()
        secretPutFailure = SecretStore.lastPutFailure()
    }

    fun doExport() {
        bundleFileName = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) { ConfigBundle.export(null) }
            if (!r.ok) {
                bundleResult = r
                return@launch
            }
            val f = File(ctx.cacheDir, "botforge_preset_" + System.currentTimeMillis() + ".json")
            val written = try {
                withContext(Dispatchers.IO) { f.writeText(r.json) }
                true
            } catch (e: Exception) {
                bundleResult = ConfigBundle.Result(
                    ok = false,
                    error = Txt.SET_EXPORT_WRITE_FAILED + (e.message ?: e.javaClass.simpleName)
                )
                false
            }
            if (!written) return@launch

            bundleResult = r
            bundleFileName = f.name
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, Txt.SET_EXPORT_SUBJECT)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(Intent.createChooser(send, Txt.SET_EXPORT_CHOOSER))
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            bundleFileName = ""
            scope.launch {
                val text = try {
                    withContext(Dispatchers.IO) { readTextFromUri(ctx, uri) }
                } catch (e: Exception) {
                    bundleResult = ConfigBundle.Result(
                        ok = false,
                        error = Txt.SET_IMPORT_READ_FAILED + (e.message ?: e.javaClass.simpleName)
                    )
                    return@launch
                }
                bundleResult = withContext(Dispatchers.IO) { ConfigBundle.importFrom(text) }
            }
        }
    }

    val exportClick: () -> Unit = onExportConfig ?: { doExport() }
    val importClick: () -> Unit = onImportConfig ?: {
        importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg1)
    ) {
        PageTopBar(title = Txt.TITLE_SETTINGS, onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            SettingGroup {
                ActionRow(
                    title = Txt.CONFIG_ERROR_TITLE,
                    desc = pendingDesc,
                    action = Txt.CONFIG_ERROR_ACTION,
                    onClick = {
                        configError = Config.pendingLoadErrors().firstOrNull()
                        showConfigError = true
                    }
                )
            }

            SectionHeader(Txt.SET_SECTION_GLOBAL_RUN)
            SettingGroup {
                ToggleRow(
                    title = Txt.SET_BOOT_TITLE,
                    subtitle = Txt.SET_BOOT_DESC,
                    checked = autoStart,
                    onCheckedChange = { v ->
                        autoStart = v
                        Config.autoStart = v
                    }
                )
                SettingDivider()
                ToggleRow(
                    title = Txt.SET_KEEPALIVE_TITLE,
                    subtitle = Txt.SET_KEEPALIVE_DESC,
                    checked = keepAlive,
                    onCheckedChange = { v ->
                        keepAlive = v
                        Config.keepAlive = v
                    }
                )
                SettingDivider()
                ToggleRow(
                    title = Txt.SET_AUTORESTART_TITLE,
                    subtitle = if (autoRestart)
                        Txt.SET_AUTORESTART_DESC_ON
                    else
                        Txt.SET_AUTORESTART_DESC_OFF,
                    checked = autoRestart,
                    onCheckedChange = { v ->
                        autoRestart = v
                        Config.autoRestart = v
                        if (v) {
                            Config.userStopped = false
                        }
                    }
                )
                SettingDivider()
                ToggleRow(
                    title = Txt.SET_LOG_TITLE,
                    subtitle = Txt.SET_LOG_DESC,
                    checked = logEnabled,
                    onCheckedChange = { v ->
                        logEnabled = v
                        Config.logEnabled = v
                    }
                )
                SettingDivider()
                ActionRow(
                    title = Txt.SET_BATTERY_TITLE,
                    desc = Txt.SET_BATTERY_DESC,
                    action = Txt.SET_ACTION_GOTO_SETTINGS,
                    onClick = onRequestBattery
                )
                SettingDivider()
                ActionRow(
                    title = Txt.SET_OVERLAY_TITLE,
                    desc = Txt.SET_OVERLAY_DESC,
                    action = Txt.SET_ACTION_GRANT,
                    onClick = onRequestOverlay
                )
                SettingDivider()
                ActionRow(
                    title = Txt.SET_SHIZUKU,
                    desc = Txt.SET_SHIZUKU_DESC,
                    action = Txt.TOOL_RUN,
                    onClick = onApplyShizuku
                )
                SettingDivider()
                ActionRow(
                    title = Txt.SET_RELOAD_TITLE,
                    desc = Txt.SET_RELOAD_DESC,
                    action = Txt.SET_ACTION_RELOAD,
                    onClick = onReloadBots
                )
            }

            SectionHeader(Txt.SET_SECTION_AI_SEARCH)
            SettingGroup {
                ActionRow(
                    title = Txt.LINK_MODEL,
                    desc = Txt.LINK_MODEL_DESC,
                    action = Txt.SET_ACTION_MANAGE,
                    onClick = onOpenModels
                )
                SettingDivider()
                ActionRow(
                    title = Txt.TITLE_TOKEN_STATS,
                    desc = Txt.TOKEN_STATS_ENTRY_DESC,
                    action = Txt.SET_ACTION_MANAGE,
                    onClick = onOpenTokenStats
                )
                SettingDivider()
                ActionRow(
                    title = Txt.LINK_PERSONA,
                    desc = Txt.LINK_PERSONA_DESC,
                    action = Txt.SET_ACTION_MANAGE,
                    onClick = onOpenPersonas
                )
                SettingDivider()
                ToggleRow(
                    title = Txt.SET_SEARCH_TITLE,
                    subtitle = Txt.SET_SEARCH_DESC,
                    checked = searchEnabled,
                    onCheckedChange = { v ->
                        searchEnabled = v
                        Config.searchEnabled = v
                    }
                )
                SettingDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = Txt.SET_SEARCH_TRIGGER,
                            color = c.textHigh,
                            fontSize = FontSize.body,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (searchTrigger == "model") {
                                Txt.SET_SEARCH_MODE_MODEL_DESC
                            } else {
                                Txt.SET_SEARCH_MODE_KEYWORD_DESC
                            },
                            color = c.textLow,
                            fontSize = FontSize.caption
                        )
                    }
                    SmallButton(
                        text = if (searchTrigger == "model") Txt.SET_SEARCH_MODEL else Txt.SET_SEARCH_KEYWORD,
                        onClick = {
                            val next = if (searchTrigger == "model") "keyword" else "model"
                            searchTrigger = next
                            Config.searchTrigger = next
                        }
                    )
                }
                SettingDivider()
                ToggleRow(
                    title = Txt.SET_AGENT_TITLE,
                    subtitle = Txt.SET_AGENT_DESC,
                    checked = agentEnabled,
                    onCheckedChange = { v ->
                        agentEnabled = v
                        Config.agentEnabled = v
                    }
                )
                if (agentEnabled) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.md, vertical = Spacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = Txt.SET_TOOL_ROUNDS_TITLE,
                                color = c.textHigh,
                                fontSize = FontSize.body,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = Txt.SET_TOOL_ROUNDS_DESC,
                                color = c.textLow,
                                fontSize = FontSize.caption
                            )
                        }
                        Spacer(Modifier.width(Spacing.sm))
                        SmallButton(text = "−") {
                            val next = (toolRounds - 1).coerceAtLeast(Config.MIN_TOOL_ROUNDS)
                            toolRounds = next
                            Config.toolMaxRounds = next
                        }
                        Text(
                            text = toolRounds.toString(),
                            color = c.textHigh,
                            fontSize = FontSize.body,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = Spacing.sm)
                        )
                        SmallButton(text = "+") {
                            val next = (toolRounds + 1).coerceAtMost(Config.MAX_TOOL_ROUNDS)
                            toolRounds = next
                            Config.toolMaxRounds = next
                        }
                    }
                    SettingDivider()
                    val pkgCount = com.ajx.botforge.ai.tool.PackageRegistry.all().size
                    val toolCount = com.ajx.botforge.ai.tool.PackageRegistry.activeTools().size
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenToolPackages)
                            .padding(horizontal = Spacing.md, vertical = Spacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = Txt.SET_PKG_ENTRY_TITLE,
                                color = c.textHigh,
                                fontSize = FontSize.body,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (pkgCount == 0) Txt.SET_PKG_LOADING
                                else String.format(Txt.SET_PKG_SUMMARY_FMT, pkgCount, toolCount),
                                color = c.textLow,
                                fontSize = FontSize.caption
                            )
                        }
                        SmallButton(text = Txt.SET_ACTION_MANAGE, onClick = onOpenToolPackages)
                    }
                }
            }

            SectionHeader(Txt.SET_SECTION_MOOD)
            SettingGroup {
                ToggleRow(
                    title = Txt.SET_MOOD_TITLE,
                    subtitle = Txt.SET_MOOD_DESC,
                    checked = moodEnabled,
                    onCheckedChange = { v ->
                        moodEnabled = v
                        Config.moodEnabled = v
                    }
                )
                ToggleRow(
                    title = Txt.SET_MOOD_SEND_TITLE,
                    subtitle = Txt.SET_MOOD_SEND_DESC,
                    checked = moodSendImage,
                    onCheckedChange = { v ->
                        moodSendImage = v
                        Config.moodSendImage = v
                    }
                )
            }

            SectionHeader(Txt.SET_SECTION_TONE)
            SettingGroup {
                ToggleRow(
                    title = Txt.SET_TONE_TITLE,
                    subtitle = Txt.SET_TONE_DESC,
                    checked = naturalTone,
                    onCheckedChange = { v ->
                        naturalTone = v
                        Config.naturalTone = v
                    }
                )
                SettingDivider()
                ToggleRow(
                    title = Txt.SET_QUOTE_TITLE,
                    subtitle = Txt.SET_QUOTE_DESC,
                    checked = replyByQuote,
                    onCheckedChange = { v ->
                        replyByQuote = v
                        Config.replyByQuote = v
                    }
                )
                SettingDivider()
                ToggleRow(
                    title = Txt.SET_VOICE_TITLE,
                    subtitle = Txt.SET_VOICE_DESC,
                    checked = voiceReply,
                    onCheckedChange = { v ->
                        voiceReply = v
                        Config.voiceReplyEnabled = v
                    }
                )
                SettingDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.md)
                ) {
                    Text(
                        text = Txt.SET_TTS_BACKEND,
                        color = botColors.textHigh,
                        fontSize = FontSize.body,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = Txt.SET_TTS_BACKEND_DESC,
                        color = botColors.textLow,
                        fontSize = FontSize.caption
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        SmallButton(
                            text = Txt.SET_TTS_LOCAL,
                            primary = ttsBackend == "local",
                            onClick = {
                                ttsBackend = "local"
                                Config.ttsBackend = "local"
                            }
                        )
                        SmallButton(
                            text = Txt.SET_TTS_CLOUD,
                            primary = ttsBackend == "cloud",
                            onClick = {
                                ttsBackend = "cloud"
                                Config.ttsBackend = "cloud"
                            }
                        )
                    }
                }
                if (ttsBackend == "cloud") {
                    SettingDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.md, vertical = Spacing.md)
                    ) {
                        Text(
                            text = Txt.SET_TTS_ACCOUNTS,
                            color = botColors.textHigh,
                            fontSize = FontSize.body,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = Txt.SET_TTS_ACCOUNTS_DESC,
                            color = botColors.textLow,
                            fontSize = FontSize.caption
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        if (accounts.isEmpty()) {
                            Text(
                                text = Txt.SET_TTS_ACCOUNT_NONE,
                                color = botColors.textLow,
                                fontSize = FontSize.caption
                            )
                        }
                        for (a in accounts) {
                            val isActive = a.id == activeAcct
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = Spacing.xs)
                                    .background(
                                        if (isActive) botColors.bg3 else botColors.bg2,
                                        RoundedCornerShape(Radius.md)
                                    )
                                    .border(
                                        Sizes.hairline,
                                        if (isActive) botColors.brand else botColors.line,
                                        RoundedCornerShape(Radius.md)
                                    )
                                    .padding(Spacing.sm)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                                ) {
                                    Text(
                                        text = a.name,
                                        color = botColors.textHigh,
                                        fontSize = FontSize.body,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (isActive) {
                                        Text(
                                            text = Txt.SET_TTS_ACCOUNT_ACTIVE,
                                            color = botColors.brand,
                                            fontSize = FontSize.caption
                                        )
                                    }
                                    Text(
                                        text = (if (SecretStore.get(SecretStore.ttsAccountKey(a.id)).isNotEmpty())
                                            Txt.SET_TTS_ACCOUNT_KEY_DONE else Txt.SET_TTS_ACCOUNT_KEY_NONE) +
                                            " · " +
                                            (if (SecretStore.get(SecretStore.ttsAccountCookie(a.id)).isNotEmpty())
                                                Txt.SET_TTS_ACCOUNT_COOKIE_DONE else Txt.SET_TTS_ACCOUNT_COOKIE_NONE),
                                        color = botColors.textLow,
                                        fontSize = FontSize.caption
                                    )
                                }
                                Spacer(Modifier.height(Spacing.xs))
                                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                    SmallButton(
                                        text = Txt.SET_TTS_ACCOUNT_LOGIN,
                                        onClick = { onOpenTtsLogin(a.id) }
                                    )
                                    SmallButton(
                                        text = Txt.SET_TTS_CLAIM,
                                        enabled = !ttsClaiming,
                                        onClick = {
                                            ttsClaiming = true
                                            msgFor = a.id
                                            usageRows = emptyList()
                                            ttsClaimMsg = Txt.SET_TTS_WORKING
                                            Thread {
                                                var em = ""
                                                val r = TtsCloud.claimDaily(a) { em = it }
                                                if (r != null) {
                                                    Config.markCreditClaimed(a.id, todayKey())
                                                }
                                                mainHandler.post {
                                                    ttsClaiming = false
                                                    ttsClaimMsg = r ?: em
                                                }
                                            }.start()
                                        }
                                    )
                                }
                                Spacer(Modifier.height(Spacing.xs))
                                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                    SmallButton(
                                        text = Txt.SET_TTS_SUMMARY,
                                        enabled = !ttsClaiming,
                                        onClick = {
                                            msgFor = a.id
                                            usageRows = emptyList()
                                            ttsClaimMsg = Txt.SET_TTS_WORKING
                                            Thread {
                                                var em = ""
                                                val r = TtsCloud.creditSummary(a) { em = it }
                                                mainHandler.post {
                                                    ttsClaimMsg = r ?: em
                                                }
                                            }.start()
                                        }
                                    )
                                    SmallButton(
                                        text = Txt.SET_TTS_USAGE,
                                        enabled = !ttsClaiming,
                                        onClick = {
                                            msgFor = a.id
                                            usageRows = emptyList()
                                            ttsClaimMsg = Txt.SET_TTS_WORKING
                                            Thread {
                                                var em = ""
                                                val r = TtsCloud.usageList(a) { em = it }
                                                mainHandler.post {
                                                    if (r != null) {
                                                        ttsClaimMsg = r.first
                                                        usageRows = r.second.map { u ->
                                                            u.whenText + "  " + u.chars + " 字 " +
                                                                u.cost + " 积分"
                                                        }
                                                    } else {
                                                        ttsClaimMsg = em
                                                    }
                                                }
                                            }.start()
                                        }
                                    )
                                }
                                if (msgFor == a.id && ttsClaimMsg.isNotEmpty()) {
                                    Spacer(Modifier.height(Spacing.xs))
                                    Text(
                                        text = ttsClaimMsg,
                                        color = botColors.textMid,
                                        fontSize = FontSize.caption
                                    )
                                    for (row in usageRows) {
                                        Text(
                                            text = row,
                                            color = botColors.textLow,
                                            fontSize = FontSize.caption
                                        )
                                    }
                                }
                                Spacer(Modifier.height(Spacing.xs))
                                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                    if (!isActive) {
                                        SmallButton(
                                            text = Txt.SET_TTS_ACCOUNT_SET_ACTIVE,
                                            onClick = {
                                                Config.ttsActiveAccountId = a.id
                                                activeAcct = a.id
                                            }
                                        )
                                    }
                                    SmallButton(
                                        text = Txt.SET_TTS_ACCOUNT_DELETE,
                                        onClick = {
                                            Config.removeTtsAccount(a.id)
                                            accounts = Config.ttsAccounts()
                                            activeAcct = Config.ttsActiveAccountId
                                        }
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(Spacing.sm))
                        FormField(
                            label = Txt.SET_TTS_ACCOUNT_ADD,
                            value = acctName,
                            onValueChange = { acctName = it },
                            placeholder = Txt.SET_TTS_ACCOUNT_NAME_PH
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            SmallButton(
                                text = Txt.SET_TTS_ACCOUNT_ADD,
                                primary = true,
                                onClick = {
                                    val created = Config.addTtsAccount(acctName)
                                    acctName = ""
                                    accounts = Config.ttsAccounts()
                                    activeAcct = Config.ttsActiveAccountId
                                    ttsKeyMsg = created.name + " 已添加，接着填 Key 或登录"
                                }
                            )
                            if (ttsKeyMsg.isNotEmpty()) {
                                Text(
                                    text = ttsKeyMsg,
                                    color = botColors.textLow,
                                    fontSize = FontSize.caption
                                )
                            }
                        }
                        val sel = accounts.firstOrNull { it.id == activeAcct } ?: accounts.firstOrNull()
                        if (sel != null) {
                            Spacer(Modifier.height(Spacing.md))
                            Text(
                                text = Txt.SET_TTS_ACCOUNT_TITLE + " · " + sel.name,
                                color = botColors.textHigh,
                                fontSize = FontSize.small,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(Spacing.xs))
                            FormField(
                                label = Txt.SET_TTS_KEY,
                                value = ttsKey,
                                onValueChange = { ttsKey = it },
                                placeholder = if (SecretStore.get(SecretStore.ttsAccountKey(sel.id)).isNotEmpty())
                                    Txt.SET_TTS_KEY_SAVED else "brz_...",
                                helper = Txt.SET_TTS_KEY_DESC
                            )
                            Spacer(Modifier.height(Spacing.xs))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                            ) {
                                SmallButton(
                                    text = if (ttsChecking) Txt.SET_TTS_CHECKING else Txt.SET_TTS_CHECK,
                                    onClick = {
                                        if (!ttsChecking) {
                                            val use = ttsKey.trim().ifEmpty {
                                                SecretStore.get(SecretStore.ttsAccountKey(sel.id))
                                            }
                                            ttsChecking = true
                                            ttsKeyMsg = ""
                                            Thread {
                                                var em = ""
                                                val ok = TtsCloud.probe(use) { em = it }
                                                if (ok != null) {
                                                    SecretStore.put(SecretStore.ttsAccountKey(sel.id), use)
                                                }
                                                mainHandler.post {
                                                    ttsChecking = false
                                                    if (ok != null) {
                                                        ttsKey = ""
                                                        ttsKeyMsg = sel.name + "：" + ok
                                                        accounts = Config.ttsAccounts()
                                                    } else {
                                                        ttsKeyMsg = em
                                                    }
                                                }
                                            }.start()
                                        }
                                    }
                                )
                            }
                            Spacer(Modifier.height(Spacing.md))
                            FormField(
                                label = Txt.SET_TTS_COOKIE,
                                value = ttsCookie,
                                onValueChange = { ttsCookie = it },
                                placeholder = if (SecretStore.get(SecretStore.ttsAccountCookie(sel.id)).isNotEmpty())
                                    Txt.SET_TTS_KEY_SAVED else "breeze_blue_session=...",
                                helper = Txt.SET_TTS_COOKIE_DESC,
                                singleLine = false
                            )
                            Spacer(Modifier.height(Spacing.xs))
                            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                SmallButton(
                                    text = Txt.SET_TTS_LOGIN_GRAB,
                                    onClick = {
                                        val v = ttsCookie.trim()
                                        if (v.isNotEmpty()) {
                                            SecretStore.put(SecretStore.ttsAccountCookie(sel.id), v)
                                            ttsCookie = ""
                                            ttsKeyMsg = sel.name + " Cookie 已保存"
                                            accounts = Config.ttsAccounts()
                                        }
                                    }
                                )
                            }
                        }
                        Spacer(Modifier.height(Spacing.sm))
                        ToggleRow(
                            title = Txt.SET_TTS_AUTO,
                            subtitle = Txt.SET_TTS_AUTO_DESC,
                            checked = creditAuto,
                            onCheckedChange = { v ->
                                creditAuto = v
                                Config.creditAutoClaim = v
                            }
                        )
                        if (usageHead.isNotEmpty()) {
                            Spacer(Modifier.height(Spacing.sm))
                            Text(
                                text = usageHead,
                                color = botColors.textMid,
                                fontSize = FontSize.caption
                            )
                            if (usageRows.isEmpty()) {
                                Text(
                                    text = Txt.SET_TTS_USAGE_EMPTY,
                                    color = botColors.textLow,
                                    fontSize = FontSize.caption
                                )
                            } else {
                                for (row in usageRows) {
                                    Text(
                                        text = row,
                                        color = botColors.textLow,
                                        fontSize = FontSize.caption
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(Spacing.md))
                        FormField(
                            label = Txt.SET_TTS_VOICE,
                            value = ttsVoice,
                            onValueChange = {
                                ttsVoice = it
                                Config.ttsVoiceId = it
                            },
                            helper = Txt.SET_TTS_VOICE_DESC
                        )
                        Spacer(Modifier.height(Spacing.md))
                        FormField(
                            label = Txt.SET_TTS_INSTRUCTION,
                            value = ttsIns,
                            onValueChange = {
                                ttsIns = it
                                Config.ttsInstructions = it
                            },
                            placeholder = Txt.SET_TTS_INSTRUCTION_DESC,
                            singleLine = false
                        )
                    }
                }

                SettingDivider()
                StepRow(
                    title = Txt.SET_VOICE_CHARS,
                    desc = Txt.SET_VOICE_CHARS_DESC,
                    value = voiceChars,
                    onDec = {
                        val next = (voiceChars - 10).coerceAtLeast(10)
                        voiceChars = next
                        Config.voiceReplyMaxChars = next
                    },
                    onInc = {
                        val next = (voiceChars + 10).coerceAtMost(120)
                        voiceChars = next
                        Config.voiceReplyMaxChars = next
                    }
                )
            }

            SectionHeader(Txt.SET_SECTION_PROACTIVE)
            SettingGroup {
                ToggleRow(
                    title = Txt.SET_PROACTIVE_TITLE,
                    subtitle = Txt.SET_PROACTIVE_DESC,
                    checked = proactiveEnabled,
                    onCheckedChange = { v ->
                        proactiveEnabled = v
                        Config.proactiveEnabled = v
                    }
                )
                SettingDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.md)
                ) {
                    Text(
                        text = Txt.SET_PROACTIVE_WINDOW,
                        color = c.textHigh,
                        fontSize = FontSize.body,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = Txt.SET_PROACTIVE_WINDOW_DESC,
                        color = c.textLow,
                        fontSize = FontSize.caption
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    AppTextField(
                        value = proactiveWindow,
                        onValueChange = {
                            proactiveWindow = it
                            Config.proactiveWindow = it
                        },
                        placeholder = Txt.SET_PROACTIVE_WINDOW_HINT,
                        singleLine = true
                    )
                }
                SettingDivider()
                StepRow(
                    title = Txt.SET_PROACTIVE_LIMIT,
                    desc = Txt.SET_PROACTIVE_LIMIT_DESC,
                    value = proactiveLimit,
                    onDec = {
                        val next = (proactiveLimit - 1).coerceAtLeast(1)
                        proactiveLimit = next
                        Config.proactiveDailyLimit = next
                    },
                    onInc = {
                        val next = (proactiveLimit + 1).coerceAtMost(20)
                        proactiveLimit = next
                        Config.proactiveDailyLimit = next
                    }
                )
                SettingDivider()
                StepRow(
                    title = Txt.SET_PROACTIVE_GAP,
                    desc = Txt.SET_PROACTIVE_GAP_DESC,
                    value = proactiveGap,
                    onDec = {
                        val next = (proactiveGap - 10).coerceAtLeast(10)
                        proactiveGap = next
                        Config.proactiveMinGapMin = next
                    },
                    onInc = {
                        val next = (proactiveGap + 10).coerceAtMost(720)
                        proactiveGap = next
                        Config.proactiveMinGapMin = next
                    }
                )
                SettingDivider()
                StepRow(
                    title = Txt.SET_PROACTIVE_QUIET,
                    desc = Txt.SET_PROACTIVE_QUIET_DESC,
                    value = proactiveQuiet,
                    onDec = {
                        val next = (proactiveQuiet - 5).coerceAtLeast(0)
                        proactiveQuiet = next
                        Config.proactiveQuietMin = next
                    },
                    onInc = {
                        val next = (proactiveQuiet + 5).coerceAtMost(240)
                        proactiveQuiet = next
                        Config.proactiveQuietMin = next
                    }
                )
                SettingDivider()
                StepRow(
                    title = Txt.SET_PROACTIVE_CHARS,
                    desc = Txt.SET_PROACTIVE_CHARS_DESC,
                    value = proactiveChars,
                    onDec = {
                        val next = (proactiveChars - 2).coerceAtLeast(4)
                        proactiveChars = next
                        Config.proactiveMinChars = next
                    },
                    onInc = {
                        val next = (proactiveChars + 2).coerceAtMost(200)
                        proactiveChars = next
                        Config.proactiveMinChars = next
                    }
                )
                SettingDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.md)
                ) {
                    Text(
                        text = Txt.SET_PROACTIVE_TARGETS,
                        color = c.textHigh,
                        fontSize = FontSize.body,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = Txt.SET_PROACTIVE_TARGETS_DESC,
                        color = c.textLow,
                        fontSize = FontSize.caption
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    MultilineField(
                        label = Txt.SET_PROACTIVE_TARGETS_FIELD,
                        value = proactiveTargets,
                        onValueChange = {
                            proactiveTargets = it
                            Config.proactiveTargets = it
                        },
                        placeholder = Txt.SET_PROACTIVE_TARGETS_HINT
                    )
                }
                SettingDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.md)
                ) {
                    Text(
                        text = Txt.SET_PROACTIVE_PROMPT,
                        color = c.textHigh,
                        fontSize = FontSize.body,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = Txt.SET_PROACTIVE_PROMPT_DESC,
                        color = c.textLow,
                        fontSize = FontSize.caption
                    )
                    Text(
                        text = Txt.SET_PROACTIVE_TOOLS_DESC,
                        color = c.textLow,
                        fontSize = FontSize.caption
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    MultilineField(
                        label = Txt.SET_PROACTIVE_PROMPT_FIELD,
                        value = proactivePrompt,
                        onValueChange = {
                            proactivePrompt = it
                            Config.proactivePrompt = it
                        },
                        placeholder = Txt.SET_PROACTIVE_PROMPT_HINT
                    )
                }
            }

            SectionHeader(Txt.SET_SECTION_TOOLS_SECURITY)
            SettingGroup {
                ActionRow(
                    title = Txt.LINK_PERMISSIONS,
                    desc = Txt.LINK_PERMISSIONS_DESC,
                    action = Txt.SET_ACTION_MANAGE,
                    onClick = onOpenPermissions
                )
                SettingDivider()
                ActionRow(
                    title = Txt.SET_SECTION_ECOSYSTEM,
                    desc = Txt.CAP_ENTRY_DESC,
                    action = Txt.CAP_ENTRY_ACTION,
                    onClick = onOpenCapabilities
                )
                SettingDivider()
                ToggleRow(
                    title = Txt.SET_WS_TITLE,
                    subtitle = String.format(Txt.SET_WS_DESC_FMT, Config.workspaceRoot),
                    checked = wsIsolation,
                    onCheckedChange = { v ->
                        wsIsolation = v
                        Config.workspaceIsolation = v
                    }
                )
                SettingDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (secretMode == SecretStore.StorageMode.KEYSTORE) c.bg2 else c.dangerGhost
                        )
                        .padding(horizontal = Spacing.md, vertical = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = Txt.SET_SECRET_STORE_TITLE,
                            color = c.textHigh,
                            fontSize = FontSize.body,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (secretMode == SecretStore.StorageMode.KEYSTORE)
                                Txt.SET_SECRET_STORE_DESC_SECURE
                            else Txt.SET_SECRET_STORE_DESC_PLAINTEXT,
                            color = if (secretMode == SecretStore.StorageMode.KEYSTORE) c.textLow else c.danger,
                            fontSize = FontSize.caption
                        )
                    }
                    Spacer(Modifier.width(Spacing.md))
                    Text(
                        text = if (secretMode == SecretStore.StorageMode.KEYSTORE)
                            Txt.SET_SECRET_STORE_STATE_SECURE
                        else Txt.SET_SECRET_STORE_STATE_PLAINTEXT,
                        color = if (secretMode == SecretStore.StorageMode.KEYSTORE) c.textMid else c.danger,
                        fontSize = FontSize.small,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (secretMode != SecretStore.StorageMode.KEYSTORE) {
                    SecretWarning(
                        title = Txt.SET_SECRET_STORE_WARN_PLAINTEXT_TITLE,
                        body = Txt.SET_SECRET_STORE_WARN_PLAINTEXT_BODY
                    )
                }
                val putFailure = secretPutFailure
                if (putFailure != null) {
                    SecretWarning(
                        title = Txt.SET_SECRET_STORE_WARN_PUT_TITLE,
                        body = Txt.SET_SECRET_STORE_WARN_PUT_BODY_FMT.format(putFailure.label, putFailure.reason)
                    )
                }
            }

            SectionHeader(Txt.SET_SECTION_TERMINAL)
            SettingGroup {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = Txt.SET_TERM_TITLE,
                            color = c.textHigh,
                            fontSize = FontSize.body,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = when {
                                termMode == 1 -> Txt.SET_TERM_MODE_INTERNAL
                                termChosen -> Txt.SET_TERM_MODE_SKIPPED
                                else -> Txt.SET_TERM_MODE_UNSET
                            },
                            color = if (termMode == 1) c.textLow else c.warning,
                            fontSize = FontSize.caption
                        )
                    }
                    SmallButton(
                        text = if (termMode == 1) Txt.SET_ACTION_REINSTALL else Txt.SET_ACTION_CONFIG,
                        onClick = {
                            termMode = 0
                            termChosen = false
                            Config.termMode = 0
                            Config.termChosen = false
                            onOpenTerminal()
                        }
                    )
                }
                SettingDivider()
                ToggleRow(
                    title = Txt.SET_STORAGE_TITLE,
                    subtitle = Txt.SET_STORAGE_DESC,
                    checked = storageIsolation,
                    onCheckedChange = { v ->
                        storageRiskSpec = if (v) {
                            RiskConfirmSpec(
                                level = RiskLevel.L4,
                                action = "开启容器存储隔离",
                                consequence = "开启后容器里将看不到 /storage/emulated/0，" +
                                    "所有把宿主路径写死在脚本里的读写都会立刻报 No such file；" +
                                    "依赖共享存储取放文件的脚本在隔离下无法工作。",
                                facts = listOf(
                                    "模式将从「共享存储（可读写）」切换为「仅应用私有工作区」",
                                    "改完需重启终端会话才生效：挂载参数在会话启动时固定，旧会话仍按老模式运行"
                                )
                            )
                        } else {
                            RiskConfirmSpec(
                                level = RiskLevel.L4,
                                action = "关闭容器存储隔离",
                                consequence = "关闭后整个共享存储会以读写方式重新挂回容器，" +
                                    "容器里任何脚本都能改动 /storage/emulated/0 下的文件，" +
                                    "包括照片、下载与其它应用的目录。",
                                facts = listOf(
                                    "模式将从「仅应用私有工作区」切换为「共享存储（可读写）」",
                                    "改完需重启终端会话才生效：挂载参数在会话启动时固定，旧会话仍按老模式运行"
                                )
                            )
                        }
                    }
                )
            }

            SectionHeader(Txt.SET_SECTION_DATA_BACKUP)
            SettingGroup {
                ActionRow(
                    title = Txt.SET_EXPORT_TITLE,
                    desc = Txt.SET_EXPORT_DESC,
                    action = Txt.SET_ACTION_EXPORT,
                    onClick = exportClick
                )
                SettingDivider()
                ActionRow(
                    title = Txt.SET_IMPORT_TITLE,
                    desc = Txt.SET_IMPORT_DESC,
                    action = Txt.SET_ACTION_IMPORT,
                    onClick = importClick
                )
                SettingDivider()
                if (bundleResult != null) {
                    BundleResultRow(result = bundleResult!!, fileName = bundleFileName)
                }
            }

            SectionHeader(Txt.SET_SECTION_APPEARANCE)
            SettingGroup {
                ThemeRow(current = themeMode) { UiPrefs.setThemeMode(it) }
            }

            SectionHeader(Txt.SET_SECTION_ABOUT)
            SettingGroup {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = Txt.SET_ABOUT_VERSION_TITLE,
                            color = c.textHigh,
                            fontSize = FontSize.body,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = String.format(
                                Txt.ABOUT_VERSION_FMT,
                                BuildConfig.VERSION_NAME,
                                BuildConfig.VERSION_CODE
                            ),
                            color = c.textLow,
                            fontSize = FontSize.caption
                        )
                    }
                }
            }

            Spacer(Modifier.height(Spacing.xl))
        }
    }

    val err = configError
    if (showConfigError) {
        BotDialog(
            onDismiss = { showConfigError = false },
            title = Txt.CONFIG_ERROR_DIALOG_TITLE
        ) {
            if (err == null) {
                Text(
                    text = Txt.CONFIG_ERROR_ACK_NONE,
                    color = botColors.textMid,
                    fontSize = FontSize.body
                )
            } else {
                Text(
                    text = Txt.CONFIG_ERROR_SECTION_FMT.format(err.section),
                    color = botColors.textHigh,
                    fontSize = FontSize.body
                )
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = Txt.CONFIG_ERROR_REASON_FMT.format(err.reason),
                    color = botColors.textMid,
                    fontSize = FontSize.small
                )
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = err.rawBackupPath?.let { Txt.CONFIG_ERROR_BACKUP_FMT.format(it) }
                        ?: Txt.CONFIG_ERROR_BACKUP_NONE,
                    color = botColors.textLow,
                    fontSize = FontSize.small
                )
            }
            Spacer(Modifier.height(Spacing.md))
            Text(
                text = Txt.CONFIG_ERROR_NOTICE,
                color = botColors.textMid,
                fontSize = FontSize.small
            )
            Spacer(Modifier.height(Spacing.lg))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                SmallButton(
                    text = if (err?.rawBackupPath == null) Txt.CONFIG_ERROR_EXPORT_NONE
                    else Txt.CONFIG_ERROR_EXPORT,
                    onClick = {
                        val path = err?.rawBackupPath ?: return@SmallButton
                        val f = File(path)
                        if (!f.isFile) return@SmallButton
                        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "application/json"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            putExtra(Intent.EXTRA_SUBJECT, Txt.CONFIG_ERROR_EXPORT_SUBJECT)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        ctx.startActivity(
                            Intent.createChooser(send, Txt.CONFIG_ERROR_EXPORT_CHOOSER)
                        )
                    }
                )
                SmallButton(
                    text = Txt.CONFIG_ERROR_ACK,
                    primary = true,
                    onClick = {
                        val section = err?.section
                        if (section != null) Config.clearLastError(section) else Config.clearLastError()
                        configError = Config.pendingLoadErrors().firstOrNull()
                        configErrorCount++
                        showConfigError = false
                    }
                )
            }
        }
    }

    val spec = storageRiskSpec
    if (spec != null) {
        RiskConfirmSheet(
            spec = spec,
            onConfirm = {
                val next = !storageIsolation
                storageIsolation = next
                Config.storageIsolation = next
                storageRiskSpec = null
            },
            onDismiss = { storageRiskSpec = null }
        )
    }
}

@Composable
private fun ThemeRow(current: ThemeMode, onPick: (ThemeMode) -> Unit) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.md)
    ) {
        Text(
            text = Txt.SET_THEME_TITLE,
            color = c.textHigh,
            fontSize = FontSize.body,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = Txt.SET_THEME_DESC,
            color = c.textLow,
            fontSize = FontSize.caption
        )
        Spacer(Modifier.height(Spacing.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            for (m in ThemeMode.entries) {
                SmallButton(
                    text = m.label,
                    primary = m == current,
                    onClick = { onPick(m) }
                )
            }
        }
    }
}

private val mainHandler = Handler(Looper.getMainLooper())

@Composable
private fun StepRow(
    title: String,
    desc: String,
    value: Int,
    onDec: () -> Unit,
    onInc: () -> Unit
) {
    val c = botColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = c.textHigh,
                fontSize = FontSize.body,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = desc,
                color = c.textLow,
                fontSize = FontSize.caption
            )
        }
        Spacer(Modifier.width(Spacing.sm))
        SmallButton(text = "−", onClick = onDec)
        Text(
            text = value.toString(),
            color = c.textHigh,
            fontSize = FontSize.body,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = Spacing.sm)
        )
        SmallButton(text = "+", onClick = onInc)
    }
}

@Composable
private fun SettingGroup(content: @Composable () -> Unit) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg2, RoundedCornerShape(Radius.lg))
            .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.lg))
    ) {
        content()
    }
}

@Composable
private fun SettingDivider() {
    val c = botColors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.md)
            .height(Sizes.hairline)
            .background(c.line)
    )
}

@Composable
private fun SecretWarning(title: String, body: String) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.md)
            .background(c.dangerGhost, RoundedCornerShape(Radius.md))
            .padding(Spacing.md)
    ) {
        Text(
            text = title,
            color = c.danger,
            fontSize = FontSize.small,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = body,
            color = c.textMid,
            fontSize = FontSize.caption
        )
    }
}

@Composable
private fun ActionRow(
    title: String,
    desc: String,
    action: String,
    onClick: () -> Unit
) {
    val c = botColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = c.textHigh,
                fontSize = FontSize.body,
                fontWeight = FontWeight.Medium
            )
            Text(text = desc, color = c.textLow, fontSize = FontSize.caption)
        }
        Spacer(Modifier.width(Spacing.md))
        SmallButton(text = action, onClick = onClick)
    }
}

@Composable
private fun BundleResultRow(result: ConfigBundle.Result, fileName: String) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.md)
    ) {
        Text(
            text = when {
                !result.ok -> Txt.SET_BUNDLE_FAILED + result.error
                fileName.isEmpty() -> Txt.SET_BUNDLE_IMPORTED
                else -> String.format(Txt.SET_BUNDLE_EXPORTED_FMT, fileName)
            },
            color = if (result.ok) c.success else c.danger,
            fontSize = FontSize.small,
            fontWeight = FontWeight.Medium
        )
        if (result.warnings.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.xs))
            WarningList(result.warnings)
        }
    }
}

@Composable
private fun WarningList(items: List<String>) {
    val c = botColors
    Column(modifier = Modifier.fillMaxWidth()) {
        for (w in items) {
            Text(
                text = "· " + w,
                color = c.textLow,
                fontSize = FontSize.caption
            )
        }
    }
}

private fun readTextFromUri(context: Context, uri: Uri): String {
    val input = context.contentResolver.openInputStream(uri)
        ?: throw IOException(Txt.SET_READ_URI_FAILED)
    return input.use { ins ->
        ins.bufferedReader().readText()
    }
}

private fun todayKey(): String =
    java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
