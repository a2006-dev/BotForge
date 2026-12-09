package com.ajx.botforge.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Logger {

    data class Line(val time: String, val level: Int, val text: String)

    /** 日志正文以 "[Tag] 消息" 开头，来源筛选直接取这个 Tag，不用改存储格式。 */
    fun sourceOf(text: String): String {
        if (!text.startsWith("[")) return ""
        val end = text.indexOf(']')
        if (end <= 1) return ""
        return text.substring(1, end)
    }

    private val SOURCE_CACHE = java.util.Collections.synchronizedMap(HashMap<String, List<String>>())

    fun sources(lines: List<Line>): List<String> {
        val key = lines.size.toString() + ":" + (lines.lastOrNull()?.text?.hashCode() ?: 0)
        SOURCE_CACHE[key]?.let { return it }
        val out = LinkedHashSet<String>()
        lines.forEach { out.add(sourceOf(it.text)) }
        val list = out.filter { it.isNotEmpty() }.sorted()
        if (SOURCE_CACHE.size > 8) SOURCE_CACHE.clear()
        SOURCE_CACHE[key] = list
        return list
    }

    private const val MAX = 600

    const val LEVEL_INFO = 0

    const val LEVEL_WARN = 1

    const val LEVEL_ERROR = 2
    private val buf = ArrayDeque<Line>()
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.CHINA)
    private val dayFmt = SimpleDateFormat("MM-dd", Locale.CHINA)

    @Volatile
    var listener: ((Line) -> Unit)? = null

    fun i(tag: String, msg: String) = add(LEVEL_INFO, tag, msg)
    fun w(tag: String, msg: String) = add(LEVEL_WARN, tag, msg)
    fun e(tag: String, msg: String) = add(LEVEL_ERROR, tag, msg)

    private fun add(level: Int, tag: String, msg: String) {
        val line = Line(fmt.format(Date()), level, "[$tag] $msg")
        synchronized(buf) {
            buf.addLast(line)
            while (buf.size > MAX) buf.removeFirst()
        }
        listener?.invoke(line)
        if (Config.logEnabled) {
            try {
                DiskLog.write(line)
            } catch (_: Throwable) {
            }
        }
    }

    fun snapshot(): List<Line> = synchronized(buf) { buf.toList() }

    fun clear() = synchronized(buf) { buf.clear() }

    internal fun stamp(): String = dayFmt.format(Date())
}
