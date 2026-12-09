package com.ajx.botforge.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ajx.botforge.ai.tool.PackageToolBridge
import com.ajx.botforge.plugin.BfpackImporter
import com.ajx.botforge.plugin.PluginRegistry
import com.ajx.botforge.pkg.PackageManifestReader
import com.ajx.botforge.pkg.ReadResult
import com.ajx.botforge.ui.components.AppCard
import com.ajx.botforge.ui.components.BotDialog
import com.ajx.botforge.ui.components.EmptyState
import com.ajx.botforge.ui.components.InfoRow
import com.ajx.botforge.ui.components.LoadingState
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.SmallButton
import com.ajx.botforge.ui.components.SnackBar
import com.ajx.botforge.ui.components.StatusBadge
import com.ajx.botforge.ui.components.StatusTone
import com.ajx.botforge.ui.text.Txt
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.LineHeight
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val MARKET_RAW_BASE =
    "https://raw.githubusercontent.com/a2006-dev/BotForge-Plugins/main/"

/** 镜像源，按顺序回退：raw 被墙时自动换下一个。 */
private val MARKET_MIRROR_BASES = listOf(
    "https://cdn.jsdelivr.net/gh/a2006-dev/BotForge-Plugins@main/",
    "https://raw.gitmirror.com/a2006-dev/BotForge-Plugins/main/",
    "https://gh-proxy.com/" + MARKET_RAW_BASE,
    "https://ghproxy.net/" + MARKET_RAW_BASE
)

/** 本次实际可用的源，用于把索引里的 raw 地址换到同一个源上。 */
@Volatile private var marketBase = MARKET_RAW_BASE

private const val MARKET_INDEX_API = 1

private const val MARKET_TIMEOUT_MS = 8000

data class MarketPackage(
    val id: String,
    val name: String,
    val version: String,
    val author: String,
    val description: String,
    val homepage: String,
    val download: String,
    val sizeBytes: Long,
    val sha256: String,
    val tags: List<String>,
    val permissions: List<String>
)

private data class MarketIndex(val api: Int, val packages: List<MarketPackage>)

private data class MarketStaged(
    val pack: File,
    val pkg: MarketPackage,
    val preview: BfpackImporter.Preview
)

