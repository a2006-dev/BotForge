package com.ajx.botforge.ai

import com.ajx.botforge.App
import com.ajx.botforge.data.Logger
import com.ajx.botforge.ui.text.Txt
import java.io.File

object Mood {

    private val WORDS = listOf(
        "开心", "高兴", "兴奋", "嘿嘿", "害羞", "爱心",
        "嗯嗯", "打招呼", "疑问", "惊讶", "无语", "叹气",
        "困", "哭泣", "恼怒", "生气"
    )

    private val IMAGE_EXT = setOf("png", "jpg", "jpeg", "gif", "webp")

    private const val RECENT_MAX = 12
    private const val DEFAULT_PERCENT = 35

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
        dir()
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
                TAG_OPEN, TAG_CLOSE, TAG_OPEN, WORDS[0], TAG_CLOSE
            )
        )
        return sb.toString()
    }

    private fun libraryDirs(): List<File> {
        val out = ArrayList<File>(8)
        out.add(File("/sdcard/Pictures/表情包"))
        out.add(File("/sdcard/Pictures/表情包/picture"))
        out.add(File("/sdcard/Android/data/com.ajx.botforge/files/plugins/botforge-meme/picture"))
        out.add(File("/sdcard/Download/表情包"))
        out.add(File("/sdcard/表情包"))
        return out
    }

    /** 心情词直接当文件名关键词用，图名就是心情名（开心.png）。 */
    fun pickImage(mood: String): File? {
        if (mood.isEmpty()) return null
        for (d in libraryDirs()) {
            if (!d.isDirectory) continue
            val files = runCatching {
                d.listFiles { f -> f.isFile && f.extension.lowercase() in IMAGE_EXT }
                    ?.sortedBy { it.name }
                    .orEmpty()
            }.getOrDefault(emptyList())
            if (files.isEmpty()) continue
            val hit = files.filter { it.name.contains(mood, ignoreCase = true) }
            if (hit.isEmpty()) continue
            return avoidRecent(hit, mood)
        }
        return null
    }

    private fun avoidRecent(candidates: List<File>, mood: String): File {
        val recentFile = File(dir(), "recent_" + mood + ".txt")
        val recent = runCatching {
            if (!recentFile.isFile) emptyList() else recentFile.readLines().filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
        val fresh = candidates.filter { it.absolutePath !in recent }
        val pool = if (fresh.isEmpty()) candidates else fresh
        val picked = pool[(Math.random() * pool.size).toInt().coerceIn(0, pool.size - 1)]
        runCatching {
            recentFile.writeText(
                (recent + picked.absolutePath).takeLast(RECENT_MAX).joinToString("\n")
            )
        }
        return picked
    }

    /** 只有拿到了心情才考虑发图，并按概率稀疏发，免得每条回复都甩张图。 */
    fun shouldSend(mood: String): Boolean {
        if (mood.isEmpty()) return false
        return (Math.random() * 100).toInt() < DEFAULT_PERCENT
    }

    fun logPick(mood: String, file: File?) {
        if (file == null) {
            Logger.i("Mood", String.format(Txt.MOOD_LOG_PICK_MISS, mood))
        } else {
            Logger.i("Mood", String.format(Txt.MOOD_LOG_PICK_OK, mood, file.name))
        }
    }
}
