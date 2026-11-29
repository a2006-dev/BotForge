package com.ajx.botforge.data

import com.ajx.botforge.App
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONObject

object AuditStore {

    enum class Decision {

        ALLOW,

        ALLOW_FAILED,

        ASK_OK,

        ASK_PENDING,

        ASK_DENY,

        BLOCKED
    }

    enum class ExecutionState {

        MODEL_REQUESTED,

        AWAITING_OWNER,

        DENIED,

        RUNNING,

        SUCCEEDED,

        FAILED,

        SEND_FAILED
    }

    fun stateOf(
        decision: Decision?,
        exitCode: Int? = null,
        error: String? = null,
        running: Boolean = false,
        sendOk: Boolean = true,
    ): ExecutionState = when {
        running -> ExecutionState.RUNNING
        decision == null -> ExecutionState.MODEL_REQUESTED
        decision == Decision.BLOCKED -> ExecutionState.DENIED
        decision == Decision.ASK_PENDING -> ExecutionState.AWAITING_OWNER
        decision == Decision.ASK_DENY -> ExecutionState.DENIED
        decision == Decision.ALLOW_FAILED -> ExecutionState.FAILED
        !error.isNullOrBlank() -> ExecutionState.FAILED
        exitCode != null && exitCode != 0 -> ExecutionState.FAILED
        !sendOk -> ExecutionState.SEND_FAILED
        else -> ExecutionState.SUCCEEDED
    }

    data class ToolState(

        val toolOrCmd: String,

        val packageId: String?,

        val decision: Decision?,

        val state: ExecutionState,

        val exitCode: Int?,

        val durationMs: Long,

        val error: String?,

        val timestamp: Long
    )

    data class AuditRecord(

        val timestamp: Long,

        val botId: String,

        val scene: String,

        val userOpenId: String?,

        val packageId: String?,

        val toolOrCmd: String,

        val argsDigest: String,

        val decision: Decision,

        val exitCode: Int?,

        val durationMs: Long,

        val error: String? = null
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("ts", timestamp)
            .put("bot", botId)
            .put("scene", scene)
            .put("user", userOpenId ?: JSONObject.NULL)
            .put("pkg", packageId ?: JSONObject.NULL)
            .put("tool", toolOrCmd)
            .put("args", argsDigest)
            .put("decision", decision.name)
            .put("exit", exitCode ?: JSONObject.NULL)
            .put("ms", durationMs)
            .put("err", error ?: JSONObject.NULL)
    }

    private const val KEEP_DAYS = 30
    private const val MAX_BYTES = 4 * 1024 * 1024L

    private const val ARGS_MAX = 240

