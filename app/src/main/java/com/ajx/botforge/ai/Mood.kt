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
    private const val DEFAULT_PERCENT = 30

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
        // 只认词表里的词：模型有时回“恼”“有点困”这类不在表内的说法，
        // 放行会让心情文件里存下一个永远选不到图的值。
        return null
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
        sb.append(Txt.PROMPT_MOOD_NO_TAG)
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

    // 按上下文推断本轮心情：先看对方说了什么，再看自己回了什么
    private val CUES = listOf(
        // 被骂/被凶，优先看这个
        "生气" to listOf(
            "滚", "烦死", "闭嘴", "傻", "憨", "笨", "废物", "恶心", "讨厌",
            "妈的", "你他妈", "去死", "有病", "神经", "找死"
        ),
        "哭泣" to listOf(
            "哭", "难过", "委屈", "想死", "崩了", "撑不住", "心疼",
            "失恋", "被骂", "骂了", "批评", "不顺利", "不太", "很难", "好难",
            "删了", "删掉", "把你删", "卸载", "不要你", "走了", "离开", "再见"
        ),
        "恼怒" to listOf(
            "凭什么", "过分", "气死", "离谱", "无语死", "受不了",
            "凭什么啊", "不公平", "欺负"
        ),
        "叹气" to listOf(
            "唉", "算了", "没办法", "随缘", "好累", "没意思", "又搞砸"
        ),
        "害羞" to listOf(
            "喜欢你", "想你", "老婆", "亲亲", "么么", "宝宝", "抱抱",
            "爱你", "心动", "好可爱"
        ),
        "惊讶" to listOf(
            "居然", "竟然", "真的假的", "卧槽", "天呐", "不可能", "惊了", "不是吧"
        ),
        "困" to listOf("困", "睡了", "晚安", "熬夜", "没睡"),
        "无语" to listOf("服了", "无言", "呵呵", "真的会谢", "跟我没关系", "随你"),
        "嗯嗯" to listOf("嗯嗯", "嗯", "好", "可以", "行", "知道了", "收到", "好的呀")
    )

    // 正向/疑问放在后面，避免盖住上面的负面情绪
    private val POSITIVE_CUES = listOf(
        "兴奋" to listOf("啊啊啊", "冲了", "中奖", "赢了", "拿到", "终于", "太棒了", "激动"),
        "高兴" to listOf("舒服", "顺利", "挺好"),
        "开心" to listOf("哈哈", "笑死", "太好了", "开心", "好耶", "成功了", "过了", "通过"),
        "爱心" to listOf("谢谢", "爱你", "暖", "感谢", "好人", "贴心"),
        "疑问" to listOf("？", "?"),
        "打招呼" to listOf("在吗", "在么", "你好", "早上好", "嗨", "早")
    )

    private val REPLY_CUES = listOf(
        "生气" to listOf("别这样", "生气", "不许"),
        "害羞" to listOf("没啦", "别说了", "不要这么说", "有吗", "不用啦"),
        "哭泣" to listOf("对不起", "我难过", "舍不得", "别删"),
        "叹气" to listOf("好吧", "算了", "唉", "那好吧"),
        "嘿嘿" to listOf("嘿嘿", "嘿咻", "兮兮"),
        "兴奋" to listOf("太好了", "太开心", "好耶", "啊啊", "终于"),
        "无语" to listOf("真的无语", "服了", "无言以对"),
        "嗯嗯" to listOf("嗯嗯", "嗯", "好的", "知道了"),
        "开心" to listOf("开心", "好呀", "太好", "当然")
    )

    private fun scan(text: String, table: List<Pair<String, List<String>>>): String {
        if (text.isEmpty()) return ""
        for ((mood, keys) in table) {
            for (k in keys) {
                if (k.isEmpty()) continue
                if (text.contains(k, ignoreCase = true)) return mood
            }
        }
        return ""
    }

    /**
     * 从上下文里推断心情。
     * 顺序：对方这句话 -> 自己这轮回复 -> 都没有就沿用上一轮。
     */
    // 对方要走/要被删，这种时候不管回复里写了什么，都是难过
    private val FAREWELL = listOf(
        "删了", "删掉", "把你删", "卸载", "不要你", "离开", "再见", "不聊了", "走了"
    )

    /**
     * 用模型自己判一次：只发一次极短的请求，只要一个词，不占对话历史。
     * 失败就返回空，交给关键词兕底。
     */
    fun judgeByModel(
        model: com.ajx.botforge.data.Config.Model,
        userText: String,
        reply: String
    ): String {
        if (reply.isBlank()) return ""
        val sys = "你只需要判断说话的人此刻的心情。可选：" + WORDS.joinToString("、") +
            "。只输出其中一个词，不要标点，不要解释，不要其它任何字。"
        val ask = "对方说：" + userText.take(200) +
            "\n我回复：" + reply.take(200) +
            "\n我现在的心情是："
        val raw = runCatching {
            com.ajx.botforge.ai.ApiPool.chat(
                model, sys, emptyList<com.ajx.botforge.ai.AiEngine.Msg>(), ask, 0.2f, 12
            )
        }.getOrNull() ?: return ""
        // 模型常常回“恼”“有点困”“挺开心”这种表外说法，先按字面近似归一到词表，
        // 归不上就返回空，交给关键词兜底。
        return coerce(raw)
    }

    /** 把一段自由文本映射到 16 个心情词之一，映不上返回空。 */
    fun coerce(raw: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return ""
        normalize(t)?.let { return it }
        // 按语义从窄到宽归桶，前面命中就不往后走，避免“喜欢”被“喜”先吃成高兴。
        val rules: List<Pair<List<String>, String>> = listOf(
            listOf("害羞", "脸红", "不好意思") to "害羞",
            listOf("爱", "喜欢", "心动", "抱抱") to "爱心",
            listOf("哭", "难过", "伤心", "委屈", "失落") to "哭泣",
            listOf("生气", "恼", "烦", "愤怒", "讨厌") to "生气",
            listOf("无语", "服了", "无言") to "无语",
            listOf("叹气", "无奈", "唉") to "叹气",
            listOf("困", "累", "困倦", "睡") to "困",
            listOf("惊讶", "意外", "吃一惊", "震惊") to "惊讶",
            listOf("兴奋", "激动", "兴") to "兴奋",
            listOf("疑问", "疑惑", "好奇", "问") to "疑问",
            listOf("招呼", "嗨", "你好") to "打招呼",
            listOf("高兴", "开心", "喜", "乐", "笑") to "高兴",
            listOf("嘿嘿", "坏笑") to "嘿嘿",
            listOf("嗯") to "嗯嗯"
        )
        for ((keys, word) in rules) {
            for (k in keys) {
                if (t.contains(k)) return word
            }
        }
        return ""
    }

    fun infer(userText: String, reply: String): String {
        if (FAREWELL.any { userText.contains(it, ignoreCase = true) }) return "哭泣"
        // 先看自己这句回复：心情要对应“我刚说的话”，发图也是跟这句话走
        val fromReply = scan(reply, REPLY_CUES)
        if (fromReply.isNotEmpty()) return fromReply
        // 自己没表态，就看对方这句带来的情绪
        val negative = scan(userText, CUES)
        if (negative.isNotEmpty()) return negative
        val positive = scan(userText, POSITIVE_CUES)
        if (positive.isNotEmpty()) return positive
        // 没有任何信号就别猜：沿用上一轮会让心情永远卡死在某个值上
        return ""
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
