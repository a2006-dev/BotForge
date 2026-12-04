package com.ajx.botforge.ai.tool

import org.json.JSONArray
import org.json.JSONObject

object ArgsRepair {

    private val FENCE = Regex("```(?:json)?\\s*", RegexOption.IGNORE_CASE)
    private val FULLWIDTH_QUOTE = Regex("[“”]")

    fun repair(raw: String): String? {
        if (raw.isBlank()) return "{}"
        val base = strip(raw)
        candidates(base).forEach { c ->
            if (ok(c)) return c
        }
        return null
    }

    fun parse(raw: String): JSONObject? = repair(raw)?.let {
        runCatching { JSONObject(it) }.getOrNull()
    }

    fun forUpstream(raw: String): String =
        if (raw.isBlank()) "{}" else if (ok(raw)) raw else repair(raw) ?: "{}"

    private fun ok(s: String): Boolean = runCatching { JSONObject(s) }.isSuccess

    private fun strip(raw: String): String {
        var s = FENCE.replace(raw, "").trim()
        s = FULLWIDTH_QUOTE.replace(s, "\"")
        val start = s.indexOf('{')
        val end = s.lastIndexOf('}')
        if (start >= 0 && end > start) s = s.substring(start, end + 1)
        return s.trim()
    }

    private fun candidates(s: String): List<String> {
        val out = ArrayList<String>(6)
        out.add(s)
        var cur = s
        repeat(3) {
            cur = dropTrailingCommas(dropComments(cur))
            out.add(cur)
        }
        out.add(dropTrailingCommas(quoteBareKeys(toDoubleQuoted(s))))
        out.add(dropTrailingCommas(quoteBareKeys(toDoubleQuoted(dropComments(s)))))
        out.add(dropTrailingCommas(escapeBareNewlines(quoteBareKeys(toDoubleQuoted(dropComments(s))))))
        return out.filter { it.isNotBlank() }
    }

    private fun dropComments(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        var inStr = false
        while (i < s.length) {
            val c = s[i]
            if (inStr) {
                sb.append(c)
                if (c == '\\' && i + 1 < s.length) {
                    sb.append(s[i + 1])
                    i += 2
                    continue
                }
                if (c == '"') inStr = false
                i++
                continue
            }
            when {
                c == '"' -> {
                    inStr = true
                    sb.append(c)
                    i++
                }
                c == '/' && i + 1 < s.length && s[i + 1] == '/' -> {
                    while (i < s.length && s[i] != '\n') i++
                }
                c == '/' && i + 1 < s.length && s[i + 1] == '*' -> {
                    i += 2
                    while (i + 1 < s.length && !(s[i] == '*' && s[i + 1] == '/')) i++
                    i += 2
                }
                else -> {
                    sb.append(c)
                    i++
                }
            }
        }
        return sb.toString()
    }

    private fun dropTrailingCommas(s: String): String {
        val sb = StringBuilder(s.length)
        var inStr = false
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (inStr) {
                sb.append(c)
                if (c == '\\' && i + 1 < s.length) {
                    sb.append(s[i + 1])
                    i += 2
                    continue
                }
                if (c == '"') inStr = false
                i++
                continue
            }
            if (c == '"') {
                inStr = true
                sb.append(c)
                i++
                continue
            }
            if (c == ',') {
                var j = i + 1
                while (j < s.length && s[j].isWhitespace()) j++
                if (j < s.length && (s[j] == '}' || s[j] == ']')) {
                    i++
                    continue
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    private fun toDoubleQuoted(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\'') {
                val end = findClose(s, i + 1, '\'')
                if (end > i) {
                    val body = s.substring(i + 1, end)
                    sb.append('"').append(body.replace("\"", "\\\"")).append('"')
                    i = end + 1
                    continue
                }
            }
            if (c == '"') {
                sb.append(c)
                i++
                while (i < s.length) {
                    val d = s[i]
                    sb.append(d)
                    if (d == '\\' && i + 1 < s.length) {
                        sb.append(s[i + 1])
                        i += 2
                        continue
                    }
                    i++
                    if (d == '"') break
                }
                continue
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    private fun findClose(s: String, from: Int, quote: Char): Int {
        var i = from
        while (i < s.length) {
            if (s[i] == '\\') {
                i += 2
                continue
            }
            if (s[i] == quote) return i
            i++
        }
        return -1
    }

    private fun quoteBareKeys(s: String): String {
        val sb = StringBuilder(s.length + 16)
        var i = 0
        var inStr = false
        while (i < s.length) {
            val c = s[i]
            if (inStr) {
                sb.append(c)
                if (c == '\\' && i + 1 < s.length) {
                    sb.append(s[i + 1])
                    i += 2
                    continue
                }
                if (c == '"') inStr = false
                i++
                continue
            }
            if (c == '"') {
                inStr = true
                sb.append(c)
                i++
                continue
            }
            if ((c.isLetter() || c == '_') && !prevIsWord(s, i)) {
                var j = i
                while (j < s.length && (s[j].isLetterOrDigit() || s[j] == '_' || s[j] == '-')) j++
                var k = j
                while (k < s.length && s[k].isWhitespace()) k++
                if (k < s.length && s[k] == ':') {
                    sb.append('"').append(s, i, j).append('"')
                    i = j
                    continue
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    private fun prevIsWord(s: String, i: Int): Boolean {
        var k = i - 1
        while (k >= 0 && s[k].isWhitespace()) k--
        if (k < 0) return false
        val p = s[k]
        return p.isLetterOrDigit() || p == '_' || p == '"' || p == '-'
    }

    private fun escapeBareNewlines(s: String): String {
        val sb = StringBuilder(s.length + 8)
        var inStr = false
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (inStr) {
                if (c == '\\' && i + 1 < s.length) {
                    sb.append(c).append(s[i + 1])
                    i += 2
                    continue
                }
                if (c == '\n') {
                    sb.append("\\n")
                    i++
                    continue
                }
                if (c == '\r') {
                    i++
                    continue
                }
                if (c == '\t') {
                    sb.append("\\t")
                    i++
                    continue
                }
                sb.append(c)
                if (c == '"') inStr = false
                i++
                continue
            }
            if (c == '"') inStr = true
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    fun wrapText(key: String, value: String): String =
        JSONObject().put(key, value).toString()

    fun emptyArray(): JSONArray = JSONArray()
}