@Composable
fun PluginMarketScreen(onBack: () -> Unit = {}) {
    val c = botColors
    val scope = rememberCoroutineScope()

    var loading by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var apiWarning by remember { mutableStateOf<String?>(null) }
    var packages by remember { mutableStateOf(emptyList<MarketPackage>()) }
    var installed by remember { mutableStateOf(mapOf<String, String>()) }
    var reloadTick by remember { mutableIntStateOf(0) }
    var installingId by remember { mutableStateOf<String?>(null) }
    var staged by remember { mutableStateOf<MarketStaged?>(null) }
    var notice by remember { mutableStateOf<Pair<String, StatusTone>?>(null) }

    LaunchedEffect(reloadTick) {
        loading = true
        errorText = null
        apiWarning = null

        var fetchError: String? = null
        val raw = withContext(Dispatchers.IO) {
            try {
                fetchMarketIndex()
            } catch (e: Exception) {
                fetchError = reasonOf(e)
                null
            }
        }

        if (raw == null) {
            packages = emptyList()
            installed = emptyMap()
            errorText = String.format(Locale.US, Txt.MARKET_FETCH_FAILED, fetchError ?: "未知原因")
        } else {
            var parseError: String? = null
            val index = withContext(Dispatchers.IO) {
                try {
                    parseMarketIndex(raw)
                } catch (e: Exception) {
                    parseError = reasonOf(e)
                    null
                }
            }
            if (index == null) {
                packages = emptyList()
                installed = emptyMap()
                errorText = String.format(Locale.US, Txt.MARKET_PARSE_FAILED, parseError ?: "未知原因")
            } else {
                packages = index.packages
                if (index.api > MARKET_INDEX_API) {
                    apiWarning = Txt.MARKET_WARN_PREFIX + "索引版本高于客户端，部分字段可能无法识别（api " +
                        index.api + " > " + MARKET_INDEX_API + "）"
                }
                installed = withContext(Dispatchers.IO) { installedVersions(index.packages) }
            }
        }
        loading = false
    }

    fun startInstall(pkg: MarketPackage) {
        if (installingId != null) return
        scope.launch {
            installingId = pkg.id
            notice = null
            var shaMismatch = false
            var reason: String? = null

            val pack: File? = withContext(Dispatchers.IO) {
                try {
                    val root = PluginRegistry.rootDir() ?: throw IOException("插件目录不可用")
                    if (pkg.download.isBlank()) throw IOException("市场索引没有给出下载地址")
                    val target = File(root, "market_" + pkg.id + ".bfpack")
                    try {
                        downloadTo(pkg.download, target)
                        if (pkg.sha256.isNotBlank()) {
                            val actual = sha256Hex(target)
                            if (actual != pkg.sha256.lowercase()) {
                                shaMismatch = true
                                throw IOException("期望 " + pkg.sha256.lowercase() + "，实际 " + actual)
                            }
                        }
                    } catch (e: Exception) {
                        runCatching { target.delete() }
                        throw e
                    }
                    target
                } catch (e: Exception) {
                    reason = reasonOf(e)
                    null
                }
            }

            if (pack == null) {
                installingId = null
                notice = if (shaMismatch) {
                    Txt.MARKET_SHA_MISMATCH + "（" + (reason ?: "未知原因") + "）" to StatusTone.Danger
                } else {
                    String.format(Locale.US, Txt.MARKET_DOWNLOAD_FAILED, reason ?: "未知原因") to
                        StatusTone.Danger
                }
                return@launch
            }

            var previewError: String? = null
            val preview = withContext(Dispatchers.IO) {
                try {
                    val root = PluginRegistry.rootDir()
                    if (root == null) {
                        previewError = "插件目录不可用"
                        null
                    } else {
                        BfpackImporter.preview(pack, root)
                    }
                } catch (e: Exception) {
                    previewError = reasonOf(e)
                    null
                }
            }

            installingId = null
            if (preview == null) {
                runCatching { pack.delete() }
                notice = String.format(
                    Locale.US,
                    Txt.MARKET_INSTALL_FAILED,
                    previewError ?: "扩展包无法解析"
                ) to StatusTone.Danger
            } else if (preview.blockReason != null) {
                runCatching { pack.delete() }
                notice = String.format(
                    Locale.US,
                    Txt.MARKET_INSTALL_FAILED,
                    preview.blockReason
                ) to StatusTone.Danger
            } else {
                staged = MarketStaged(pack, pkg, preview)
            }
        }
    }

    fun confirmInstall() {
        val ready = staged ?: return
        staged = null
        scope.launch {
            installingId = ready.pkg.id
            var reason: String? = null
            withContext(Dispatchers.IO) {
                try {
                    val root = PluginRegistry.rootDir()
                    if (root == null) {
                        reason = "插件目录不可用"
                    } else {
                        reason = BfpackImporter.commit(ready.pack, root, ready.preview.id)
                        if (reason == null) {
                            runCatching { PluginRegistry.reload() }
                            runCatching { PackageToolBridge.syncFrom(root) }
                        }
                    }
                } catch (e: Exception) {
                    reason = reasonOf(e)
                }
                runCatching { ready.pack.delete() }
            }
            installingId = null
            notice = if (reason == null) {
                String.format(
                    Locale.US,
                    Txt.MARKET_INSTALL_OK_FMT,
                    ready.preview.name.ifBlank { ready.preview.id },
                    ready.preview.version
                ) to StatusTone.Success
            } else {
                String.format(Locale.US, Txt.MARKET_INSTALL_FAILED, reason) to StatusTone.Danger
            }
            if (reason == null) {
                installed = installed + (ready.preview.id to ready.preview.version)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg0)
    ) {
        PageTopBar(
            title = Txt.MARKET_TITLE,
            onBack = onBack,
            actions = {
                SmallButton(
                    text = Txt.MARKET_REFRESH,
                    enabled = !loading && installingId == null,
                    onClick = {
                        notice = null
                        reloadTick++
                    }
                )
            }
        )

        val shownNotice = notice
        if (shownNotice != null) {
            SnackBar(
                message = shownNotice.first,
                tone = shownNotice.second,
                modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.md)
        ) {
            Spacer(Modifier.height(Spacing.md))
            Text(
                text = Txt.MARKET_INTRO,
                color = c.textMid,
                fontSize = FontSize.small,
                lineHeight = LineHeight.normal
            )

            val shownWarning = apiWarning
            if (shownWarning != null) {
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    text = shownWarning,
                    color = c.warning,
                    fontSize = FontSize.small,
                    lineHeight = LineHeight.normal
                )
            }

            Spacer(Modifier.height(Spacing.md))

            val shownError = errorText
            if (loading) {
                LoadingState(message = Txt.MARKET_LOADING)
            } else if (shownError != null) {
                Text(
                    text = shownError,
                    color = c.danger,
                    fontSize = FontSize.small,
                    lineHeight = LineHeight.normal
                )
                Spacer(Modifier.height(Spacing.md))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    SmallButton(text = Txt.RETRY, onClick = { reloadTick++ })
                }
            } else if (packages.isEmpty()) {
                EmptyState(title = Txt.MARKET_EMPTY, icon = "○")
            } else {
                for (pkg in packages) {
                    MarketPackageCard(
                        pkg = pkg,
                        installedVersion = installed[pkg.id],
                        busy = installingId == pkg.id,
                        onInstall = { startInstall(pkg) }
                    )
                    Spacer(Modifier.height(Spacing.sm))
                }
            }

            Spacer(Modifier.height(Spacing.xxl))
        }
    }

    val shown = staged
    if (shown != null) {
        BotDialog(
            onDismiss = {
                staged = null
                runCatching { shown.pack.delete() }
            },
            title = Txt.MARKET_PREVIEW_TITLE
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = shown.preview.name.ifBlank { shown.preview.id },
                    color = botColors.textHigh,
                    fontSize = FontSize.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(Spacing.xs))
                InfoRow(label = "包标识", value = shown.preview.id, mono = true)
                InfoRow(label = "版本", value = shown.preview.version)
                if (shown.preview.author.isNotBlank()) {
                    InfoRow(label = "作者", value = shown.preview.author)
                }
                InfoRow(
                    label = "包大小",
                    value = String.format(
                        Locale.US,
                        Txt.MARKET_SIZE_FMT,
                        shown.pkg.sizeBytes / 1024.0
                    )
                )
                if (shown.preview.description.isNotBlank()) {
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        text = shown.preview.description,
                        color = botColors.textMid,
                        fontSize = FontSize.small,
                        lineHeight = LineHeight.normal
                    )
                }

                Spacer(Modifier.height(Spacing.md))
                Text(
                    text = Txt.MARKET_PERM_PREFIX + if (shown.preview.permissions.isEmpty()) {
                        "未声明任何权限"
                    } else {
                        shown.preview.permissions.joinToString("；")
                    },
                    color = if (shown.preview.permissions.isEmpty()) {
                        botColors.textMid
                    } else {
                        botColors.warning
                    },
                    fontSize = FontSize.small,
                    lineHeight = LineHeight.normal
                )

                if (shown.preview.warnings.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.sm))
                    for (warning in shown.preview.warnings) {
                        Text(
                            text = Txt.MARKET_WARN_PREFIX + warning,
                            color = botColors.danger,
                            fontSize = FontSize.small,
                            lineHeight = LineHeight.normal
                        )
                        Spacer(Modifier.height(Spacing.xxs))
                    }
                }
            }

            Spacer(Modifier.height(Spacing.lg))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmallButton(
                    text = Txt.CANCEL,
                    onClick = {
                        staged = null
                        runCatching { shown.pack.delete() }
                    }
                )
                SmallButton(
                    text = Txt.MARKET_INSTALL,
                    primary = true,
                    onClick = { confirmInstall() }
                )
            }
        }
    }
}

