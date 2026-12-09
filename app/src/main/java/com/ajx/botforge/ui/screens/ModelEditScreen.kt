package com.ajx.botforge.ui.screens

import com.ajx.botforge.ui.text.Txt

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ajx.botforge.ai.ApiPool
import com.ajx.botforge.ai.ModelProbe
import com.ajx.botforge.data.Config
import com.ajx.botforge.ai.ModelCapScanner
import com.ajx.botforge.ui.components.FormField
import com.ajx.botforge.ui.components.BotDialog
import com.ajx.botforge.ui.components.ConfirmDialog
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.PasswordField
import com.ajx.botforge.ui.components.PrimaryButton
import com.ajx.botforge.ui.components.SecondaryButton
import com.ajx.botforge.ui.components.SectionHeader
import com.ajx.botforge.ui.components.StatusBadge
import com.ajx.botforge.ui.components.StatusTone
import com.ajx.botforge.ui.components.TextButton
import com.ajx.botforge.ui.data.BotForgeRepository
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.LineHeight
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val MODEL_TYPES = listOf(
    "openai" to Txt.MODELEDIT_TYPE_OPENAI,
    "anthropic" to "Anthropic",
    "llama" to "llama.cpp"
)

private val THINKING_OPTIONS = listOf(
    "default" to Txt.MODELEDIT_THINKING_DEFAULT,
    "enabled" to Txt.MODELEDIT_THINKING_ON,
    "disabled" to Txt.MODELEDIT_THINKING_OFF
)

private fun probeSignature(m: Config.Model): String =
    listOf(
        m.baseUrl, m.model, m.type, m.timeout.toString(), m.maxTokens.toString(), m.thinking,
        m.temperature, m.topP, m.topK, m.presencePenalty, m.frequencyPenalty,
        m.seed, m.stop, m.anthropicVersion, m.extraHeaders, m.extraBody
    ).joinToString("|")

private fun clockOf(at: Long): String =
    if (at <= 0L) "—" else SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(at))

private fun capLabel(state: String): String = when (state) {
    "ok" -> Txt.MODELEDIT_CAP_OK
    "fail" -> Txt.MODELEDIT_CAP_FAIL
    else -> Txt.MODELEDIT_CAP_UNKNOWN
}

