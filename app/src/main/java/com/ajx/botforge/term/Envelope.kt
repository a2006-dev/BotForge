package com.ajx.botforge.term

object Envelope {

    const val READY_MARKER = "__BF_READY__"

    const val BEGIN_PREFIX = "__BF_BEGIN__:"
    const val END_PREFIX = "__BF_END__:"
    const val PID_PREFIX = "__BF_PID__:"

    const val MAX_OUTPUT_CHARS = 60_000

    fun build(command: String, token: String): String {
        val normalized = command.replace("\r\n", "\n").replace('\r', '\n')
        val heredoc = heredocTag(token)
        return buildString {
            append("printf '%s\\n' '").append(BEGIN_PREFIX).append(token).append("'\n")
            append("__bf_script=\"\${TMPDIR:-/tmp}/bf_").append(token).append(".sh\"\n")
            append("cat >\"\$__bf_script\" <<'").append(heredoc).append("'\n")
            append(normalized)
            if (!normalized.endsWith("\n")) append('\n')
            append(heredoc).append('\n')
            append("setsid /bin/bash --noprofile --norc \"\$__bf_script\" </dev/null &\n")
            append("__bf_pid=\$!\n")
            append("printf '%s:%s\\n' '").append(PID_PREFIX).append(token)
                .append("' \"\$__bf_pid\"\n")
            append("wait \"\$__bf_pid\"\n")
            append("__bf_rc=\$?\n")
            append("rm -f \"\$__bf_script\"\n")
            append("printf '%s:%s\\n' '").append(END_PREFIX).append(token)
                .append("' \"\$__bf_rc\"\n")
        }
    }

    fun heredocTag(token: String): String = "__BF_CMD_${token}__"

    data class Parsed(
        val finished: Boolean,
        val exitCode: Int?,
        val output: String
    )

    fun parse(raw: String, token: String): Parsed {
        val endRegex = Regex(Regex.escape(END_PREFIX + token) + ":(\\d+)")
        val endMatch = endRegex.find(raw)

        var out = raw
        out = out.replace(BEGIN_PREFIX + token, "")
        out = out.replace(Regex(Regex.escape(PID_PREFIX + token) + ":\\d+"), "")
        out = endRegex.replace(out, "")
        out = out.replace(READY_MARKER, "")

        val cleaned = out
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lines()
            .fold(mutableListOf<String>()) { acc, line ->
                if (line.isBlank() && acc.lastOrNull()?.isBlank() == true) acc
                else acc.add(line)
                acc
            }
            .dropWhile { it.isBlank() }
            .dropLastWhile { it.isBlank() }
            .joinToString("\n")
            .let {
                if (it.length > MAX_OUTPUT_CHARS) {
                    it.take(MAX_OUTPUT_CHARS) + "\n…（输出过长已截断）"
                } else it
            }

        return Parsed(
            finished = endMatch != null,
            exitCode = endMatch?.groupValues?.get(1)?.toIntOrNull(),
            output = cleaned
        )
    }

    fun withWorkdir(command: String, workdir: String?): String {
        if (workdir.isNullOrBlank()) return command.trim()
        return "cd ${shellQuote(workdir)} || exit 1\n${command.trim()}"
    }

    fun shellQuote(s: String): String = "'" + s.replace("'", "'\\''") + "'"
}