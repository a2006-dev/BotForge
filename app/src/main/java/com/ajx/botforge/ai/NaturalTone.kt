package com.ajx.botforge.ai

/**
 * 发送前的文字清洗：按规则去掉书面腔，只做机械可改的局部处理。
 * 规则与 botforge-detone 插件的 rules.json 同源，但只保留能安全自动改的几类：
 * 对举句（不是 A 而是 B）、总结升华收尾、句首连接词、套话起手。
 * 改不动、或清洗后比原文短一半以上时，一律保留原话。
 */
object NaturalTone {

    private val SENT_END = charArrayOf('。', '！', '？', '；', '!', '?', ';')

    /** 「不是 A，而是 B」→「B，不是 A」 */
    private val CONTRAST = Regex(
        "([^，,。；;！!？?\\s]{0,14})?(不是|并非)([^，,。；;！!？?]{1,25})[，,]?\\s*(?:而是|是)([^。；;！!？?]{1,40})"
    )

    private val FILLER = Regex(
        "(?:值得注意的是|值得一提的是|需要注意的是|不难发现|不难看出|众所周知|毋庸置疑|基于以上分析|由此可见|总的来说)[，,]?"
    )

    private val SUMMARY_WORDS = listOf(
        "总之", "总而言之", "总的来说", "说到底", "归根结底", "归根到底",
        "简而言之", "一言以蔽之", "综上所述", "由此可见"
    )

    private val BIG_WORDS = listOf(
        "一切", "未来", "人生", "世界", "意义", "价值", "成长", "希望", "美好", "都会"
    )

    private val CONNECTIVES = listOf(
        "首先", "其次", "再者", "再次", "此外", "另外", "同时", "最后", "另一方面", "一方面", "换言之"
    )

    private val DIGIT = Regex("[0-9０-９]")

    fun clean(text: String): String {
        val src = text.trim()
        if (src.isEmpty()) return text
        val out = StringBuilder()
        for (s in splitSentences(src)) {
            val kept = fixSentence(s) ?: continue
            out.append(kept)
        }
        val result = out.toString().trim()
        if (result.isEmpty()) return src
        // 长文本被删掉三分之二以上，说明规则误判，宁可保留原话；短句允许删掉整截套话
        if (src.length >= 30 && result.length * 3 < src.length) return src
        return result
    }

    /** 返回 null 表示整句是空话，直接删掉 */
    private fun fixSentence(raw: String): String? {
        var s = raw.trim()
        if (s.isEmpty()) return null

        // 1. 对举句
        repeat(3) {
            val next = CONTRAST.replace(s) { m -> contrastRepl(m) }
            if (next == s) return@repeat
            s = next
        }

        // 2. 总结升华：带大词又没具体数字的整句删掉，否则只去掉句首提示
        val summary = SUMMARY_WORDS.firstOrNull { s.contains(it) }
        if (summary != null) {
            val big = BIG_WORDS.any { s.contains(it) }
            if (big && !DIGIT.containsMatchIn(s)) return null
            s = s.replaceFirst(Regex("^\\s*" + Regex.escape(summary) + "[，,]?"), "").trim()
            if (s.isEmpty()) return null
        }

        // 3. 句首连接词（只处理带逗号的，避免误伤「同时在做两件事」）
        for (w in CONNECTIVES) {
            val re = Regex("^\\s*" + Regex.escape(w) + "[，,]\\s*")
            if (re.containsMatchIn(s)) {
                s = re.replace(s, "").trim()
                break
            }
        }

        // 4. 套话起手
        s = FILLER.replace(s, "").trimStart('，', ',', '；', ';', '：', ':', ' ')

        if (s.isEmpty()) return null
        return s
    }

    private fun contrastRepl(m: MatchResult): String {
        val prefix = m.groupValues[1].trim()
        val neg = m.groupValues[3].trim()
        val pos = m.groupValues[4].trim().trimEnd('，', ',', ' ')
        if (pos.isEmpty()) return m.value
        return if (prefix.isEmpty()) "$pos，不是$neg" else "${prefix}是$pos，不是$neg"
    }

    private fun splitSentences(line: String): List<String> {
        val out = mutableListOf<String>()
        val buf = StringBuilder()
        for (ch in line) {
            buf.append(ch)
            if (ch in SENT_END) {
                out.add(buf.toString())
                buf.clear()
            }
        }
        if (buf.isNotBlank()) out.add(buf.toString())
        return out
    }
}