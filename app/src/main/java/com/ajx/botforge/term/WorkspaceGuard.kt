package com.ajx.botforge.term

/**
 * 容器 `/workspace` 隔离模式：把模型给的命令串包成「先 cd 到 root 再执行」，
 * 并在**字符串层面**拦掉明显的越界写法。
 *
 * ## 这不是沙箱
 *
 * 这里只做**字符串级防护**：按 shell 分隔符切段、按空白切词、把形如绝对路径的
 * token 与 root 比对。命令最终仍以同一身份、同一套挂载在容器里执行，没有任何
 * 内核级限制（没有 chroot、没有 mount namespace、没有 seccomp）。
 *
 * 因此**拦不住**下列手法，不要把它当安全边界：
 *  - 变量拼接：`X=/etc/passwd; cat $X`
 *  - 命令替换 / 子 shell：`cat $(echo L2V0Yy9wYXNzd2Q= | base64 -d)`
 *  - base64 等编码后再解码成路径，或写脚本文件再执行（脚本内容不经过本类）
 *  - `$IFS` 或引号拆词：`cat /etc${IFS}passwd`、`cat /e"tc"/passwd`
 *  - 路径藏在字符串参数里：`python3 -c "print(open('/e'+'tc/passwd').read())"`
 *  - 符号链接：`ln -s / /workspace/x && cat /workspace/x/etc/passwd`
 *  - 间接路径：`/proc/self/root/etc/passwd`、`/proc/1/root/...`、环境变量
 *  - 在容器内 `mount --bind /`、`chroot`、`unshare`、`nsenter`
 *  - 通过非绝对路径 token 表达的越界（`cat ~root/x`、通配符 `cat /<星>/passwd`）
 *
 * 它的价值只有一个：让模型默认在 root 里干活，把「手滑写到 /、/data、/system」
 * 变成一条明确的拒绝信息。真隔离要在 proot 参数或挂载上做，不在这一层。
 */
object WorkspaceGuard {

    /** 放行的设备节点。`2>/dev/null` 太常见，拦掉会让整个模式不可用。 */
    private val SAFE_DEV = setOf("/dev/null", "/dev/zero", "/dev/stdin", "/dev/stdout", "/dev/stderr")

    /**
     * 校验并包装命令。
     *
     * 落点固定为 root：包装串自己 cd，调用方传的 workdir 在隔离模式下不参与，
     * 否则「按 workdir 算层级、却在 root 执行」会让判定与实际落点不一致。
     *
     * @param cmd 模型下发的原始命令（可多行）
     * @param root 容器内的工作区根目录，所有绝对路径必须落在它下面
     * @return 包装后的命令；null 表示拒绝执行
     */
    fun normalize(cmd: String, root: String): String? {
        val body = cmd.trim()
        if (body.isEmpty()) return null
        val base = normalizeRoot(root)
        // 当前层级（相对 base）。起点就是 base 本身，即 0。
        var depth = 0

        for (seg in segments(body)) {
            val tokens = tokens(seg)
            if (tokens.isEmpty()) continue
            val headIdx = tokens.indexOfFirst { !isAssignment(it) }
            val head = if (headIdx >= 0) tokens[headIdx] else ""

            if (head == "cd" || head == "pushd") {
                // 裸 cd 会跳到 $HOME（容器里是 Termux 家目录），无法确认在 base 内 → 拒绝。
                // 目标取最后一个词：`cd -P /etc`、`cd -- /etc` 这类带选项的写法也覆盖。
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
                // 兼容 --file=/etc/passwd、FOO=/data 这类写法：取等号右边的路径
                val p = unquote(tok.substringAfter('=', tok))
                if (p.isEmpty()) continue
                if (p.startsWith("~")) return null
                if (p.startsWith("/")) {
                    if (p in SAFE_DEV) continue
                    if (relativeDepth(p, base) == null) return null
                } else if (p == ".." || p.contains('/')) {
                    // 相对路径逐段走：`../etc/passwd` 从 base 出发就已经出界，
                    // 用净层级算会得到 +1 而误放行，所以这里看的是中途最低点。
                    walkFrom(p, depth) ?: return null
                }
            }
        }

        // 先确保目录存在：默认的 /workspace 在容器里可能还不存在，直接 cd 会让
        // 每条命令都以 exit 1 失败，看起来像功能坏了。
        val q = Envelope.shellQuote(base)
        return "mkdir -p $q 2>/dev/null\n" +
            "cd $q || { echo \"[workspace-isolation] 无法进入 $base\" >&2; exit 1; }\n" +
            body
    }

    // ------------------------------------------------------------- 内部实现

    /** 归一化 root：补前导斜杠、折叠 . 与 ..、去掉尾部斜杠。 */
    private fun normalizeRoot(root: String): String {
        val r = root.trim().ifEmpty { "/workspace" }
        val c = collapse(if (r.startsWith("/")) r else "/$r")
        return if (c.length > 1) c else "/"
    }

    /** 按 shell 分隔符切段。引号内的分隔符也会被切开，只会让检查更严格。 */
    private fun segments(cmd: String): List<String> =
        cmd.replace("\r\n", "\n").replace('\r', '\n')
            .split(Regex("[;&|\\n]+"))
            .filter { it.isNotBlank() }

    /** 段内切词。重定向符和括号先换成空格，于是 `>/etc/x`、`$(cat /etc/y)` 也能被看到。 */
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

    /** 折叠 `.` / `..` / 重复斜杠，返回规范化的绝对路径。 */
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

    /** path 相对 root 的层级深度；在 root 之外返回 null。root 为 / 时一律 0。 */
    private fun relativeDepth(path: String, root: String): Int? {
        val p = collapse(if (path.startsWith("/")) path else "/$path")
        val r = collapse(root)
        if (r == "/") return 0
        if (p == r) return 0
        if (!p.startsWith("$r/")) return null
        return p.substring(r.length + 1).split('/').count { it.isNotEmpty() }
    }

    /**
     * 从 [from] 出发沿相对路径 [path] 逐段走，返回落点层级。
     *
     * 中途任何一步掉到 0 以下就返回 null —— 那一步已经跨出了 root，
     * 即使用 `..` 又走回来也不算安全（实际访问过就是访问过）。
     */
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