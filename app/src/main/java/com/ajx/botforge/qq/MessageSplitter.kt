package com.ajx.botforge.qq

object MessageSplitter {

    const val DEFAULT_LIMIT = 1200

    private val BREAKERS = listOf("\n", "。", "！", "？", "；", " ")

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
