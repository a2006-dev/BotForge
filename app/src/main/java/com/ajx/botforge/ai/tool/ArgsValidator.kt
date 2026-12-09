package com.ajx.botforge.ai.tool

import org.json.JSONArray
import org.json.JSONObject

object ArgsValidator {

    const val SUBSET_ID = "botforge-tool-args/1"

    private val SUPPORTED_TYPES =
        listOf("string", "number", "integer", "boolean", "object", "array")

    private const val PREVIEW_MAX = 40

    private const val SRC_PREVIEW_MAX = 200
    private const val ENUM_MAX = 6
    private const val DEPTH_MAX = 8

    data class Violation(
        val field: String,
        val expected: String,
        val actual: String
    )

    sealed class Gate {
        data class Pass(val args: JSONObject) : Gate()
        data class BadJson(val error: String) : Gate()
        data class Mismatch(val violation: Violation) : Gate()
    }

    fun inspect(schema: JSONObject, rawArgs: String): Gate {
        val args = ArgsRepair.parse(rawArgs)
            ?: return Gate.BadJson(badJsonDetail(rawArgs))
        val violation = validate(schema, args)
        return if (violation == null) Gate.Pass(args) else Gate.Mismatch(violation)
    }

    fun parseArgs(rawArgs: String): JSONObject? = ArgsRepair.parse(rawArgs)

    fun badJsonDetail(rawArgs: String): String {
        if (rawArgs.isBlank()) return "NotJSON"
        val keys = ArgsRepair.textualKeys(rawArgs)
        val seen = if (keys.isEmpty()) "没识别出字段名" else "能认出的字段 " + keys.joinToString()
        return seen + "；原文 " + rawArgs.take(SRC_PREVIEW_MAX)
    }

    fun parseSchema(raw: String): JSONObject? = try {
        JSONObject(raw)
    } catch (e: Exception) {
        null
    }

    fun validate(schema: JSONObject, args: JSONObject): Violation? =
        checkObject(schema, args, "", 0)

    fun declarationProblem(schema: JSONObject): String? {
        val root = typeList(schema)
        if (root.isNotEmpty() && !root.contains("object")) {
            return "根节点 type 必须是 object"
        }
        return nodeProblem(schema, "根节点", 0)
    }