@Composable
fun ModelEditScreen(
    modelId: String,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val c = botColors
    val repo = remember { BotForgeRepository() }
    val scope = rememberCoroutineScope()

    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    var name by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var hasKey by remember { mutableStateOf(false) }
    var model by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("openai") }
    var timeout by remember { mutableStateOf("120") }
    var maxTokens by remember { mutableStateOf("400") }
    var thinking by remember { mutableStateOf("default") }
    var temperature by remember { mutableStateOf("") }
    var topP by remember { mutableStateOf("") }
    var topK by remember { mutableStateOf("") }
    var presencePenalty by remember { mutableStateOf("") }
    var frequencyPenalty by remember { mutableStateOf("") }
    var seed by remember { mutableStateOf("") }
    var stopWords by remember { mutableStateOf("") }
    var anthropicVersion by remember { mutableStateOf("") }
    var extraHeaders by remember { mutableStateOf("") }
    var extraBody by remember { mutableStateOf("") }

    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<ModelProbe.PingResult?>(null) }
    var testedSignature by remember { mutableStateOf("") }
    var caps by remember { mutableStateOf<List<ModelProbe.Capability>>(emptyList()) }
    var visionCap by remember { mutableStateOf("") }
    var toolCap by remember { mutableStateOf("") }
    var testedAt by remember { mutableStateOf(0L) }

    var fetching by remember { mutableStateOf(false) }
    var fetched by remember { mutableStateOf<List<ModelProbe.ModelInfo>>(emptyList()) }
    var fetchMsg by remember { mutableStateOf<String?>(null) }
    var fetchedSignature by remember { mutableStateOf("") }
    var fetchedAt by remember { mutableStateOf(0L) }
    var showPicker by remember { mutableStateOf(false) }

    var clearingKey by remember { mutableStateOf(false) }

    LaunchedEffect(modelId) {
        if (modelId.isNotEmpty()) {
            visionCap = withContext(Dispatchers.IO) { Config.visionCap(modelId) }
            toolCap = withContext(Dispatchers.IO) { Config.toolCap(modelId) }
        }
    }
    var showClearKey by remember { mutableStateOf(false) }

    var pool by remember { mutableStateOf<List<Config.PoolEntry>>(emptyList()) }
    var resetTick by remember { mutableStateOf(0) }

    var apiOpen by remember { mutableStateOf(true) }
    var testOpen by remember { mutableStateOf(false) }
    var protocolOpen by remember { mutableStateOf(false) }
    var paramsOpen by remember { mutableStateOf(false) }
    var samplingOpen by remember { mutableStateOf(false) }
    var thinkingOpen by remember { mutableStateOf(false) }
    var requestOpen by remember { mutableStateOf(false) }
    var poolOpen by remember { mutableStateOf(false) }

    var initialSnapshot by remember { mutableStateOf<String?>(null) }
    var showLeaveConfirm by remember { mutableStateOf(false) }
    var loadFailed by remember { mutableStateOf(false) }

    val isNew = modelId.isEmpty()

    fun snapshotOf(): String {
        val poolPart = pool.joinToString(";") {
            it.id + "," + it.apiKey + "," + it.baseUrl + "," + it.model + "," + it.note
        }
        return listOf(
            name,
            baseUrl,
            apiKey,
            model,
            type,
            timeout,
            maxTokens,
            thinking,
            temperature,
            topP,
            topK,
            presencePenalty,
            frequencyPenalty,
            seed,
            stopWords,
            anthropicVersion,
            extraHeaders,
            extraBody,
            poolPart
        ).joinToString("|")
    }

    val dirty = initialSnapshot != null && initialSnapshot != snapshotOf()

    fun tryLeave() {
        if (saving) return
        if (dirty) showLeaveConfirm = true else onBack()
    }

    BackHandler(enabled = dirty || saving) { tryLeave() }

    LaunchedEffect(modelId) {
        if (modelId.isNotEmpty()) {
            try {
                val m = repo.findModel(modelId)
                if (m == null) {
                    error = Txt.MODELEDIT_NOT_FOUND
                    loadFailed = true
                } else {
                    name = m.name
                    baseUrl = m.baseUrl
                    hasKey = m.apiKey.isNotEmpty()
                    apiKey = ""
                    model = m.model
                    type = m.type
                    timeout = m.timeout.toString()
                    maxTokens = m.maxTokens.toString()
                    thinking = m.thinking
                    temperature = m.temperature
                    topP = m.topP
                    topK = m.topK
                    presencePenalty = m.presencePenalty
                    frequencyPenalty = m.frequencyPenalty
                    seed = m.seed
                    stopWords = m.stop
                    anthropicVersion = m.anthropicVersion
                    extraHeaders = m.extraHeaders
                    extraBody = m.extraBody
                    pool = m.pool
                }
            } catch (e: Exception) {
                error = e.message ?: Txt.READ_FAILED
                loadFailed = true
            }
        }
        initialSnapshot = snapshotOf()
    }

    val modelNameKnown: Boolean? = remember(fetched, model) {
        if (fetched.isEmpty()) null else fetched.any { it.id == model.trim() }
    }
    val modelNameBad = modelNameKnown == false && model.isNotBlank()

    val canSave = name.isNotBlank() && baseUrl.isNotBlank() && model.isNotBlank() &&
        !saving && !loadFailed && !modelNameBad

    fun draftModel(): Config.Model = Config.Model(
        id = if (modelId.isNotEmpty()) modelId else "draft",
        name = name.ifBlank { Txt.DASH_UNTITLED },
        baseUrl = baseUrl.trim().trimEnd('/'),
        apiKey = if (apiKey.isNotEmpty()) apiKey.trim() else "",
        model = model.trim(),
        type = type,
        timeout = (timeout.toIntOrNull() ?: 120).coerceIn(5, 600),
        maxTokens = (maxTokens.toIntOrNull() ?: 400).coerceIn(32, 32000),
        pool = pool,
        thinking = thinking,
        temperature = temperature.trim(),
        topP = topP.trim(),
        topK = topK.trim(),
        presencePenalty = presencePenalty.trim(),
        frequencyPenalty = frequencyPenalty.trim(),
        seed = seed.trim(),
        stop = stopWords.trim(),
        anthropicVersion = anthropicVersion.trim(),
        extraHeaders = extraHeaders.trim(),
        extraBody = extraBody.trim()
    )

    val sig = probeSignature(draftModel())
    val testStale = testResult != null && testedSignature.isNotEmpty() && testedSignature != sig
    val fetchStale = fetchedSignature.isNotEmpty() && fetchedSignature != sig

    fun doTest() {
        if (testing) return
        testing = true
        testResult = null
        caps = emptyList()
        testedSignature = ""
        testedAt = 0L
        val draft = draftModel()
        val testedSig = probeSignature(draft)
        scope.launch {
            try {
                val effective = if (draft.apiKey.isEmpty()) {
                    withContext(Dispatchers.IO) {
                        if (modelId.isNotEmpty()) repo.findModel(modelId)?.apiKey.orEmpty() else ""
                    }
                } else draft.apiKey
                val probeModel = draft.copy(apiKey = effective)
                val r = withContext(Dispatchers.IO) { ModelProbe.ping(probeModel) }
                val c = withContext(Dispatchers.IO) { ModelProbe.capabilities(probeModel) }
                testResult = r
                caps = c
                visionCap = withContext(Dispatchers.IO) { Config.visionCap(modelId) }
                toolCap = withContext(Dispatchers.IO) { Config.toolCap(modelId) }
                testedSignature = testedSig
                testedAt = System.currentTimeMillis()
            } catch (e: Exception) {
                testResult = ModelProbe.PingResult(
                    ok = false,
                    latencyMs = 0L,
                    message = "异常：" + (e.message ?: e.javaClass.simpleName)
                )
                testedSignature = testedSig
                testedAt = System.currentTimeMillis()
            } finally {
                testing = false
            }
        }
    }

    fun doFetch() {
        if (fetching) return
        fetching = true
        fetchMsg = null
        fetched = emptyList()
        showPicker = false
        fetchedSignature = ""
        fetchedAt = 0L
        val draft = draftModel()
        val fetchSig = probeSignature(draft)
        scope.launch {
            try {
                val effective = if (draft.apiKey.isEmpty()) {
                    withContext(Dispatchers.IO) {
                        if (modelId.isNotEmpty()) repo.findModel(modelId)?.apiKey.orEmpty() else ""
                    }
                } else draft.apiKey
                val r = withContext(Dispatchers.IO) {
                    ModelProbe.listModels(draft.copy(apiKey = effective))
                }
                fetched = r.models
                fetchMsg = r.message
                showPicker = r.ok && r.models.isNotEmpty()
                fetchedSignature = fetchSig
                fetchedAt = System.currentTimeMillis()
            } catch (e: Exception) {
                fetchMsg = "请求失败：" + (e.message ?: e.javaClass.simpleName)
                fetchedSignature = fetchSig
                fetchedAt = System.currentTimeMillis()
            } finally {
                fetching = false
            }
        }
    }

    fun doClearKey() {
        if (modelId.isEmpty()) return
        if (clearingKey) return
        clearingKey = true
        showClearKey = false
        error = null
        scope.launch {
            try {
                val saved = withContext(Dispatchers.IO) { repo.findModel(modelId) }
                if (saved == null) {
                    error = Txt.MODELEDIT_NOT_FOUND
                } else {
                    withContext(Dispatchers.IO) { repo.saveModel(saved.copy(apiKey = "")) }
                    hasKey = false
                    apiKey = ""
                    testResult = null
                    testedSignature = ""
                    testedAt = 0L
                }
            } catch (e: Exception) {
                error = e.message ?: Txt.MODELEDIT_KEY_CLEAR_FAILED
            } finally {
                clearingKey = false
            }
        }
    }

    fun doSave() {
        if (!canSave) return
        saving = true
        error = null
        scope.launch {
            try {
                val id = if (modelId.isNotEmpty()) modelId else repo.newId("model")
                val old = if (modelId.isNotEmpty()) repo.findModel(modelId) else null
                val finalKey = if (apiKey.isNotEmpty()) apiKey.trim() else old?.apiKey.orEmpty()
                repo.saveModel(
                    Config.Model(
                        id = id,
                        name = name.trim(),
                        baseUrl = baseUrl.trim().trimEnd('/'),
                        apiKey = finalKey,
                        model = model.trim(),
                        type = type,
                        timeout = (timeout.toIntOrNull() ?: 120).coerceIn(5, 600),
                        maxTokens = (maxTokens.toIntOrNull() ?: 400).coerceIn(32, 32000),
                        pool = pool,
                        thinking = thinking,
                        temperature = temperature.trim(),
                        topP = topP.trim(),
                        topK = topK.trim(),
                        presencePenalty = presencePenalty.trim(),
                        frequencyPenalty = frequencyPenalty.trim(),
                        seed = seed.trim(),
                        stop = stopWords.trim(),
                        anthropicVersion = anthropicVersion.trim(),
                        extraHeaders = extraHeaders.trim(),
                        extraBody = extraBody.trim()
                    )
                )
                saving = false
                initialSnapshot = snapshotOf()
                // 参数可能改了，旧结论作废，重新探测。
                Config.setVisionCap(id, "")
                Config.setToolCap(id, "")
                Config.loadModels().firstOrNull { it.id == id }?.let { ModelCapScanner.scan(it, force = true) }
                onSaved()
            } catch (e: Exception) {
                saving = false
                error = e.message ?: Txt.SAVE_FAILED
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(c.bg1)) {
        PageTopBar(
            title = if (isNew) Txt.MODEL_ADD else Txt.MODEL_EDIT,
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

            GroupCard(
                title = Txt.MODELEDIT_SECTION_API,
                open = apiOpen,
                onToggle = { apiOpen = !apiOpen }
            ) {
                    FormField(
                        label = Txt.MODELEDIT_NAME_LABEL,
                        value = name,
                        onValueChange = { name = it },
                        placeholder = Txt.MODEL_NAME_PLACEHOLDER
                    )
                    Spacer(Modifier.height(Spacing.md))
                    FormField(
                        label = Txt.MODEL_BASEURL_LABEL,
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        placeholder = "http://127.0.0.1:7863/v1",
                        keyboardType = KeyboardType.Uri,
                        helper = Txt.FIELD_BASEURL_HELP
                    )
                    Spacer(Modifier.height(Spacing.md))
                    PasswordField(
                        label = Txt.MODEL_APIKEY_LABEL,
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        placeholder = if (hasKey) Txt.MODEL_KEY_KEEP else Txt.NOT_SET,
                        helper = Txt.MODELEDIT_APIKEY_HELP
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusBadge(
                            text = if (hasKey) Txt.MODEL_KEY_SAVED else Txt.MODEL_KEY_MISSING,
                            tone = if (hasKey) StatusTone.Success else StatusTone.Warning
                        )
                        if (hasKey) {
                            Spacer(Modifier.width(Spacing.sm))
                            TextButton(
                                text = if (clearingKey) Txt.LOADING else Txt.MODELEDIT_KEY_CLEAR,
                                color = c.danger,
                                enabled = !clearingKey,
                                onClick = { if (!clearingKey) showClearKey = true }
                            )
                        }
                    }
                    if (hasKey) {
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            text = Txt.MODEL_KEY_KEEP,
                            color = c.textLow,
                            fontSize = FontSize.caption
                        )
                    }
                    Spacer(Modifier.height(Spacing.md))
                    FormField(
                        label = Txt.MODELEDIT_MODEL_LABEL,
                        value = model,
                        onValueChange = { model = it },
                        placeholder = "deepseek-flash",
                        helper = Txt.FIELD_MODEL_HELP
                    )
                    if (modelNameBad) {
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            text = String.format(
                                Locale.US,
                                Txt.MODEL_NAME_UNKNOWN_FMT,
                                model.trim(),
                                fetched.joinToString("、") { it.id }
                            ),
                            color = c.danger,
                            fontSize = FontSize.caption,
                            lineHeight = LineHeight.normal
                        )
                    } else if (modelNameKnown == true && model.isNotBlank()) {
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            text = Txt.MODEL_NAME_CHECKED,
                            color = c.success,
                            fontSize = FontSize.caption
                        )
                    } else if (modelNameKnown == null && model.any { it.isUpperCase() }) {
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            text = Txt.MODEL_NAME_SKIPPED,
                            color = c.textLow,
                            fontSize = FontSize.caption,
                            lineHeight = LineHeight.normal
                        )
                    }
                    Spacer(Modifier.height(Spacing.sm))
                    TextButton(
                        text = if (fetching) Txt.MP_FETCHING else Txt.MP_FETCH_BTN,
                        onClick = { if (!fetching) doFetch() },
                        color = c.brand
                    )
                    if (fetchMsg != null) {
                        Spacer(Modifier.height(Spacing.xs))
                        StatusBadge(
                            text = fetchMsg!!,
                            tone = if (fetched.isEmpty()) StatusTone.Warning else StatusTone.Success
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            text = String.format(Locale.US, Txt.MODELEDIT_FETCHED_AT_FMT, clockOf(fetchedAt)),
                            color = c.textLow,
                            fontSize = FontSize.caption
                        )
                        if (fetchStale) {
                            Spacer(Modifier.height(Spacing.xxs))
                            Text(
                                text = Txt.MODELEDIT_FETCH_STALE,
                                color = c.warning,
                                fontSize = FontSize.caption,
                                lineHeight = LineHeight.normal
                            )
                        }
                    }
                    if (showPicker && fetched.isNotEmpty()) {
                        Spacer(Modifier.height(Spacing.sm))
                        Text(
                            text = Txt.MP_PICK_HINT_ID,
                            color = c.textLow,
                            fontSize = FontSize.caption
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        for (info in fetched) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        model = info.id
                                        showPicker = false
                                    }
                                    .padding(vertical = Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = info.id,
                                    color = if (info.id == model) c.brand else c.textHigh,
                                    fontSize = FontSize.caption,
                                    fontWeight = if (info.id == model) FontWeight.Medium else FontWeight.Normal,
                                    modifier = Modifier.weight(1f)
                                )
                                if (info.display != info.id) {
                                    Text(
                                        text = info.display,
                                        color = c.textLow,
                                        fontSize = FontSize.caption
                                    )
                                }
                            }
                        }
                    }

            }
            Spacer(Modifier.height(Spacing.md))
            GroupCard(
                title = Txt.MODELEDIT_SECTION_TEST,
                open = testOpen,
                onToggle = { testOpen = !testOpen }
            ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            text = if (testing) Txt.MP_TESTING else Txt.MP_TEST_BTN,
                            onClick = { if (!testing) doTest() },
                            color = c.brand
                        )
                        Spacer(Modifier.width(Spacing.sm))
                        testResult?.let { r ->
                            StatusBadge(
                                text = r.message,
                                tone = when {
                                    testStale -> StatusTone.Neutral
                                    r.ok -> StatusTone.Success
                                    else -> StatusTone.Danger
                                }
                            )
                        }
                    }
                    if (testResult != null) {
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            text = String.format(
                                Locale.US,
                                Txt.MODELEDIT_TESTED_AT_FMT,
                                clockOf(testedAt),
                                testedSignature
                            ),
                            color = c.textLow,
                            fontSize = FontSize.caption
                        )
                        if (testStale) {
                            Spacer(Modifier.height(Spacing.xxs))
                            Text(
                                text = Txt.MODELEDIT_TEST_STALE,
                                color = c.warning,
                                fontSize = FontSize.caption,
                                lineHeight = LineHeight.normal
                            )
                        }
                    }
                    if (!testStale && caps.isNotEmpty()) {
                        Spacer(Modifier.height(Spacing.sm))
                        caps.forEach { cap ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = cap.name,
                                    color = c.textHigh,
                                    fontSize = FontSize.caption,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusBadge(
                                    text = capLabel(cap.state),
                                    tone = when (cap.state) {
                                        "ok" -> StatusTone.Success
                                        "fail" -> StatusTone.Danger
                                        else -> StatusTone.Neutral
                                    }
                                )
                            }
                            if (cap.detail.isNotBlank() && cap.state != "ok") {
                                Text(
                                    text = cap.detail,
                                    color = c.textLow,
                                    fontSize = FontSize.caption,
                                    lineHeight = LineHeight.normal
                                )
                            }
                            Spacer(Modifier.height(Spacing.xxs))
                        }
                        Text(
                            text = Txt.MODELEDIT_CAP_HINT,
                            color = c.textLow,
                            fontSize = FontSize.caption,
                            lineHeight = LineHeight.normal
                        )
                    }

                        if (visionCap.isNotEmpty() || toolCap.isNotEmpty()) {
                            Spacer(Modifier.height(Spacing.sm))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = Txt.MODELEDIT_VISION_LEARNED,
                                    color = c.textHigh,
                                    fontSize = FontSize.caption,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusBadge(
                                    text = if (visionCap == "ok") Txt.MODELEDIT_VISION_YES
                                    else Txt.MODELEDIT_VISION_NO,
                                    tone = if (visionCap == "ok") StatusTone.Success
                                    else StatusTone.Warning
                                )
                            }
                            if (toolCap.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = Txt.MODELEDIT_TOOL_CAP,
                                        color = c.textHigh,
                                        fontSize = FontSize.caption,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatusBadge(
                                        text = if (toolCap == "ok") Txt.MODELEDIT_VISION_YES
                                        else Txt.MODELEDIT_VISION_NO,
                                        tone = if (toolCap == "ok") StatusTone.Success
                                        else StatusTone.Warning
                                    )
                                }
                            }
                            TextButton(
                                text = Txt.MODELEDIT_VISION_RESET,
                                color = c.brand,
                                onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            Config.setVisionCap(modelId, "")
                                            Config.setToolCap(modelId, "")
                                        }
                                        visionCap = ""
                                        toolCap = ""
                                        Config.loadModels().firstOrNull { it.id == modelId }?.let {
                                            ModelCapScanner.scan(it, force = true)
                                        }
                                    }
                                }
                            )
                        }
                        Text(
                            text = Txt.MODELEDIT_ADVANCED_HINT,
                            color = c.textLow,
                            fontSize = FontSize.caption
                        )
            }
            Spacer(Modifier.height(Spacing.md))
            GroupCard(
                title = Txt.MODELEDIT_SECTION_PROTOCOL,
                open = protocolOpen,
                onToggle = { protocolOpen = !protocolOpen }
            ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            for ((value, label) in MODEL_TYPES) {
                                TypeChip(
                                    label = label,
                                    selected = type == value,
                                    modifier = Modifier.weight(1f),
                                    onClick = { type = value }
                                )
                            }
                        }
                        if (type == "anthropic") {
                            Spacer(Modifier.height(Spacing.sm))
                            StatusBadge(
                                text = Txt.MODELEDIT_ANTHROPIC_NO_TOOL,
                                tone = StatusTone.Warning
                            )
                            Spacer(Modifier.height(Spacing.xs))
                            Text(
                                text = Txt.MODELEDIT_ANTHROPIC_TOOL_OFF,
                                color = c.textLow,
                                fontSize = FontSize.caption
                            )
                        }
            }
            Spacer(Modifier.height(Spacing.md))
            GroupCard(
                title = Txt.MODELEDIT_SECTION_PARAMS,
                open = paramsOpen,
                onToggle = { paramsOpen = !paramsOpen }
            ) {
                        FormField(
                            label = Txt.MODELEDIT_TIMEOUT_LABEL,
                            value = timeout,
                            onValueChange = { timeout = it.filter { c -> c.isDigit() } },
                            placeholder = "120",
                            keyboardType = KeyboardType.Number
                        )
                        Spacer(Modifier.height(Spacing.md))
                        FormField(
                            label = "maxTokens",
                            value = maxTokens,
                            onValueChange = { maxTokens = it.filter { c -> c.isDigit() } },
                            placeholder = "400",
                            keyboardType = KeyboardType.Number
                        )
            }
            Spacer(Modifier.height(Spacing.md))
            GroupCard(
                title = Txt.MODELEDIT_SECTION_SAMPLING,
                open = samplingOpen,
                onToggle = { samplingOpen = !samplingOpen }
            ) {
                        Text(
                            text = Txt.MODELEDIT_SAMPLING_HINT,
                            color = c.textLow,
                            fontSize = FontSize.caption,
                            lineHeight = LineHeight.normal
                        )
                        Spacer(Modifier.height(Spacing.md))
                        FormField(
                            label = Txt.MODELEDIT_SAMPLING_TEMPERATURE,
                            value = temperature,
                            onValueChange = { temperature = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            placeholder = Txt.MODELEDIT_SAMPLING_TEMPERATURE_PH,
                            helper = Txt.MODELEDIT_SAMPLING_TEMPERATURE_HELP,
                            keyboardType = KeyboardType.Decimal
                        )
                        Spacer(Modifier.height(Spacing.md))
                        FormField(
                            label = Txt.MODELEDIT_SAMPLING_TOP_P,
                            value = topP,
                            onValueChange = { topP = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            placeholder = Txt.MODELEDIT_SAMPLING_TEMPERATURE_PH,
                            helper = Txt.MODELEDIT_SAMPLING_TOP_P_HELP,
                            keyboardType = KeyboardType.Decimal
                        )
                        Spacer(Modifier.height(Spacing.md))
                        FormField(
                            label = Txt.MODELEDIT_SAMPLING_TOP_K,
                            value = topK,
                            onValueChange = { topK = it.filter { ch -> ch.isDigit() } },
                            placeholder = Txt.MODELEDIT_SAMPLING_TEMPERATURE_PH,
                            helper = Txt.MODELEDIT_SAMPLING_TOP_K_HELP,
                            keyboardType = KeyboardType.Number
                        )
                        Spacer(Modifier.height(Spacing.md))
                        FormField(
                            label = Txt.MODELEDIT_SAMPLING_PRESENCE,
                            value = presencePenalty,
                            onValueChange = {
                                presencePenalty = it.filter { ch -> ch.isDigit() || ch == '.' || ch == '-' }
                            },
                            placeholder = Txt.MODELEDIT_SAMPLING_TEMPERATURE_PH,
                            helper = Txt.MODELEDIT_SAMPLING_PRESENCE_HELP,
                            keyboardType = KeyboardType.Decimal
                        )
                        Spacer(Modifier.height(Spacing.md))
                        FormField(
                            label = Txt.MODELEDIT_SAMPLING_FREQUENCY,
                            value = frequencyPenalty,
                            onValueChange = {
                                frequencyPenalty = it.filter { ch -> ch.isDigit() || ch == '.' || ch == '-' }
                            },
                            placeholder = Txt.MODELEDIT_SAMPLING_TEMPERATURE_PH,
                            helper = Txt.MODELEDIT_SAMPLING_FREQUENCY_HELP,
                            keyboardType = KeyboardType.Decimal
                        )
                        Spacer(Modifier.height(Spacing.md))
                        FormField(
                            label = Txt.MODELEDIT_SAMPLING_SEED,
                            value = seed,
                            onValueChange = { seed = it.filter { ch -> ch.isDigit() } },
                            placeholder = Txt.MODELEDIT_SAMPLING_TEMPERATURE_PH,
                            helper = Txt.MODELEDIT_SAMPLING_SEED_HELP,
                            keyboardType = KeyboardType.Number
                        )
                        Spacer(Modifier.height(Spacing.md))
                        FormField(
                            label = Txt.MODELEDIT_SAMPLING_STOP,
                            value = stopWords,
                            onValueChange = { stopWords = it },
                            placeholder = Txt.MODELEDIT_SAMPLING_STOP_PH,
                            helper = Txt.MODELEDIT_SAMPLING_STOP_HELP,
                            singleLine = false
                        )
            }
            Spacer(Modifier.height(Spacing.md))
            GroupCard(
                title = Txt.MODELEDIT_THINKING_LABEL,
                open = thinkingOpen,
                onToggle = { thinkingOpen = !thinkingOpen }
            ) {
                        Text(
                            text = Txt.MODELEDIT_THINKING_LABEL,
                            color = c.textHigh,
                            fontSize = FontSize.body
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            text = Txt.MODELEDIT_THINKING_HINT,
                            color = c.textLow,
                            fontSize = FontSize.caption,
                            lineHeight = LineHeight.normal
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            for ((value, label) in THINKING_OPTIONS) {
                                TypeChip(
                                    label = label,
                                    selected = thinking == value,
                                    modifier = Modifier.weight(1f),
                                    onClick = { thinking = value }
                                )
                            }
                        }
                        if (type == "anthropic") {
                            Spacer(Modifier.height(Spacing.md))
                            FormField(
                                label = Txt.MODELEDIT_ANTHROPIC_VERSION_LABEL,
                                value = anthropicVersion,
                                onValueChange = { anthropicVersion = it.trim() },
                                placeholder = "2023-06-01",
                                helper = Txt.MODELEDIT_ANTHROPIC_VERSION_HELP
                            )
                        }
            }
            Spacer(Modifier.height(Spacing.md))
            GroupCard(
                title = Txt.MODELEDIT_SECTION_REQUEST,
                open = requestOpen,
                onToggle = { requestOpen = !requestOpen }
            ) {
                        FormField(
                            label = Txt.MODELEDIT_HEADERS_LABEL,
                            value = extraHeaders,
                            onValueChange = { extraHeaders = it },
                            placeholder = Txt.MODELEDIT_HEADERS_PH,
                            helper = Txt.MODELEDIT_HEADERS_HELP,
                            singleLine = false
                        )
                        Spacer(Modifier.height(Spacing.md))
                        FormField(
                            label = Txt.MODELEDIT_BODY_LABEL,
                            value = extraBody,
                            onValueChange = { extraBody = it },
                            placeholder = Txt.MODELEDIT_BODY_PH,
                            helper = Txt.MODELEDIT_BODY_HELP,
                            singleLine = false
                        )
            }
            Spacer(Modifier.height(Spacing.md))
            GroupCard(
                title = Txt.MP_SECTION_POOL,
                open = poolOpen,
                onToggle = { poolOpen = !poolOpen }
            ) {
                        Text(
                            text = Txt.MP_POOL_HINT,
                            color = c.textLow,
                            fontSize = FontSize.caption
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        TextButton(
                            text = Txt.MP_POOL_RESET,
                            color = c.brand,
                            onClick = {
                                ApiPool.reset(if (modelId.isNotEmpty()) modelId else "draft")
                                resetTick++
                            }
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(c.bg2, RoundedCornerShape(Radius.sm))
                                .padding(Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = Txt.MP_POOL_MAIN,
                                color = c.textHigh,
                                fontSize = FontSize.caption,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = model.ifBlank { "—" },
                                color = c.textLow,
                                fontSize = FontSize.caption
                            )
                        }
                        Spacer(Modifier.height(Spacing.sm))
                        if (pool.isEmpty()) {
                            Text(
                                text = Txt.MP_POOL_EMPTY,
                                color = c.textLow,
                                fontSize = FontSize.caption
                            )
                        }
                        for ((index, entry) in pool.withIndex()) {
                            val eid = entry.id
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = Spacing.sm)
                                    .background(c.bg2, RoundedCornerShape(Radius.sm))
                                    .padding(Spacing.sm)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "#${index + 1}  " + (entry.note.ifBlank { Txt.MP_POOL_ADD }),
                                        color = c.textHigh,
                                        fontSize = FontSize.caption,
                                        modifier = Modifier.weight(1f)
                                    )
                                    val fails = ApiPool.failCount(
                                        if (modelId.isNotEmpty()) modelId else "draft", eid
                                    ) + resetTick * 0
                                    StatusBadge(
                                        text = if (fails == 0) Txt.MP_POOL_HEALTHY else "${Txt.MP_POOL_FAILS} $fails",
                                        tone = if (fails == 0) StatusTone.Success else StatusTone.Warning
                                    )
                                    Spacer(Modifier.width(Spacing.sm))
                                    TextButton(
                                        text = Txt.MP_POOL_DEL,
                                        color = c.danger,
                                        onClick = { pool = pool.filterNot { it.id == eid } }
                                    )
                                }
                                Spacer(Modifier.height(Spacing.xs))
                                PoolField(
                                    label = Txt.MP_POOL_KEY,
                                    value = entry.apiKey,
                                    placeholder = Txt.MP_POOL_INHERIT,
                                    onChange = { v ->
                                        pool = pool.map { if (it.id == eid) it.copy(apiKey = v) else it }
                                    }
                                )
                                Spacer(Modifier.height(Spacing.xs))
                                PoolField(
                                    label = Txt.MP_POOL_BASEURL,
                                    value = entry.baseUrl,
                                    placeholder = Txt.MP_POOL_INHERIT,
                                    onChange = { v ->
                                        pool = pool.map { if (it.id == eid) it.copy(baseUrl = v) else it }
                                    }
                                )
                                Spacer(Modifier.height(Spacing.xs))
                                PoolField(
                                    label = Txt.MP_POOL_MODEL,
                                    value = entry.model,
                                    placeholder = Txt.MP_POOL_INHERIT,
                                    onChange = { v ->
                                        pool = pool.map { if (it.id == eid) it.copy(model = v) else it }
                                    }
                                )
                                Spacer(Modifier.height(Spacing.xs))
                                PoolField(
                                    label = Txt.MP_POOL_NOTE,
                                    value = entry.note,
                                    placeholder = Txt.MP_POOL_INHERIT,
                                    onChange = { v ->
                                        pool = pool.map { if (it.id == eid) it.copy(note = v) else it }
                                    }
                                )
                            }
                        }
                        TextButton(
                            text = Txt.MP_POOL_ADD,
                            color = c.brand,
                            onClick = {
                                pool = pool + Config.PoolEntry(
                                    id = "p" + System.currentTimeMillis().toString().takeLast(6)
                                )
                            }
                        )
            }


            Spacer(Modifier.height(Spacing.xl))
            PrimaryButton(
                text = if (isNew) Txt.MODEL_ADD else Txt.BOT_SAVE,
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

    if (showClearKey) {
        BotDialog(onDismiss = { showClearKey = false }) {
            Text(
                text = Txt.MODELEDIT_KEY_CLEAR_TITLE,
                color = c.textHigh,
                fontSize = FontSize.title,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = Txt.MODELEDIT_KEY_CLEAR_BODY,
                color = c.textMid,
                fontSize = FontSize.small,
                lineHeight = LineHeight.normal
            )
            Spacer(Modifier.height(Spacing.lg))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                SecondaryButton(
                    text = Txt.CANCEL,
                    modifier = Modifier.weight(1f),
                    onClick = { showClearKey = false }
                )
                PrimaryButton(
                    text = Txt.MODELEDIT_KEY_CLEAR,
                    modifier = Modifier.weight(1f),
                    enabled = !clearingKey,
                    loading = clearingKey,
                    onClick = { doClearKey() }
                )
            }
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
}

@Composable
private fun GroupCard(
    title: String,
    open: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg2, RoundedCornerShape(Radius.lg))
            .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.lg))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .semantics {
                    stateDescription = if (open) {
                        Txt.MODELEDIT_ADVANCED_STATE_EXPANDED
                    } else {
                        Txt.MODELEDIT_ADVANCED_STATE_COLLAPSED
                    }
                }
                .padding(horizontal = Spacing.md, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = c.textHigh,
                fontSize = FontSize.body,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = c.textMid,
                modifier = Modifier.size(Sizes.icon)
            )
        }
        if (open) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Sizes.hairline)
                    .background(c.line)
            )
            Column(
                modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.md)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun TypeChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val c = botColors
    Column(
        modifier = modifier
            .background(
                if (selected) c.brand.copy(alpha = 0.15f) else c.bg2,
                RoundedCornerShape(Radius.sm)
            )
            .border(
                Sizes.hairline,
                if (selected) c.brand else c.line,
                RoundedCornerShape(Radius.sm)
            )
            .clickable(onClick = onClick)
            .padding(vertical = Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            color = if (selected) c.brand else c.textLow,
            fontSize = FontSize.caption,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
        )
    }
}

