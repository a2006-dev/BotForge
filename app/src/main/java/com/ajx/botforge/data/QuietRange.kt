package com.ajx.botforge.data

/**
 * 静音时段。写法固定为 "HH:mm-HH:mm"，允许跨零点（22:00-07:00）。
 * 空串表示不静音。写坏了按“不静音”处理，UI 上用 [problem] 提示。
 */
object QuietRange {

    private fun clock(text: String): Int? {
        val parts = text.trim().split(':')
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    private fun parse(raw: String): IntArray? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        val sep = text.indexOfFirst { it == '-' || it == '~' || it == '—' }
        if (sep <= 0 || sep >= text.length - 1) return null
        val start = clock(text.substring(0, sep)) ?: return null
        val end = clock(text.substring(sep + 1)) ?: return null
        return intArrayOf(start, end)
    }

    fun isValid(raw: String): Boolean = raw.isBlank() || parse(raw) != null

    fun problem(raw: String): String? {
        if (raw.isBlank()) return null
        return if (parse(raw) == null) "要写成 22:00-07:00 这样，小时 0-23，分钟 00-59" else null
    }

    fun contains(raw: String, hour: Int, minute: Int): Boolean {
        if (raw.isBlank()) return false
        val r = parse(raw) ?: return false
        val now = hour * 60 + minute
        val start = r[0]
        val end = r[1]
        if (start == end) return false
        return if (start < end) now >= start && now < end else now >= start || now < end
    }

    fun minutesOf(raw: String): Int {
        val r = parse(raw) ?: return 0
        val start = r[0]
        val end = r[1]
        if (start == end) return 0
        return if (start < end) end - start else 24 * 60 - start + end
    }

    fun describe(raw: String): String {
        val mins = minutesOf(raw)
        if (mins <= 0) return ""
        val h = mins / 60
        val m = mins % 60
        val span = if (m == 0) "$h 小时" else "$h 小时 $m 分"
        return "每天静音 $span"
    }
}
