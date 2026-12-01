package com.ajx.botforge.ai

import com.ajx.botforge.App
import com.ajx.botforge.ui.text.Txt
import java.io.File

object Mood {

    const val WORD_KIND = "开心"
    const val WORD_ANGRY = "生气"

    private val WORDS = listOf(
        "开心", "高兴", "兴奋", "嘿嘿", "害羞", "爱心",
        "嗯嗯", "打招呼", "疑问", "惊讶", "无语", "叹气",
        "困", "哭泣", "恼怒", "生气"
    )

    private val TAG_OPEN = Txt.MOOD_TAG_OPEN
    private val TAG_CLOSE = Txt.MOOD_TAG_CLOSE

    fun words(): List<String> = WORDS

    private fun dir(): File = File(App.instance.filesDir, "mood").apply { mkdirs() }

    private fun keyOf(botId: String, memKey: String): String =
        botId.replace('|', '_') + "@" + memKey.replace('|', '_')

    private fun fileOf(botId: String, memKey: String): File =
        File(dir(), keyOf(botId, memKey) + ".txt")

    fun load(botId: String, memKey: String): String {
        val f = fileOf(botId, memKey)
        if (!f.isFile) return ""
        return runCatching { f.readText().trim() }.getOrDefault("")
    }

    fun save(botId: String, memKey: String, mood: String) {
        val w = normalize(mood) ?: return
        val d = dir()
        if (!d.exists() && !d.mkdirs()) return
        runCatching { fileOf(botId, memKey).writeText(w) }
    }

    fun normalize(raw: String): String? {
        val t = raw.trim().trim('。', '，', ',', '.', '"', '\'').trim()
        if (t.isEmpty()) return null
        for (w in WORDS) {
            if (t == w) return w
        }
        for (w in WORDS) {
            if (t.contains(w)) return w
        }
        return if (t.length <= 6) t else null
    }

    data class Parsed(val text: String, val mood: String)

    fun extract(answer: String): Parsed {
        if (!answer.contains(TAG_OPEN)) return Parsed(answer, "")
        var mood = ""
        val text = StringBuilder(answer.length)
        var i = 0
        while (i < answer.length) {
            val open = answer.indexOf(TAG_OPEN, i)
            if (open < 0) {
                text.append(answer, i, answer.length)
                break
            }
            text.append(answer, i, open)
            val close = answer.indexOf(TAG_CLOSE, open + TAG_OPEN.length)
            if (close < 0) break
            if (mood.isEmpty()) {
                mood = normalize(answer.substring(open + TAG_OPEN.length, close)) ?: ""
            }
            i = close + TAG_CLOSE.length
        }
        return Parsed(text.toString().trim(), mood)
    }

    fun block(current: String): String {
        val sb = StringBuilder()
        sb.append(Txt.PROMPT_MOOD_OPEN).append('\n')
        sb.append(String.format(Txt.PROMPT_MOOD_WORDS_FMT, WORDS.joinToString("、")))
        sb.append('\n')
        if (current.isNotEmpty()) {
            sb.append(String.format(Txt.PROMPT_MOOD_CURRENT_FMT, current))
        } else {
            sb.append(Txt.PROMPT_MOOD_NONE)
        }
        sb.append('\n')
        sb.append(
            String.format(
                Txt.PROMPT_MOOD_TAG_FMT,
                TAG_OPEN, WORDS[0], TAG_CLOSE
            )
        )
        return sb.toString()
    }
}