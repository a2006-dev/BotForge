package com.ajx.botforge.ai

/**
 * 超长上下文的压缩器：把「更早的对话」折成一条可读摘要，而不是直接丢掉。
 *
 * 纯函数模块：不读文件、不碰 Context、不碰网络、不打日志，因此可以直接在 JVM 单测里跑。
 * [Memory] 只在写入超限时调用一次 [compact]，持久化仍由 [Memory] 自己负责。
 *
 * 摘要的可识别性靠「role 为 system 且 content 以 [SUMMARY_PREFIX] 开头」，
 * 二次压缩时只继承旧摘要的条目行，不重复套一层「这是压缩摘要」的壳。
 */
object MemoryCompactor {

    /** 压缩后保留的原文轮数，取 [Memory] 上限的一半（120 / 2） */
    const val KEEP_TURNS = 60

    /** 摘要正文的长度上限：压缩完不该比原文还占 token */
    const val MAX_SUMMARY_CHARS = 2000

    /** 摘要 turn 的固定前缀，用来识别「这条已经是摘要」 */
    const val SUMMARY_PREFIX = "[压缩摘要]"

    /** 摘要 turn 的角色：它不是任何一方说的话 */
    private const val SUMMARY_ROLE = "system"

    /** 每条条目里保留的正文字数，超出加省略号 */
    private const val ENTRY_PREVIEW = 60

    /** 给「（更早的 N 条已省略）」这一行预留的长度 */
    private const val OMITTED_TAIL_RESERVE = 32

    private const val OMITTED_PREFIX = "（更早的"

    /**
     * 把 [turns] 里的「更早部分」压成一条 system 摘要，尾部 [keepTurns] 条原样保留。
     *
     * - `turns.size <= keepTurns`：返回入参的浅拷贝，内容与顺序完全不变（不改动入参）
     * - 否则：返回 `keepTurns + 1` 条，第 0 条是摘要，后面是原文尾部
     * - 摘要的 ts 取被压缩区间的最后一条，表示「概括到那个时刻为止」
     * - 若被压缩区间的第一条本身已是摘要，则继承它的条目行（不套娃）
     */
    fun compact(turns: List<Memory.Turn>, keepTurns: Int = KEEP_TURNS): List<Memory.Turn> {
        val keep = if (keepTurns < 0) 0 else keepTurns
        if (turns.size <= keep) return ArrayList(turns)

        val cut = turns.size - keep
        val head = turns.subList(0, cut)
        val tail = turns.subList(cut, turns.size)

        // 条目行按时间顺序累积：旧摘要的条目在前，本次压掉的轮次在后
        val entries = ArrayList<String>()
        var alreadyOmitted = 0
        for (t in head) {
            if (isSummary(t)) {
                val old = readSummary(t.content)
                entries.addAll(old.first)
                alreadyOmitted += old.second
            } else {
                entries.add(entryLine(t))
            }
        }

        val firstTs = head.first().ts
        val lastTs = head.last().ts
        val covered = entries.size + alreadyOmitted
        val header = buildHeader(covered, firstTs, lastTs)

        // 从最新的一条往回塞，保证「越早的轮次越先被省略」
        val allowed = MAX_SUMMARY_CHARS - header.length - OMITTED_TAIL_RESERVE
        var used = 0
        val keptLines = ArrayList<String>()
        for (i in entries.indices.reversed()) {
            val line = entries[i]
            if (used + line.length + 1 > allowed) break
            used += line.length + 1
            keptLines.add(line)
        }
        keptLines.reverse()

        val dropped = alreadyOmitted + (entries.size - keptLines.size)
        val body = StringBuilder(header)
        for (line in keptLines) body.append('\n').append(line)
        if (dropped > 0) {
            body.append('\n').append(OMITTED_PREFIX).append(' ').append(dropped).append(" 条已省略）")
        }

        val out = ArrayList<Memory.Turn>(tail.size + 1)
        out.add(Memory.Turn(SUMMARY_ROLE, body.toString(), lastTs))
        out.addAll(tail)
        return out
    }

    /** 已存在的一条摘要：条目行 + 被省略掉的条数 */
    private fun readSummary(content: String): Pair<List<String>, Int> {
        val entries = ArrayList<String>()
        var omitted = 0
        for (line in content.split('\n')) {
            if (line.startsWith("- ")) {
                entries.add(line)
            } else if (line.startsWith(OMITTED_PREFIX)) {
                omitted = digitsOf(line)
            }
        }
        return entries to omitted
    }

    /** 从「（更早的 12 条已省略）」里取回 12 */
    private fun digitsOf(line: String): Int {
        var acc = 0
        var seen = false
        for (ch in line) {
            if (ch in '0'..'9') {
                acc = acc * 10 + (ch - '0')
                seen = true
            } else if (seen) {
                break
            }
        }
        return acc
    }

    /** 判断某条 turn 是否已是本模块生成的摘要：role 为 system 且带固定前缀 */
    private fun isSummary(t: Memory.Turn): Boolean =
        t.role == SUMMARY_ROLE && t.content.startsWith(SUMMARY_PREFIX)

    /** 一条轮次压成一行：折叠换行、截断加省略号、角色用中文 */
    private fun entryLine(t: Memory.Turn): String {
        val flat = t.content.replace('\n', ' ').replace('\r', ' ').trim()
        val preview = if (flat.length > ENTRY_PREVIEW) flat.substring(0, ENTRY_PREVIEW) + "…" else flat
        return "- " + roleLabel(t.role) + "：" + preview
    }

    private fun roleLabel(role: String): String = when (role) {
        "user" -> "用户"
        "assistant" -> "助手"
        "system" -> "系统"
        else -> role.trim().ifEmpty { "其他" }
    }

    /**
     * 头部说明：这是压缩摘要、覆盖多少轮、时间范围。
     *
     * 时间一律用 epoch 毫秒差值手算，不引入任何日期格式化类（受限 API）。
     */
    private fun buildHeader(covered: Int, firstTs: Long, lastTs: Long): String {
        val span = if (lastTs > firstTs) lastTs - firstTs else 0L
        return SUMMARY_PREFIX + " 更早的 " + covered + " 轮对话已压缩，最后一条约 " +
            agoText(System.currentTimeMillis() - lastTs) + "（时间跨度约 " + spanText(span) + "）"
    }

    /** 距现在多久：刚刚 / N 分钟前 / N 小时前 / N 天前 */
    private fun agoText(diffMs: Long): String {
        val sec = secondsOf(diffMs)
        return when {
            sec < 60L -> "刚刚"
            sec < 3600L -> (sec / 60L).toString() + " 分钟前"
            sec < 86400L -> (sec / 3600L).toString() + " 小时前"
            else -> (sec / 86400L).toString() + " 天前"
        }
    }

    /** 覆盖了多长时间：不到 1 分钟 / N 分钟 / N 小时 / N 天 */
    private fun spanText(diffMs: Long): String {
        val sec = secondsOf(diffMs)
        return when {
            sec < 60L -> "不到 1 分钟"
            sec < 3600L -> (sec / 60L).toString() + " 分钟"
            sec < 86400L -> (sec / 3600L).toString() + " 小时"
            else -> (sec / 86400L).toString() + " 天"
        }
    }

    /** 未来时间戳（时钟回拨）按 0 处理，避免摘要里出现负数 */
    private fun secondsOf(diffMs: Long): Long = if (diffMs < 0L) 0L else diffMs / 1000L
}