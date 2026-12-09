package com.ajx.botforge.ai.tool

import org.json.JSONArray
import org.json.JSONObject

object ArgsRepair {
    private val FENCE = Regex("```(?:json)?", RegexOption.IGNORE_CASE)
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

    /**
     * 回传给上游的 arguments。
     * 修不好时返回 null，调用方保留模型原始串：不伪造一个看起来可用的对象，
     * 否则它会骗过校验、把真实参数藏起来。
     */
    fun forUpstream(raw: String): String? {
        if (raw.isBlank()) return "{}"
        if (ok(raw)) return raw
        return repair(raw)
    }

    /**
     * 修不好时回传给上游的合法占位 JSON。
     * 上游要求 arguments 必须是合法 JSON 对象，塞原串会让整轮请求 400；
     * 这个对象只用于回传，校验与执行一律用模型原始串。
     */
    fun unparsedPlaceholder(raw: String): String =
        runCatching {
            JSONObject()
                .put("__unparsed_args", raw.take(4000))
                .put("__error", "上面这个字段不是参数：本次调用的参数原文无法解析为 JSON，请按工具声明重新生成")
                .toString()
        }.getOrDefault("{}")

    fun repairable(raw: String): Boolean = raw.isBlank() || ok(raw) || repair(raw) != null