@Composable
private fun MarketPackageCard(
    pkg: MarketPackage,
    installedVersion: String?,
    busy: Boolean,
    onInstall: () -> Unit
) {
    val c = botColors
    AppCard(bordered = true) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = pkg.name,
                modifier = Modifier.weight(1f),
                color = c.textHigh,
                fontSize = FontSize.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            StatusBadge(text = "v" + pkg.version, tone = StatusTone.Info)
        }

        if (pkg.author.isNotBlank()) {
            Spacer(Modifier.height(Spacing.xxs))
            Text(
                text = pkg.author,
                color = c.textLow,
                fontSize = FontSize.caption
            )
        }

        if (pkg.description.isNotBlank()) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = pkg.description,
                color = c.textMid,
                fontSize = FontSize.small,
                lineHeight = LineHeight.normal
            )
        }

        if (pkg.tags.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.sm))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                for (tag in pkg.tags) {
                    StatusBadge(text = tag, tone = StatusTone.Neutral)
                }
            }
        }

        Spacer(Modifier.height(Spacing.sm))
        Text(
            text = String.format(Locale.US, Txt.MARKET_SIZE_FMT, pkg.sizeBytes / 1024.0),
            color = c.textLow,
            fontSize = FontSize.caption
        )

        if (pkg.permissions.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.xxs))
            Text(
                text = Txt.MARKET_PERM_PREFIX + pkg.permissions.joinToString("、"),
                color = c.textLow,
                fontSize = FontSize.caption,
                lineHeight = LineHeight.normal
            )
        }

        Spacer(Modifier.height(Spacing.md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            SmallButton(
                text = when {
                    busy -> Txt.MARKET_DOWNLOADING
                    installedVersion != null -> String.format(
                        Locale.US,
                        Txt.MARKET_INSTALLED_FMT,
                        installedVersion
                    )
                    else -> Txt.MARKET_INSTALL
                },
                primary = installedVersion == null,
                enabled = !busy,
                onClick = onInstall
            )
        }
    }
}

