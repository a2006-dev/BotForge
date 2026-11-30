package com.ajx.botforge.ai
object MemoryCompactor {
    const val KEEP_TURNS = 60
    const val MAX_SUMMARY_CHARS = 2000
    const val SUMMARY_PREFIX = "[压缩摘要]"
    private const val SUMMARY_ROLE = "system"
    private const val ENTRY_PREVIEW = 60
    private const val SPEAKER_MAX = 24
    private const val OMITTED_TAIL_RESERVE = 32
    private const val OMITTED_PREFIX = "（更早的"
    fun compact(turns: List<Memory.Turn>, keepTurns: Int = KEEP_TURNS): List<Memory.Turn> {
        val keep = if (keepTurns < 0) 0 else keepTurns
        if (turns.size <= keep) return ArrayList(turns)
        val cut = turns.size - keep
        val head = turns.subList(0, cut)
        val tail = turns.subList(cut, turns.size)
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
    private fun isSummary(t: Memory.Turn): Boolean =
        t.role == SUMMARY_ROLE && t.content.startsWith(SUMMARY_PREFIX)
    private fun entryLine(t: Memory.Turn): String {
        val flat = t.content.replace('\n', ' ').replace('\r', ' ').trim()
        val preview = if (flat.length > ENTRY_PREVIEW) flat.substring(0, ENTRY_PREVIEW) + "…" else flat
        return "- " + tagOf(t) + "：" + preview
    }

    private fun tagOf(t: Memory.Turn): String {
        if (t.role != "user") return roleLabel(t.role)
        val name = t.speaker.replace('\n', ' ').replace('\r', ' ').trim()
        if (name.isEmpty()) return roleLabel(t.role)
        return if (name.length <= SPEAKER_MAX) name else name.substring(0, SPEAKER_MAX)
    }
    private fun roleLabel(role: String): String = when (role) {
        "user" -> "用户"
        "assistant" -> "助手"
        "system" -> "系统"
        else -> role.trim().ifEmpty { "其他" }
    }
    private fun buildHeader(covered: Int, firstTs: Long, lastTs: Long): String {
        val span = if (lastTs > firstTs) lastTs - firstTs else 0L
        return SUMMARY_PREFIX + " 更早的 " + covered + " 轮对话已压缩，最后一条约 " +
            agoText(System.currentTimeMillis() - lastTs) + "（时间跨度约 " + spanText(span) + "）"
    }
    private fun agoText(diffMs: Long): String {
        val sec = secondsOf(diffMs)
        return when {
            sec < 60L -> "刚刚"
            sec < 3600L -> (sec / 60L).toString() + " 分钟前"
            sec < 86400L -> (sec / 3600L).toString() + " 小时前"
            else -> (sec / 86400L).toString() + " 天前"
        }
    }
    private fun spanText(diffMs: Long): String {
        val sec = secondsOf(diffMs)
        return when {
            sec < 60L -> "不到 1 分钟"
            sec < 3600L -> (sec / 60L).toString() + " 分钟"
            sec < 86400L -> (sec / 3600L).toString() + " 小时"
            else -> (sec / 86400L).toString() + " 天"
        }
    }
    private fun secondsOf(diffMs: Long): Long = if (diffMs < 0L) 0L else diffMs / 1000L
}