    fun textualKeys(raw: String): List<String> {
        val out = LinkedHashSet<String>()
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (!(c.isLetter() || c == '_')) {
                i++
                continue
            }
            var j = i
            while (j < raw.length) {
                val d = raw[j]
                if (!(d.isLetterOrDigit() || d == '_' || d == '-')) break
                j++
            }

            var k = j
            if (k < raw.length && (raw[k] == '"' || raw[k] == '\'')) k++
            while (k < raw.length && raw[k].isWhitespace()) k++
            val hasColon = k < raw.length && raw[k] == ':'
            if (hasColon) {
                k++
                while (k < raw.length && raw[k].isWhitespace()) k++
            }
            val looksKey = hasColon && k < raw.length && (
                raw[k] == '"' || raw[k] == '\'' || raw[k] == '{' || raw[k] == '[' ||
                    raw[k].isDigit() || raw[k] == '-' || raw[k] == 't' || raw[k] == 'f'
                )
            if (looksKey) {
                out.add(raw.substring(i, j))
                if (out.size >= 8) break
            }
            i = if (j > i) j else i + 1
        }
        return out.toList()
    }

    private fun ok(s: String): Boolean = runCatching { JSONObject(s) }.isSuccess

    private fun strip(raw: String): String {
        var s = FENCE.replace(raw, "").trim()
        s = FULLWIDTH_QUOTE.replace(s, "\"")
        val start = s.indexOf('{')
        if (start < 0) return s.trim()
        val end = matchEnd(s, start)
        // end < 0 说明括号没闭合，不能按最后一个 } 硬切，交给补齐候选处理
        return if (end > start) s.substring(start, end + 1).trim() else s.substring(start).trim()
    }

    /** 从 start 处的 { 开始做字符串感知的配对，返回与之配对的 } 下标；没闭合返回 -1。 */
    private fun matchEnd(s: String, start: Int): Int {
        var depth = 0
        var inStr = false
        var i = start
        while (i < s.length) {
            val c = s[i]
            if (inStr) {
                if (c == '\\' && i + 1 < s.length) {
                    i += 2
                    continue
                }
                if (c == '"') inStr = false
                i++
                continue
            }
            when (c) {
                '"' -> inStr = true
                '{', '[' -> depth++
                '}', ']' -> {
                    depth--
                    if (depth == 0) return i
                }
            }
            i++
        }
        return -1
    }

    /** 补齐模型漏掉的 } ] 和未闭合的字符串。 */
    private fun closeBrackets(s: String): String {
        val sb = StringBuilder(s.length + 8)
        val stack = ArrayList<Char>()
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
            when (c) {
                '"' -> {
                    inStr = true
                    sb.append(c)
                }
                '{' -> {
                    stack.add('}')
                    sb.append(c)
                }
                '[' -> {
                    stack.add(']')
                    sb.append(c)
                }
                '}', ']' -> {
                    if (stack.isNotEmpty() && stack[stack.size - 1] == c) stack.removeAt(stack.size - 1)
                    sb.append(c)
                }
                else -> sb.append(c)
            }
            i++
        }
        // 字符串本身没写完说明内容被截断，补了也是错的，按修不好处理
        if (inStr) return s
        while (stack.isNotEmpty()) sb.append(stack.removeAt(stack.size - 1))
        return sb.toString()
    }

    private fun candidates(s: String): List<String> {
        val out = ArrayList<String>(12)
        out.add(s)
        // 模型常漏掉结尾的 } 或 ]：先补齐，再走常规修补
        val closed = dropTrailingCommas(dropComments(closeBrackets(s)))
        if (closed != s) {
            out.add(closed)
            out.add(dropTrailingCommas(quoteBareKeys(closed)))
            out.add(dropTrailingCommas(quoteBareKeys(escapeBareNewlines(closed))))
            out.add(dropTrailingCommas(quoteBareKeys(toDoubleQuoted(closed))))
        }
        var cur = s
        repeat(3) {
            cur = dropTrailingCommas(dropComments(cur))
            out.add(cur)
        }

        val quoted = escapeInnerQuotes(s)
        out.add(dropTrailingCommas(quoteBareKeys(quoted)))
        out.add(dropTrailingCommas(quoteBareKeys(dropComments(quoted))))
        out.add(dropTrailingCommas(quoteBareKeys(escapeBareNewlines(dropComments(quoted)))))
        // 正则里的 \s \d 这类转义在 JSON 里非法，单独当一类候选补跑
        val legal = escapeIllegalEscapes(s)
        if (legal != s) {
            out.add(dropTrailingCommas(quoteBareKeys(legal)))
            out.add(dropTrailingCommas(quoteBareKeys(toDoubleQuoted(legal))))
            out.add(dropTrailingCommas(quoteBareKeys(escapeBareNewlines(toDoubleQuoted(legal)))))
        }
        out.add(dropTrailingCommas(quoteBareKeys(toDoubleQuoted(s))))
        out.add(
            dropTrailingCommas(
                quoteBareKeys(escapeBareNewlines(toDoubleQuoted(dropComments(s))))
            )
        )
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

    private fun escapeInnerQuotes(s: String): String {
        val sb = StringBuilder(s.length + 16)
        var inStr = false
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (!inStr) {
                if (c == '"') inStr = true
                sb.append(c)
                i++
                continue
            }
            if (c == '\\' && i + 1 < s.length) {
                sb.append(c).append(s[i + 1])
                i += 2
                continue
            }
            if (c == '"') {
                if (closesString(s, i + 1)) {
                    inStr = false
                    sb.append(c)
                } else {
                    sb.append('\\').append('"')
                }
                i++
                continue
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    /**
     * 把 JSON 不承认的转义（如正则的 \s \d \w）改成字面量反斜杠，语义不变。
     * 模型常把 shell 里的正则原样写进 JSON 字符串，Py 系项目靠 json-repair 的容错兜底，
     * 这里只处理引号内、确定非法的单个转义，合法转义原样保留。
     */
    private fun escapeIllegalEscapes(s: String): String {
        val sb = StringBuilder(s.length + 16)
        var inStr = false
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (!inStr) {
                if (c == '"') inStr = true
                sb.append(c)
                i++
                continue
            }
            if (c == '\\' && i + 1 < s.length) {
                val n = s[i + 1]
                when {
                    n == '\\' || n == '"' || n == '/' || n == 'b' || n == 'f' ||
                        n == 'n' || n == 'r' || n == 't' -> {
                        sb.append(c).append(n)
                        i += 2
                    }
                    n == 'u' && i + 6 <= s.length && (2..5).all { k ->
                        s[i + k].isDigit() || s[i + k].lowercaseChar() in 'a'..'f'
                    } -> {
                        sb.append(s.substring(i, i + 6))
                        i += 6
                    }
                    else -> {
                        // JSON 里字面量反斜杠要写两个，否则等于原样输出，什么都没修
                        sb.append("\\\\").append(n)
                        i += 2
                    }
                }
                continue
            }
            if (c == '"') inStr = false
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    private fun closesString(s: String, from: Int): Boolean {
        var j = from
        while (j < s.length && s[j].isWhitespace()) j++
        if (j >= s.length) return true
        return when (s[j]) {
            ',', ':', '}', ']' -> true
            else -> false
        }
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
                    sb.append('\\').append('n')
                    i++
                    continue
                }
                if (c == '\r') {
                    i++
                    continue
                }
                if (c == '\t') {
                    sb.append('\\').append('t')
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