@Composable
private fun PoolField(
    label: String,
    value: String,
    placeholder: String,
    onChange: (String) -> Unit
) {
    val c = botColors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            color = c.textMid,
            fontSize = FontSize.caption,
            modifier = Modifier.width(72.dp)
        )
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = c.textHigh, fontSize = FontSize.caption),
            cursorBrush = SolidColor(c.brand),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.bg1, RoundedCornerShape(Radius.xs))
                        .padding(horizontal = Spacing.sm, vertical = Spacing.xs)
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            color = c.textLow,
                            fontSize = FontSize.caption
                        )
                    }
                    inner()
                }
            }
        )
    }
}

@Composable
private fun AdvancedHeader(
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val c = botColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .semantics {
                stateDescription = if (expanded) {
                    Txt.MODELEDIT_ADVANCED_STATE_EXPANDED
                } else {
                    Txt.MODELEDIT_ADVANCED_STATE_COLLAPSED
                }
            }
            .padding(vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = Txt.MODELEDIT_ADVANCED_TITLE,
            color = c.textHigh,
            fontSize = FontSize.caption,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = if (expanded) Txt.MODELEDIT_ADVANCED_ACTION_COLLAPSE else Txt.MODELEDIT_ADVANCED_ACTION_EXPAND,
            color = c.brand,
            fontSize = FontSize.caption
        )
        Spacer(Modifier.width(Spacing.xs))
        Icon(
            imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            contentDescription = null,
            tint = c.brand,
            modifier = Modifier.size(Sizes.icon)
        )
    }
}
