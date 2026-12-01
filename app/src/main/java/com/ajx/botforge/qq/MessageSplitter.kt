package com.ajx.botforge.qq

object MessageSplitter {

    const val DEFAULT_LIMIT = 1200

    /** 被动分段：一条回复太长就按句断开，像人打字那样分几条发出去。 */
    const val NATURAL_LIMIT = 60

    const val NATURAL_MAX_PARTS = 4

    private val SENTENCE_END = charArrayOf('。', '！', '？', '；', '…', '\n')

    private val BREAKERS = listOf("\n", "。", "！", "？", "；", " ")

    fun splitNatural(
        text: String,
        limit: Int = NATURAL_LIMIT,
        maxParts: Int = NATURAL_MAX_PARTS
    ): List<String> {
        val src = text.trim()
        if (src.isEmpty()) return listOf(text)
        if (src.length <= limit) return listOf(src)
        val parts = mutableListOf<String>()
        val sb = StringBuilder()
        for (ch in src) {
            sb.append(ch)
            if (sb.length >= limit && SENTENCE_END.contains(ch)) {
                val piece = sb.toString().trim()
                if (piece.isNotEmpty()) parts.add(piece)
                sb.setLength(0)
            }
        }
        val rest = sb.toString().trim()
        if (rest.isNotEmpty()) parts.add(rest)
        if (parts.size <= maxParts) return parts
        return parts.take(maxParts - 1) + parts.drop(maxParts - 1).joinToString("")
    }

    fun split(text: String, limit: Int = DEFAULT_LIMIT): List<String> {
        if (text.length <= limit) return listOf(text)
        val out = mutableListOf<String>()
        var rest = text
        while (rest.length > limit) {
            var cut = -1
            for (p in BREAKERS) {
                val i = rest.lastIndexOf(p, limit)
                if (i > limit / 3) {
                    cut = i + 1
                    break
                }
            }
            if (cut <= 0) cut = limit
            out.add(rest.substring(0, cut).trim())
            rest = rest.substring(cut).trimStart()
        }
        if (rest.isNotEmpty()) out.add(rest)
        return out
    }
}