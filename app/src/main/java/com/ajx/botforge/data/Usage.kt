package com.ajx.botforge.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

object Usage {
    data class Snapshot(
        val uncachedInput: Long? = null,
        val cachedInput: Long? = null,
        val output: Long? = null,
        val reasoning: Long? = null,
        val reasoningIncludedInOutput: Boolean = true
    ) {
        val input: Long? get() = if (uncachedInput != null && cachedInput != null) uncachedInput + cachedInput else null
        fun hasKnownFields(): Boolean = uncachedInput != null || cachedInput != null || output != null || reasoning != null
    }

    data class Bucket(
        var input: Long = 0,
        var output: Long = 0,
        var reasoning: Long = 0,
        var cachedInput: Long = 0,
        var calls: Long = 0,
        var fails: Long = 0
    ) {
        val total: Long get() = input + output
    }

    data class ModelStat(
        val modelId: String,
        val label: String,
        val bucket: Bucket
    )

    private const val KEY = "ai_usage"

    private lateinit var sp: SharedPreferences

    private val all = LinkedHashMap<String, Bucket>()

    private val labels = HashMap<String, String>()

    private val lock = Any()

    fun init(ctx: Context) {
        sp = ctx.applicationContext.getSharedPreferences("botforge", Context.MODE_PRIVATE)
        synchronized(lock) {
            all.clear()
            labels.clear()
            val raw = sp.getString(KEY, null) ?: return
            runCatching {
                val o = JSONObject(raw)
                val keys = o.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val b = o.optJSONObject(k) ?: continue
                    all[k] = Bucket(

                        input = b.optLong("input", b.optLong("prompt", 0)),
                        output = b.optLong("output", b.optLong("completion", 0)),
                        reasoning = b.optLong("reasoning"),
                        cachedInput = b.optLong("cachedInput", b.optLong("cached", 0)),
                        calls = b.optLong("calls"),
                        fails = b.optLong("fails")
                    )
                    val l = b.optString("label")
                    if (l.isNotBlank()) labels[k] = l
                }
            }.onFailure { Logger.w("Usage", "读取用量失败：${it.message ?: it.javaClass.simpleName}") }
        }
    }

    fun fromOpenAi(usage: JSONObject?): Snapshot? {
        usage ?: return null
        val prompt = usage.optLong("prompt_tokens", usage.optLong("input_tokens", -1))
        val completion = usage.optLong("completion_tokens", usage.optLong("output_tokens", -1))
        val cached =
            usage.optJSONObject("prompt_tokens_details")?.optLong("cached_tokens", -1)?.takeIf { it >= 0 }
                ?: usage.optJSONObject("input_tokens_details")?.optLong("cached_tokens", -1)?.takeIf { it >= 0 }
                ?: usage.optLong("prompt_cache_hit_tokens", -1).takeIf { it >= 0 }
                ?: usage.optLong("cached_tokens", -1).takeIf { it >= 0 }
        val reasoning =
            usage.optJSONObject("completion_tokens_details")?.optLong("reasoning_tokens", -1)?.takeIf { it >= 0 }
                ?: usage.optJSONObject("output_tokens_details")?.optLong("reasoning_tokens", -1)?.takeIf { it >= 0 }
        val totalInput = prompt.takeIf { it >= 0 }

        val uncached = if (totalInput != null && cached != null) (totalInput - cached).coerceAtLeast(0) else null
        val snap = Snapshot(
            uncachedInput = uncached,
            cachedInput = cached,
            output = completion.takeIf { it >= 0 },
            reasoning = reasoning,
            reasoningIncludedInOutput = true
        )
        return snap.takeIf { it.hasKnownFields() }
    }

    fun fromAnthropic(usage: JSONObject?): Snapshot? {
        usage ?: return null
        val input = usage.optLong("input_tokens", -1).takeIf { it >= 0 }
        val cached = usage.optLong("cache_read_input_tokens", -1).takeIf { it >= 0 }
        val snap = Snapshot(
            uncachedInput = input,
            cachedInput = cached,
            output = usage.optLong("output_tokens", -1).takeIf { it >= 0 },
            reasoning = null,
            reasoningIncludedInOutput = true
        )
        return snap.takeIf { it.hasKnownFields() }
    }

    fun recordOk(modelId: String, label: String, snap: Snapshot) {
        synchronized(lock) {
            val b = all.getOrPut(modelId) { Bucket() }

            snap.uncachedInput?.let { b.input += it }
            snap.cachedInput?.let { b.cachedInput += it; b.input += it }
            snap.output?.let { b.output += it }
            snap.reasoning?.let { b.reasoning += it }
            b.calls += 1
            if (label.isNotBlank()) labels[modelId] = label
            persistLocked()
        }
    }

    fun recordFail(modelId: String) {
        synchronized(lock) {
            all.getOrPut(modelId) { Bucket() }.fails += 1
            persistLocked()
        }
    }

    private fun persistLocked() {
        val o = JSONObject()
        all.forEach { (k, b) ->
            o.put(
                k,
                JSONObject()
                    .put("input", b.input)
                    .put("output", b.output)
                    .put("reasoning", b.reasoning)
                    .put("cachedInput", b.cachedInput)
                    .put("calls", b.calls)
                    .put("fails", b.fails)
                    .put("label", labels[k] ?: k)
            )
        }
        sp.edit().putString(KEY, o.toString()).apply()
    }

    fun snapshot(): List<ModelStat> = synchronized(lock) {
        all.map { (k, b) -> ModelStat(k, labels[k] ?: k, b) }
    }

    fun total(): Bucket = synchronized(lock) {
        val t = Bucket()
        all.values.forEach {
            t.input += it.input
            t.output += it.output
            t.reasoning += it.reasoning
            t.cachedInput += it.cachedInput
            t.calls += it.calls
            t.fails += it.fails
        }
        t
    }

    fun reset() {
        synchronized(lock) {
            all.clear()
            labels.clear()
            persistLocked()
        }
    }
}
