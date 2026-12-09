package com.ajx.botforge.ai

import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import org.json.JSONObject

/**
 * 把模型配置里那些“可留空”的请求参数写进请求体。
 *
 * 约定：字段为空字符串表示“不指定”，整项不会出现在请求里，由服务端按厂商默认处理。
 * 只有真的填了值才覆盖，避免把空串当成 0 发出去。
 */
object RequestShape {
    private const val TAG = "ReqShape"

    fun doubleOrNull(raw: String): Double? {
        val v = raw.trim()
        if (v.isEmpty()) return null
        return v.toDoubleOrNull()
    }

    fun intOrNull(raw: String): Int? {
        val v = raw.trim()
        if (v.isEmpty()) return null
        return v.toIntOrNull() ?: v.toDoubleOrNull()?.toInt()
    }

    /** 逗号或换行分隔的停止词，空行忽略。 */
    fun words(raw: String): List<String> =
        raw.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }

    /** 每行一个 `Name: value`，忽略空行与没有冒号的行。 */
    fun headers(raw: String): List<Pair<String, String>> {
        if (raw.isBlank()) return emptyList()
        val out = ArrayList<Pair<String, String>>()
        raw.split('\n').forEach { line ->
            val t = line.trim()
            if (t.isEmpty()) return@forEach
            val idx = t.indexOf(':')
            if (idx <= 0) {
                Logger.w(TAG, "自定义请求头缺冒号，已忽略：${t.take(40)}")
                return@forEach
            }
            val name = t.substring(0, idx).trim()
            val value = t.substring(idx + 1).trim()
            if (name.isNotEmpty()) out.add(name to value)
        }
        return out
    }

    fun extraBody(raw: String): JSONObject? {
        if (raw.isBlank()) return null
        return try {
            JSONObject(raw)
        } catch (e: Exception) {
            Logger.w(TAG, "附加请求体不是合法 JSON，已忽略：${e.message}")
            null
        }
    }

    /** 把附加请求体浅合并进目标对象，同名键由用户填写的值覆盖。 */
    fun merge(target: JSONObject, extra: JSONObject?) {
        if (extra == null) return
        val it = extra.keys()
        while (it.hasNext()) {
            val k = it.next()
            runCatching { target.put(k, extra.opt(k)) }
        }
    }

    /**
     * OpenAI 兼容协议的可选采样参数。
     * [temperature] 是调用方（角色设定）给的默认值，模型配置里填了就以模型为准。
     */
    fun applyOpenAi(body: JSONObject, model: Config.Model, temperature: Float) {
        body.put("temperature", doubleOrNull(model.temperature) ?: temperature.toDouble())
        doubleOrNull(model.topP)?.let { body.put("top_p", it) }
        doubleOrNull(model.presencePenalty)?.let { body.put("presence_penalty", it) }
        doubleOrNull(model.frequencyPenalty)?.let { body.put("frequency_penalty", it) }
        intOrNull(model.seed)?.let { body.put("seed", it) }
        words(model.stop).takeIf { it.isNotEmpty() }?.let { body.put("stop", it) }
    }

    /** Anthropic 协议的可选采样参数；max_tokens 由调用方负责。 */
    fun applyAnthropic(body: MutableMap<String, Any?>, model: Config.Model, temperature: Double) {
        body["temperature"] = doubleOrNull(model.temperature) ?: temperature
        doubleOrNull(model.topP)?.let { body["top_p"] = it }
        intOrNull(model.topK)?.let { body["top_k"] = it }
        words(model.stop).takeIf { it.isNotEmpty() }?.let { body["stop_sequences"] = it }
    }

    fun anthropicVersion(model: Config.Model, fallback: String): String =
        model.anthropicVersion.trim().ifEmpty { fallback }
}
