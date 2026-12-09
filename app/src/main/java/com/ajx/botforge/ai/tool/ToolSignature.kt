package com.ajx.botforge.ai.tool

import org.json.JSONObject

/**
 * 把工具 parameters（JSON Schema 子集）写成给模型看的两行：
 * 第一行字段名、类型、是否必填；第二行各字段的自然语言说明。
 * 只描述顶层字段，嵌套对象压成 object，避免 prompt 过长。
 */
object ToolSignature {
    private const val KEY_MAX = 6
    private const val ENUM_MAX = 4
    private const val NOTE_MAX = 80
    private const val NOTE_TOTAL_MAX = 300

    data class Part(val fields: String, val notes: String)

    fun of(parameters: JSONObject?): String {
        val p = parse(parameters)
        return if (p.notes.isBlank()) p.fields else p.fields + "｜" + p.notes
    }

    fun parse(parameters: JSONObject?): Part {
        val props = parameters?.optJSONObject("properties")
        if (props == null || props.length() == 0) return Part("无参数", "")
        val required = parameters.optJSONArray("required")
        val must = HashSet<String>()
        if (required != null) {
            for (i in 0 until required.length()) {
                required.optString(i, "").takeIf { it.isNotBlank() }?.let { must.add(it) }
            }
        }
        val keys = props.keys()
        val fields = ArrayList<String>()
        val notes = StringBuilder()
        while (keys.hasNext()) {
            val key = keys.next()
            if (fields.size >= KEY_MAX) {
                fields.add("…")
                break
            }
            val p = props.optJSONObject(key) ?: continue
            val type = p.optString("type").ifBlank { "any" }
            val sb = StringBuilder(key).append(':').append(type)
            sb.append(if (must.contains(key)) "必需" else "可选")
            val en = p.optJSONArray("enum")
            if (en != null && en.length() > 0) {
                val vs = ArrayList<String>()
                for (i in 0 until minOf(en.length(), ENUM_MAX)) vs.add(en.optString(i))
                sb.append('=').append(vs.joinToString("|"))
                if (en.length() > ENUM_MAX) sb.append("|…")
            }
            fields.add(sb.toString())
            val note = p.optString("description").replace(Regex("\\s+"), " ").trim()
            if (note.isNotEmpty() && notes.length < NOTE_TOTAL_MAX) {
                if (notes.isNotEmpty()) notes.append("；")
                notes.append(key).append('：').append(note.take(NOTE_MAX))
            }
        }
        return Part(fields.joinToString(", "), notes.toString())
    }
}