    private fun checkObject(schema: JSONObject, args: JSONObject, path: String, depth: Int): Violation? {
        if (depth > DEPTH_MAX) return null
        val required = schema.optJSONArray("required")
        if (required != null) {
            for (i in 0 until required.length()) {
                val key = required.optString(i, "")
                if (key.isEmpty()) continue
                if (!args.has(key) || args.isNull(key)) {
                    return Violation(child(path, key), "必填字段存在", "缺失")
                }
            }
        }
        val props = schema.optJSONObject("properties")
        val extra = schema.opt("additionalProperties")
        val allowExtra = if (extra is Boolean) extra else true
        val keys = args.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val raw = args.opt(key)
            if (raw == null || raw == JSONObject.NULL) continue
            val propSchema = props?.optJSONObject(key)
            if (propSchema == null) {
                if (!allowExtra) {
                    return Violation(
                        child(path, key),
                        "已声明字段之一（additionalProperties=false）",
                        describe(raw)
                    )
                }
                continue
            }
            val v = checkValue(propSchema, raw, child(path, key), depth + 1)
            if (v != null) return v
        }
        return null
    }

    private fun checkValue(schema: JSONObject, value: Any, path: String, depth: Int): Violation? {
        if (depth > DEPTH_MAX) return null
        val types = typeList(schema).filter { SUPPORTED_TYPES.contains(it) }
        if (types.isNotEmpty() && types.none { matchesType(it, value) }) {
            return Violation(path, typeLabel(types), describe(value))
        }
        val enums = schema.optJSONArray("enum")
        if (enums != null && enums.length() > 0) {
            var hit = false
            for (i in 0 until enums.length()) {
                if (sameValue(enums.opt(i), value)) {
                    hit = true
                    break
                }
            }
            if (!hit) {
                return Violation(path, "取值属于 " + enumLabel(enums), describe(value))
            }
        }
        if (value is Number) {
            val d = value.toDouble()
            val min = schema.optDouble("minimum", Double.NaN)
            if (!min.isNaN() && d < min) {
                return Violation(path, "不小于 " + numText(min), numText(d))
            }
            val max = schema.optDouble("maximum", Double.NaN)
            if (!max.isNaN() && d > max) {
                return Violation(path, "不大于 " + numText(max), numText(d))
            }
        }
        if (value is String) {
            val minLen = schema.optInt("minLength", -1)
            if (minLen >= 0 && value.length < minLen) {
                return Violation(
                    path,
                    "长度不少于 $minLen",
                    "长度 ${value.length}：" + describe(value)
                )
            }
            val maxLen = schema.optInt("maxLength", -1)
            if (maxLen >= 0 && value.length > maxLen) {
                return Violation(
                    path,
                    "长度不超过 $maxLen",
                    "长度 ${value.length}：" + describe(value)
                )
            }
        }
        if (value is JSONObject) {
            val v = checkObject(schema, value, path, depth + 1)
            if (v != null) return v
        }
        if (value is JSONArray) {
            val itemSchema = schema.optJSONObject("items")
            if (itemSchema != null) {
                for (i in 0 until value.length()) {
                    val item = value.opt(i)
                    if (item == null || item == JSONObject.NULL) continue
                    val v = checkValue(itemSchema, item, "$path[$i]", depth + 1)
                    if (v != null) return v
                }
            }
        }
        return null
    }

    private fun nodeProblem(schema: JSONObject, where: String, depth: Int): String? {
        if (depth > DEPTH_MAX) return null
        for (t in typeList(schema)) {
            if (!SUPPORTED_TYPES.contains(t)) {
                return "$where 的 type「$t」不在支持范围内（${SUPPORTED_TYPES.joinToString("/")}）"
            }
        }
        val rawProps = schema.opt("properties")
        if (rawProps != null && rawProps != JSONObject.NULL) {
            if (rawProps !is JSONObject) return "$where 的 properties 必须是对象"
            val keys = rawProps.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val sub = rawProps.optJSONObject(key)
                    ?: return "$where.properties.$key 必须是对象"
                val problem = nodeProblem(sub, "$where.properties.$key", depth + 1)
                if (problem != null) return problem
            }
        }
        val rawRequired = schema.opt("required")
        if (rawRequired != null && rawRequired != JSONObject.NULL) {
            if (rawRequired !is JSONArray) return "$where 的 required 必须是字符串数组"
            for (i in 0 until rawRequired.length()) {
                if (rawRequired.opt(i) !is String) {
                    return "$where.required 第 ${i + 1} 项不是字符串"
                }
            }
        }
        val rawItems = schema.opt("items")
        if (rawItems != null && rawItems != JSONObject.NULL) {
            if (rawItems !is JSONObject) return "$where 的 items 必须是对象"
            val problem = nodeProblem(rawItems, "$where.items", depth + 1)
            if (problem != null) return problem
        }
        val rawExtra = schema.opt("additionalProperties")
        if (rawExtra != null && rawExtra != JSONObject.NULL &&
            rawExtra !is Boolean && rawExtra !is JSONObject
        ) {
            return "$where 的 additionalProperties 必须是布尔值或对象"
        }
        return null
    }

    private fun typeList(schema: JSONObject): List<String> {
        val raw = schema.opt("type")
        if (raw is String) {
            val t = raw.trim().lowercase()
            return if (t.isEmpty()) emptyList() else listOf(t)
        }
        if (raw is JSONArray) {
            val out = ArrayList<String>(raw.length())
            for (i in 0 until raw.length()) {
                val t = raw.optString(i, "").trim().lowercase()
                if (t.isNotEmpty()) out.add(t)
            }
            return out
        }
        return emptyList()
    }

    private fun matchesType(type: String, value: Any): Boolean = when (type) {
        "string" -> value is String
        "number" -> value is Number
        "integer" -> value is Number && value.toDouble() % 1.0 == 0.0
        "boolean" -> value is Boolean
        "object" -> value is JSONObject
        "array" -> value is JSONArray
        else -> true
    }

    private fun typeLabel(types: List<String>): String =
        types.joinToString(" 或 ") { typeName(it) }

    private fun typeName(type: String): String = when (type) {
        "string" -> "字符串"
        "number" -> "数值"
        "integer" -> "整数"
        "boolean" -> "布尔值"
        "object" -> "对象"
        "array" -> "数组"
        else -> type
    }

    private fun sameValue(a: Any?, b: Any?): Boolean {
        if (a == null || a == JSONObject.NULL) return b == null || b == JSONObject.NULL
        if (b == null || b == JSONObject.NULL) return false
        if (a is Number && b is Number) return a.toDouble() == b.toDouble()
        if (a is Boolean && b is Boolean) return a == b
        if (a is String && b is String) return a == b
        return a.toString() == b.toString()
    }

    private fun enumLabel(enums: JSONArray): String {
        val out = ArrayList<String>(enums.length())
        for (i in 0 until enums.length()) {
            if (i >= ENUM_MAX) {
                out.add("…")
                break
            }
            val v = enums.opt(i)
            out.add(if (v is String) v else if (v == null) "null" else v.toString())
        }
        return out.joinToString("、")
    }

    private fun describe(value: Any): String = when (value) {
        is String -> "字符串「" + preview(value) + "」"
        is Number -> "数值 " + value.toString()
        is Boolean -> "布尔值 " + value.toString()
        is JSONObject -> "对象"
        is JSONArray -> "数组（${value.length()} 项）"
        else -> value.javaClass.simpleName
    }

    private fun preview(s: String): String =
        if (s.length <= PREVIEW_MAX) s else s.take(PREVIEW_MAX) + "…"

    private fun numText(v: Double): String =
        if (v % 1.0 == 0.0 && v > -1.0e18 && v < 1.0e18) v.toLong().toString() else v.toString()

    private fun child(path: String, key: String): String =
        if (path.isEmpty()) key else "$path.$key"
}