private fun installedVersions(packages: List<MarketPackage>): Map<String, String> {
    val out = LinkedHashMap<String, String>()
    for (p in packages) {
        val spec = PluginRegistry.specOf(p.id)
        if (spec != null) {
            out[p.id] = spec.version
            continue
        }
        val root = PluginRegistry.rootDir() ?: continue
        val dir = File(root, p.id)
        if (!dir.isDirectory) continue
        val read = try {
            PackageManifestReader.read(dir)
        } catch (e: Exception) {
            null
        }
        val success = read as? ReadResult.Success ?: continue
        out[p.id] = success.spec.version
    }
    return out
}

private fun httpGet(url: String): String {
    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = MARKET_TIMEOUT_MS
        readTimeout = MARKET_TIMEOUT_MS
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "BotForge")
    }
    try {
        val code = conn.responseCode
        if (code !in 200..299) throw IOException("HTTP " + code)
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        if (text.isBlank()) throw IOException("响应为空")
        return text
    } finally {
        conn.disconnect()
    }
}

private fun fetchMarketIndex(): String {
    var last: Exception? = null
    for (base in listOf(MARKET_RAW_BASE) + MARKET_MIRROR_BASES) {
        try {
            val text = httpGet(base + "index.json")
            marketBase = base
            return text
        } catch (e: Exception) {
            last = e
        }
    }
    throw last ?: IOException("没有可用的索引源")
}

private fun parseMarketIndex(text: String): MarketIndex {
    val root = JSONObject(text)
    val api = root.optInt("api", 0)
    val arr = root.optJSONArray("packages")
        ?: throw IllegalArgumentException("缺少 packages 数组")
    val out = ArrayList<MarketPackage>(arr.length())
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val id = o.optString("id").trim()
        if (id.isEmpty()) continue
        out.add(
            MarketPackage(
                id = id,
                name = o.optString("name", id).ifBlank { id },
                version = o.optString("version", "").trim(),
                author = o.optString("author", "").trim(),
                description = o.optString("description", "").trim(),
                homepage = o.optString("homepage", "").trim(),
                download = o.optString("download", "").trim(),
                sizeBytes = o.optLong("sizeBytes", 0L),
                sha256 = o.optString("sha256", "").trim(),
                tags = readStringList(o, "tags"),
                permissions = readStringList(o, "permissions")
            )
        )
    }
    return MarketIndex(api, out)
}

private fun readStringList(o: JSONObject, key: String): List<String> {
    val arr = o.optJSONArray(key) ?: return emptyList()
    val out = ArrayList<String>(arr.length())
    for (i in 0 until arr.length()) {
        val v = arr.optString(i).trim()
        if (v.isNotEmpty()) out.add(v)
    }
    return out
}

private fun downloadOnce(url: String, dest: File) {
    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = MARKET_TIMEOUT_MS
        readTimeout = MARKET_TIMEOUT_MS
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "BotForge")
    }
    try {
        val code = conn.responseCode
        if (code !in 200..299) throw IOException("HTTP " + code)
        conn.inputStream.use { ins ->
            dest.outputStream().use { out ->
                ins.copyTo(out, 8192)
            }
        }
        if (dest.length() <= 0L) throw IOException("下载到的文件为空")
    } finally {
        conn.disconnect()
    }
}

/**
 * 下载插件包。索引里写的是 raw 地址，这里换到本次拉索引成功的那个源；
 * 失败再依次试其余镜像，避免因为一个源被墙装不上。
 */
private fun downloadTo(url: String, dest: File): File {
    if (url.isBlank()) throw IOException("下载地址为空")
    val candidates = if (url.startsWith(MARKET_RAW_BASE)) {
        val rel = url.removePrefix(MARKET_RAW_BASE)
        val bases = listOf(marketBase, MARKET_RAW_BASE) + MARKET_MIRROR_BASES
        bases.distinct().map { it + rel }
    } else {
        listOf(url)
    }
    var last: Exception? = null
    for (c in candidates) {
        try {
            runCatching { dest.delete() }
            downloadOnce(c, dest)
            return dest
        } catch (e: Exception) {
            last = e
        }
    }
    throw last ?: IOException("下载失败")
}

private fun sha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { ins ->
        val buf = ByteArray(8192)
        while (true) {
            val n = ins.read(buf)
            if (n <= 0) break
            digest.update(buf, 0, n)
        }
    }
    val out = StringBuilder()
    for (b in digest.digest()) {
        out.append(String.format(Locale.US, "%02x", b))
    }
    return out.toString()
}

private fun reasonOf(e: Exception): String =
    e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
