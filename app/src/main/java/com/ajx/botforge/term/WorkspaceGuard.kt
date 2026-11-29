package com.ajx.botforge.term

object WorkspaceGuard {

    private val SAFE_DEV = setOf("/dev/null", "/dev/zero", "/dev/stdin", "/dev/stdout", "/dev/stderr")

    fun normalize(cmd: String, root: String): String? {
        val body = cmd.trim()
        if (body.isEmpty()) return null
        val base = normalizeRoot(root)
        var depth = 0

        for (seg in segments(body)) {
            val tokens = tokens(seg)
            if (tokens.isEmpty()) continue
            val headIdx = tokens.indexOfFirst { !isAssignment(it) }
            val head = if (headIdx >= 0) tokens[headIdx] else ""

            if (head == "cd" || head == "pushd") {
                if (tokens.size < 2) return null
                val dest = unquote(tokens.last())
                if (dest.isEmpty() || dest.startsWith("-") || dest.startsWith("~")) return null
                if (dest.startsWith("/")) {
                    depth = relativeDepth(dest, base) ?: return null
                } else {
                    depth = walkFrom(dest, depth) ?: return null
                }
                continue
            }

            for (tok in tokens) {
                val p = unquote(tok.substringAfter('=', tok))
                if (p.isEmpty()) continue
                if (p.startsWith("~")) return null
                if (p.startsWith("/")) {
                    if (p in SAFE_DEV) continue
                    if (relativeDepth(p, base) == null) return null
                } else if (p == ".." || p.contains('/')) {
                    walkFrom(p, depth) ?: return null
                }
            }
        }

        val q = Envelope.shellQuote(base)
        return "mkdir -p $q 2>/dev/null\n" +
            "cd $q || { echo \"[workspace-isolation] 无法进入 $base\" >&2; exit 1; }\n" +
            body
    }

    private fun normalizeRoot(root: String): String {
        val r = root.trim().ifEmpty { "/workspace" }
        val c = collapse(if (r.startsWith("/")) r else "/$r")
        return if (c.length > 1) c else "/"
    }

    private fun segments(cmd: String): List<String> =
        cmd.replace("\r\n", "\n").replace('\r', '\n')
            .split(Regex("[;&|\\n]+"))
            .filter { it.isNotBlank() }

    private fun tokens(seg: String): List<String> =
        seg.replace('<', ' ').replace('>', ' ')
            .replace('(', ' ').replace(')', ' ')
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }

    private fun isAssignment(tok: String): Boolean =
        Regex("^[A-Za-z_][A-Za-z0-9_]*=").containsMatchIn(tok)

    private fun unquote(s: String): String {
        val t = s.trim()
        return if (t.length >= 2 && (t.first() == '\'' || t.first() == '"') && t.last() == t.first())
            t.substring(1, t.length - 1)
        else t
    }

    private fun collapse(path: String): String {
        val out = ArrayList<String>()
        for (c in path.split('/')) {
            when (c) {
                "", "." -> Unit
                ".." -> if (out.isNotEmpty()) out.removeAt(out.size - 1)
                else -> out.add(c)
            }
        }
        return "/" + out.joinToString("/")
    }

    private fun relativeDepth(path: String, root: String): Int? {
        val p = collapse(if (path.startsWith("/")) path else "/$path")
        val r = collapse(root)
        if (r == "/") return 0
        if (p == r) return 0
        if (!p.startsWith("$r/")) return null
        return p.substring(r.length + 1).split('/').count { it.isNotEmpty() }
    }

    private fun walkFrom(path: String, from: Int): Int? {
        var d = from
        for (c in path.split('/')) {
            when (c) {
                "", "." -> Unit
                ".." -> {
                    d -= 1
                    if (d < 0) return null
                }
                else -> d += 1
            }
        }
        return d
    }
}