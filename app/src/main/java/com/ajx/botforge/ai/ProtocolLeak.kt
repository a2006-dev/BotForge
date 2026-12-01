package com.ajx.botforge.ai

/**
 * 有些上游把「工具调用」按纯文本协议吐在正文里（例如 `<|｜DSML｜|calls>`、`<|｜DSML｜|invoke name="x">`），
 * 这些不是给人看的话。发送前把整段协议内容剔掉，免得一串乱码发到聊天里。
 */
object ProtocolLeak {

    /** 形如 `<| ... |>` 的协议标记，含 `</｜｜invoke>` 这种闭合写法 */
    private val MARKER = Regex("""</?\s*[|｜][^>\n]{0,80}>""")

    fun hit(text: String): Boolean = text.isNotEmpty() && MARKER.containsMatchIn(text)

    /**
     * 第一个标记到最后一个标记之间全是协议数据，整段删掉，两侧的话保留。
     */
    fun strip(text: String): String {
        if (!hit(text)) return text
        val marks = MARKER.findAll(text).toList()
        if (marks.isEmpty()) return text
        val head = text.substring(0, marks.first().range.first)
        val tail = text.substring(marks.last().range.last + 1)
        return (head + tail).trim()
    }
}
