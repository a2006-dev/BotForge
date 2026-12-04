package com.ajx.botforge.ai

object ProtocolLeak {

    private val MARKER = Regex("""</?\s*[|｜][^>\n]{0,80}>""")

    fun hit(text: String): Boolean = text.isNotEmpty() && MARKER.containsMatchIn(text)

    fun strip(text: String): String {
        if (!hit(text)) return text
        val marks = MARKER.findAll(text).toList()
        if (marks.isEmpty()) return text
        val head = text.substring(0, marks.first().range.first)
        val tail = text.substring(marks.last().range.last + 1)
        return (head + tail).trim()
    }
}
