package com.ajx.botforge.ai

import android.content.Context
import com.ajx.botforge.data.Logger
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object LearnedProfile {

    const val STATUS_PENDING = "pending"
    const val STATUS_ACTIVE = "active"
    const val STATUS_SUPERSEDED = "superseded"
    const val STATUS_REJECTED = "rejected"

    const val KIND_PREFERENCE = "preference"
    const val KIND_HABIT = "habit"
    const val KIND_FACT = "fact"
    const val KIND_BOUNDARY = "boundary"
    const val KIND_RELATION = "relation"

    private const val MAX_ACTIVE = 40
    private const val MAX_PENDING = 60
    private const val MAX_CONTENT = 120
    private const val MAX_EVIDENCE = 160
    private const val MAX_EVIDENCE_ITEMS = 3

    val KINDS = listOf(KIND_PREFERENCE, KIND_HABIT, KIND_FACT, KIND_BOUNDARY, KIND_RELATION)

    data class Entry(
        val id: String,
        val kind: String,
        val content: String,
        val evidence: List<String>,
        val createdAt: Long,
        val updatedAt: Long,
        val status: String,
        val source: String = SOURCE_AUTO
    ) {
        fun isActive(): Boolean = status == STATUS_ACTIVE

        fun isLive(): Boolean = status == STATUS_ACTIVE || status == STATUS_PENDING

        fun label(): String = kindLabel(kind)

        fun key(): String = normalize(content)
    }

    const val SOURCE_AUTO = "auto"
    const val SOURCE_MANUAL = "manual"

    fun kindLabel(kind: String): String = when (kind) {
        KIND_PREFERENCE -> "偏好"
        KIND_HABIT -> "习惯"
        KIND_FACT -> "事实"
        KIND_BOUNDARY -> "忌讳"
        KIND_RELATION -> "关系"
        else -> "记录"
    }

    private fun dir(ctx: Context): File {
        val d = File(ctx.filesDir, "learned")
        if (!d.exists()) d.mkdirs()
        return d
    }

    private fun fileOf(ctx: Context, personaId: String): File {
        val safe = personaId.ifBlank { "default" }.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        return File(dir(ctx), "$safe.json")
    }

    fun load(ctx: Context, personaId: String): MutableList<Entry> {
        val f = fileOf(ctx, personaId)
        if (!f.isFile) return mutableListOf()
        return try {
            val arr = JSONArray(f.readText())
            val out = mutableListOf<Entry>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val content = o.optString("content").trim()
                if (content.isEmpty()) continue
                val evidence = mutableListOf<String>()
                val ea = o.optJSONArray("evidence")
                if (ea != null) {
                    for (j in 0 until ea.length()) {
                        val e = ea.optString(j).trim()
                        if (e.isNotEmpty()) evidence.add(e)
                    }
                }
                val status = statusOf(o.optString("status"))
                val kind = kindOf(o.optString("kind"))
                out.add(
                    Entry(
                        id = o.optString("id").ifBlank { idOf(content) },
                        kind = kind,
                        content = content,
                        evidence = evidence,
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = o.optLong("updatedAt", o.optLong("createdAt", System.currentTimeMillis())),
                        status = status,
                        source = o.optString("source").ifBlank { SOURCE_AUTO }
                    )
                )
            }
            out
        } catch (e: Exception) {
            Logger.w("Learned", "读取失败 ${f.name}: ${e.message}")
            mutableListOf()
        }
    }

    private fun save(ctx: Context, personaId: String, list: List<Entry>) {
        try {
            val arr = JSONArray()
            list.forEach { e ->
                val o = JSONObject()
                o.put("id", e.id)
                o.put("kind", e.kind)
                o.put("content", e.content)
                val ea = JSONArray()
                e.evidence.forEach { ea.put(it) }
                o.put("evidence", ea)
                o.put("createdAt", e.createdAt)
                o.put("updatedAt", e.updatedAt)
                o.put("status", e.status)
                o.put("source", e.source)
                arr.put(o)
            }
            fileOf(ctx, personaId).writeText(arr.toString())
        } catch (e: Exception) {
            Logger.w("Learned", "写入失败: ${e.message}")
        }
    }

    fun active(ctx: Context, personaId: String): List<Entry> =
        load(ctx, personaId).filter { it.isActive() }.sortedBy { it.createdAt }

    fun pending(ctx: Context, personaId: String): List<Entry> =
        load(ctx, personaId).filter { it.status == STATUS_PENDING }.sortedByDescending { it.updatedAt }

    fun counts(ctx: Context, personaId: String): Pair<Int, Int> {
        val list = load(ctx, personaId)
        val a = list.count { it.status == STATUS_ACTIVE }
        val p = list.count { it.status == STATUS_PENDING }
        return a to p
    }

    fun add(
        ctx: Context,
        personaId: String,
        kind: String,
        content: String,
        evidence: List<String>,
        source: String = SOURCE_MANUAL
    ): Boolean {
        val text = normalize(content).take(MAX_CONTENT)
        if (text.isEmpty()) return false
        val list = load(ctx, personaId)
        val now = System.currentTimeMillis()
        val exists = list.firstOrNull {
            it.key() == text && (it.status == STATUS_ACTIVE || it.status == STATUS_PENDING)
        }
        if (exists != null) {
            val idx = list.indexOf(exists)
            list[idx] = exists.copy(updatedAt = now)
            save(ctx, personaId, list)
            return false
        }
        val ev = evidence.map { it.trim().take(MAX_EVIDENCE) }.filter { it.isNotEmpty() }
        list.add(
            Entry(
                id = idOf(text) + "-" + now.toString().takeLast(6),
                kind = kindOf(kind),
                content = text,
                evidence = ev.take(MAX_EVIDENCE_ITEMS),
                createdAt = now,
                updatedAt = now,
                status = STATUS_ACTIVE,
                source = if (source == SOURCE_AUTO) SOURCE_MANUAL else source
            )
        )
        save(ctx, personaId, trim(list))
        return true
    }

    fun approve(ctx: Context, personaId: String, id: String): Boolean {
        val list = load(ctx, personaId)
        val idx = list.indexOfFirst { it.id == id }
        if (idx < 0) return false
        val e = list[idx]
        if (e.status != STATUS_PENDING) return false
        list[idx] = e.copy(status = STATUS_ACTIVE, updatedAt = System.currentTimeMillis())
        save(ctx, personaId, trim(list))
        return true
    }

    fun reject(ctx: Context, personaId: String, id: String): Boolean {
        val list = load(ctx, personaId)
        val idx = list.indexOfFirst { it.id == id }
        if (idx < 0) return false
        val e = list[idx]
        if (e.status != STATUS_PENDING) return false
        list[idx] = e.copy(status = STATUS_REJECTED, updatedAt = System.currentTimeMillis())
        save(ctx, personaId, list)
        return true
    }

    fun remove(ctx: Context, personaId: String, id: String): Boolean {
        val list = load(ctx, personaId)
        val idx = list.indexOfFirst { it.id == id }
        if (idx < 0) return false
        list[idx] = list[idx].copy(status = STATUS_REJECTED, updatedAt = System.currentTimeMillis())
        save(ctx, personaId, list)
        return true
    }

    fun update(ctx: Context, personaId: String, id: String, content: String, kind: String): Boolean {
        val text = normalize(content).take(MAX_CONTENT)
        if (text.isEmpty()) return false
        val list = load(ctx, personaId)
        val idx = list.indexOfFirst { it.id == id }
        if (idx < 0) return false
        list[idx] = list[idx].copy(
            content = text,
            kind = kindOf(kind),
            updatedAt = System.currentTimeMillis()
        )
        save(ctx, personaId, trim(list))
        return true
    }

    fun clear(ctx: Context, personaId: String) {
        try {
            fileOf(ctx, personaId).delete()
        } catch (_: Exception) {
        }
    }

    fun clearAll(ctx: Context) {
        try {
            val files = dir(ctx).listFiles() ?: return
            for (f in files) {
                if (f.isFile) f.delete()
            }
        } catch (e: Exception) {
            Logger.w("Learned", "清空失败: ${e.message}")
        }
    }

    fun allPersonaCounts(ctx: Context): Map<String, Pair<Int, Int>> {
        val out = LinkedHashMap<String, Pair<Int, Int>>()
        val files = dir(ctx).listFiles() ?: return out
        for (f in files) {
            if (!f.isFile || !f.name.endsWith(".json")) continue
            val pid = f.name.substring(0, f.name.length - 5)
            out[pid] = counts(ctx, pid)
        }
        return out
    }

    fun displayKind(kind: String): String = kindLabel(kind)

    private fun trim(list: MutableList<Entry>): List<Entry> {
        val active = list.filter { it.status == STATUS_ACTIVE }
        if (active.size > MAX_ACTIVE) {
            val drop = active.sortedBy { it.updatedAt }.take(active.size - MAX_ACTIVE).toSet()
            for (i in list.indices) {
                if (drop.contains(list[i])) {
                    list[i] = list[i].copy(status = STATUS_SUPERSEDED, updatedAt = System.currentTimeMillis())
                }
            }
        }
        val pending = list.filter { it.status == STATUS_PENDING }
        if (pending.size > MAX_PENDING) {
            val drop = pending.sortedBy { it.updatedAt }.take(pending.size - MAX_PENDING).toSet()
            for (i in list.indices) {
                if (drop.contains(list[i])) {
                    list[i] = list[i].copy(status = STATUS_REJECTED, updatedAt = System.currentTimeMillis())
                }
            }
        }
        return list
    }

    private fun normalize(raw: String): String =
        raw.replace(Regex("\\s+"), " ").trim().trimEnd('。', '.', '，', ',', '；', ';')

    private fun idOf(content: String): String {
        var h = 0
        for (c in content) {
            h = 31 * h + c.code
        }
        return Integer.toHexString(h)
    }

    private fun kindOf(raw: String): String {
        val k = raw.trim().lowercase()
        return if (KINDS.contains(k)) k else KIND_FACT
    }

    private fun statusOf(raw: String): String = when (raw.trim().lowercase()) {
        STATUS_ACTIVE -> STATUS_ACTIVE
        STATUS_SUPERSEDED -> STATUS_SUPERSEDED
        STATUS_REJECTED -> STATUS_REJECTED
        else -> STATUS_PENDING
    }
}