    private val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)

    @Volatile
    var lastError: String? = null
        private set

    private val dir: File?
        get() = runCatching {
            File(App.instance.filesDir, "audit").apply { mkdirs() }
        }.getOrNull()

    fun record(r: AuditRecord) {
        val d = dir ?: return
        runCatching {
            val name = dayFmt.format(Date(r.timestamp))
            val f = File(d, "$name.jsonl")
            rotateIfNeeded(d, name, f)

            val line = r.toJson().toString().replace("\n", "\\n")
            f.appendText(line + "\n")
            lastError = null
        }.onFailure {
            lastError = it::class.java.simpleName + ": " + (it.message ?: "")
        }
    }

    inline fun <T> trace(
        botId: String,
        scene: String,
        userOpenId: String?,
        packageId: String?,
        toolOrCmd: String,
        argsDigest: String,
        decision: Decision,
        block: () -> T
    ): T {
        val started = System.currentTimeMillis()
        var exit: Int? = null
        var err: String? = null
        try {
            val out = block()
            if (out is Int) exit = out
            return out
        } catch (t: Throwable) {
            err = t::class.java.simpleName + ": " + (t.message ?: "")
            throw t
        } finally {
            record(
                AuditRecord(
                    timestamp = started,
                    botId = botId,
                    scene = scene,
                    userOpenId = userOpenId,
                    packageId = packageId,
                    toolOrCmd = toolOrCmd,
                    argsDigest = argsDigest,
                    decision = decision,
                    exitCode = exit,
                    durationMs = System.currentTimeMillis() - started,
                    error = err
                )
            )
        }
    }

    fun digestArgs(raw: String?): String {
        if (raw.isNullOrBlank()) return ""

        val input: String = raw
        var s: String = input

        s = s.replace(
            Regex("(?i)(\"?(?:proxy-)?authorization\"?\\s*[:=]\\s*\"?)((?:[A-Za-z][A-Za-z0-9._-]*\\s+)?)([^\"\\s,}]{4,})"),
            "${'$'}1${'$'}2***"
        )

        val sensitive = listOf(
            "api[_-]?key", "apikey", "token", "secret", "password", "passwd",

            "cookie", "session[_-]?key"
        )

        for (k in sensitive) {
            s = s.replace(
                Regex("(?i)(\"?$k\"?\\s*[:=]\\s*\"?)([^\"\\s,}]{4,})"),

                "${'$'}1***"
            )
        }

        s = s.replace(Regex("ghp_[A-Za-z0-9]{20,}"), "ghp_***")
        s = s.replace(Regex("sk-[A-Za-z0-9]{20,}"), "sk-***")
        s = s.replace(Regex("Bearer\\s+[A-Za-z0-9._-]{16,}"), "Bearer ***")

        s = s.replace(Regex("\\s+"), " ").trim()
        return if (s.length <= ARGS_MAX) s else s.take(ARGS_MAX) + "…"
    }

    fun todayFile(): File? {
        val d = dir ?: return null
        return File(d, dayFmt.format(Date()) + ".jsonl")
    }

    fun list(): List<File> =
        dir?.listFiles()
            ?.filter { it.name.endsWith(".jsonl") }
            ?.sortedByDescending { it.name }
            ?: emptyList()

    fun recent(limit: Int = 200): List<JSONObject> {
        val out = ArrayList<JSONObject>(limit)
        for (f in list()) {
            val lines = runCatching { f.readLines() }.getOrDefault(emptyList())
            for (i in lines.indices.reversed()) {
                val ln = lines[i].trim()
                if (ln.isEmpty()) continue
                runCatching { out.add(JSONObject(ln)) }
                if (out.size >= limit) return out
            }
        }
        return out
    }

    fun toolStates(limit: Int = 400): Map<String, ToolState> {
        val out = LinkedHashMap<String, ToolState>()
        for (obj in recent(limit)) {
            val name = obj.optString("tool", "")
            if (name.isBlank()) continue
            if (out.containsKey(name)) continue
            val decision = runCatching { Decision.valueOf(obj.optString("decision", "")) }.getOrNull()
            val exitCode = if (obj.isNull("exit")) null else obj.optInt("exit", 0)
            val err = if (obj.isNull("err")) null else obj.optString("err", "").takeIf { it.isNotBlank() }
            val pkg = if (obj.isNull("pkg")) null else obj.optString("pkg", "").takeIf { it.isNotBlank() }
            out[name] = ToolState(
                toolOrCmd = name,
                packageId = pkg,
                decision = decision,
                state = stateOf(decision, exitCode, err),
                exitCode = exitCode,
                durationMs = obj.optLong("ms", 0L),
                error = err,
                timestamp = obj.optLong("ts", 0L)
            )
        }
        return out
    }

    fun exportText(days: Int = 7, maxRecordsPerDay: Int = 500): String {
        val sb = StringBuilder()
        list().take(days).forEach { f ->
            sb.append("══════ ${f.name} ══════\n")
            val lines = runCatching { f.readLines() }.getOrDefault(emptyList())
            lines.takeLast(maxRecordsPerDay).forEach { sb.append(it).append('\n') }
            sb.append('\n')
        }
        return sb.toString()
    }

    fun prune() {
        runCatching {
            list().drop(KEEP_DAYS).forEach { it.delete() }
        }
    }

    fun clearAll() {
        runCatching { list().forEach { it.delete() } }
    }

    private fun rotateIfNeeded(d: File, name: String, f: File) {
        if (!f.exists() || f.length() <= MAX_BYTES) return
        val idx = File(d, "${name}_1.jsonl")
        if (idx.exists()) idx.delete()
        f.renameTo(idx)
    }
}