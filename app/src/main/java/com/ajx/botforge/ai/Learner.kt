package com.ajx.botforge.ai

import android.content.Context
import com.ajx.botforge.data.Logger
import org.json.JSONArray
import org.json.JSONObject

object Learner {

    private const val MIN_TURNS = 6
    private const val MAX_TURNS = 30
    private const val LEARN_EVERY = 8
    private const val MAX_CANDIDATES = 5
    private const val EVIDENCE_MIN = 4

    private const val PROMPT = "你是记忆整理模块。请阅读下面的对话片段，提取值得长期记住的用户信息。" +
        "只提取由用户明确陈述、且以后仍有用的内容；不要提取临时情绪、当次请求、助手自己的话。" +
        "每条必须附上对话中的原句作为证据，原句必须来自用户发言且不少于 %d 个字。" +
        "没有可靠内容时返回空数组。分类取值：preference（喜好厌恶）、habit（作息习惯）、" +
        "fact（客观事实）、boundary（禁忌与底线）、relation（与助手的关系定位）。" +
        "只输出 JSON 数组，不要任何解释。每项格式：{\"kind\":\"preference\",\"content\":\"一句话\",\"evidence\":[\"原句\"]}。" +
        "content 不超过 40 字，用陈述句，不要以「用户」开头，不要包含猜测。最多 %d 条。"

    data class Candidate(
        val kind: String,
        val content: String,
        val evidence: List<String>
    )

    fun shouldRun(ctx: Context, personaId: String, turnCount: Int): Boolean {
        if (turnCount < MIN_TURNS) return false
        return turnCount % 10 == 0
    }

    private val running = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    fun maybeRun(
        ctx: Context,
        personaId: String,
        model: com.ajx.botforge.data.Config.Model,
        memKey: String
    ) {
        val app = ctx.applicationContext
        val turns = Memory.load(app, memKey)
        val count = turns.count { it.role == "user" }
        if (count < MIN_TURNS) return
        if (count % LEARN_EVERY != 0) return
        if (running.putIfAbsent(personaId, true) != null) return
        val thread = Thread {
            try {
                val added = run(app, personaId, model, turns)
                if (added > 0) {
                    Logger.i("Learner", "新增待确认条目 $added 条：$personaId")
                }
            } catch (e: Exception) {
                Logger.w("Learner", "学习失败: ${e.message}")
            } finally {
                running.remove(personaId)
            }
        }
        thread.name = "bf-learner"
        thread.isDaemon = true
        thread.start()
    }

    fun run(
        ctx: Context,
        personaId: String,
        model: com.ajx.botforge.data.Config.Model,
        turns: List<Memory.Turn>
    ): Int {
        if (turns.size < MIN_TURNS) return 0
        val window = turns.takeLast(MAX_TURNS)
        val dialog = buildString {
            for (t in window) {
                val who = if (t.role == "user") {
                    if (t.speaker.isNotBlank()) "用户(${t.speaker})" else "用户"
                } else {
                    "助手"
                }
                append(who).append("：").append(t.content.replace('\n', ' ').take(300)).append('\n')
            }
        }
        val system = String.format(PROMPT, EVIDENCE_MIN, MAX_CANDIDATES)
        val raw = try {
            ApiPool.chat(
                model = model,
                system = system,
                history = emptyList(),
                user = dialog,
                temperature = 0.1f,
                maxTokens = 700
            )
        } catch (e: Exception) {
            return 0
        } ?: return 0

        val candidates = parse(raw)
        if (candidates.isEmpty()) return 0

        val existing = LearnedProfile.load(ctx, personaId)
        val known = existing.map { it.key() }.toHashSet()
        val pendingKeys = existing.filter { it.status == LearnedProfile.STATUS_PENDING }
            .map { it.key() }.toHashSet()

        var added = 0
        val now = System.currentTimeMillis()
        val fresh = mutableListOf<LearnedProfile.Entry>()
        for (c in candidates) {
            val key = c.content.replace(Regex("\\s+"), " ").trim().trimEnd('。', '.', '，', ',', '；', ';')
            if (key.isEmpty()) continue
            if (known.contains(key) || pendingKeys.contains(key)) continue
            val ev = c.evidence.filter { e -> verifyEvidence(e, window) }
            if (ev.isEmpty()) continue
            fresh.add(
                LearnedProfile.Entry(
                    id = "auto-" + now.toString().takeLast(7) + "-" + fresh.size,
                    kind = c.kind,
                    content = key,
                    evidence = ev,
                    createdAt = now,
                    updatedAt = now,
                    status = LearnedProfile.STATUS_PENDING,
                    source = LearnedProfile.SOURCE_AUTO
                )
            )
            if (fresh.size >= MAX_CANDIDATES) break
        }
        if (fresh.isEmpty()) return 0

        val all = existing.toMutableList()
        all.addAll(fresh)
        saveAll(ctx, personaId, all)
        added = fresh.size
        return added
    }

    private fun verifyEvidence(evidence: String, window: List<Memory.Turn>): Boolean {
        val e = evidence.trim()
        if (e.length < EVIDENCE_MIN) return false
        for (t in window) {
            if (t.role != "user") continue
            if (t.content.contains(e)) return true
            val flat = t.content.replace('\n', ' ')
            if (flat.contains(e)) return true
        }
        return false
    }

    private fun saveAll(ctx: Context, personaId: String, list: List<LearnedProfile.Entry>) {
        val active = list.filter { it.status == LearnedProfile.STATUS_ACTIVE }
        val pending = list.filter { it.status == LearnedProfile.STATUS_PENDING }
        val rest = list.filter {
            it.status != LearnedProfile.STATUS_ACTIVE && it.status != LearnedProfile.STATUS_PENDING
        }
        val keepActive = if (active.size > 40) active.sortedByDescending { it.updatedAt }.take(40) else active
        val keepPending = if (pending.size > 60) pending.sortedByDescending { it.updatedAt }.take(60) else pending
        val merged = ArrayList<LearnedProfile.Entry>(keepActive.size + keepPending.size + rest.size)
        merged.addAll(keepActive)
        merged.addAll(keepPending)
        merged.addAll(rest)
        writeFile(ctx, personaId, merged)
    }

    private fun writeFile(ctx: Context, personaId: String, list: List<LearnedProfile.Entry>) {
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
        val safe = personaId.ifBlank { "default" }.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val d = java.io.File(ctx.filesDir, "learned")
        if (!d.exists()) d.mkdirs()
        java.io.File(d, "$safe.json").writeText(arr.toString())
    }

    private fun parse(raw: String): List<Candidate> {
        val text = extractJson(raw.trim())
        if (text.isEmpty()) return emptyList()
        return try {
            val arr = JSONArray(text)
            val out = mutableListOf<Candidate>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val content = o.optString("content").trim()
                if (content.length < 2) continue
                val kind = o.optString("kind").trim().lowercase()
                if (!LearnedProfile.KINDS.contains(kind)) continue
                val ev = mutableListOf<String>()
                val ea = o.optJSONArray("evidence")
                if (ea != null) {
                    for (j in 0 until ea.length()) {
                        val s = ea.optString(j).trim()
                        if (s.isNotEmpty()) ev.add(s)
                    }
                }
                if (ev.isEmpty()) continue
                out.add(Candidate(kind, content, ev))
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun extractJson(raw: String): String {
        val start = raw.indexOf('[')
        val end = raw.lastIndexOf(']')
        if (start < 0 || end <= start) return ""
        return raw.substring(start, end + 1)
    }
}