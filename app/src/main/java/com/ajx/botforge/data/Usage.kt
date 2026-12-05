package com.ajx.botforge.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

object Usage {

    data class Bucket(
        var prompt: Long = 0,
        var completion: Long = 0,
        var reasoning: Long = 0,
        var cached: Long = 0,
        var calls: Long = 0,
        var fails: Long = 0
    ) {
        val total: Long get() = prompt + completion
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
                        prompt = b.optLong("prompt"),
                        completion = b.optLong("completion"),
                        reasoning = b.optLong("reasoning"),
                        cached = b.optLong("cached"),
                        calls = b.optLong("calls"),
                        fails = b.optLong("fails")
                    )
                    val l = b.optString("label")
                    if (l.isNotBlank()) labels[k] = l
                }
            }.onFailure { Logger.w("Usage", "读取用量失败：${it.message ?: it.javaClass.simpleName}") }
        }
    }

    fun recordOk(
        modelId: String,
        label: String,
        prompt: Int,
        completion: Int,
        reasoning: Int,
        cached: Int
    ) {
        synchronized(lock) {
            val b = all.getOrPut(modelId) { Bucket() }
            b.prompt += prompt.coerceAtLeast(0)
            b.completion += completion.coerceAtLeast(0)
            b.reasoning += reasoning.coerceAtLeast(0)
            b.cached += cached.coerceAtLeast(0)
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
                    .put("prompt", b.prompt)
                    .put("completion", b.completion)
                    .put("reasoning", b.reasoning)
                    .put("cached", b.cached)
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
            t.prompt += it.prompt
            t.completion += it.completion
            t.reasoning += it.reasoning
            t.cached += it.cached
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