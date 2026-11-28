package com.ajx.botforge.qq

import com.ajx.botforge.App
import com.ajx.botforge.data.Logger
import java.io.File

/**
 * 待发媒体暂存箱。
 *
 * ## 为什么需要这个箱子
 *
 * [com.ajx.botforge.ai.tool.Tool] 的契约里只有「名字 + 描述 + 参数 + 执行」，
 * 工具实现拿不到 bot / scene / targetOpenId，也就发不了 QQ 消息。
 * 而工具（比如截图、生成图表、处理文件）确实会产出一个要交给用户的文件。
 *
 * 直接改 Tool 接口把会话上下文塞进去是不行的：那会让每个工具都得处理
 * bot / scene / openid，也会让工具在纯本地场景（试聊页、单测）里去发真实消息。
 *
 * 所以采用与 [com.ajx.botforge.ai.tool.AskGate] 相同的做法：工具层只把文件
 * 登记到这里就返回，消息层在 `reply()` 之后反查「本轮新增了什么」再真正发送。
 * 详见 [MessageHandler] 的 sendMediaIfAny。
 *
 * 注意这个箱子本身不发消息：它不碰 bot、不碰网络，只做「落到磁盘 + 排队」。
 * 因此 ai/tool 依赖它只是依赖一个暂存容器，不会把整条 QQ 发送链路拖进工具层。
 *
 * ## 为什么要过期清理
 *
 * QQ 的被动回复窗口是 5 分钟（同一 msg_id 下补发的消息必须在窗口内），
 * 过了窗口这条消息就发不出去了，留着文件只是白占磁盘。
 * 这里留 10 分钟余量再清，比窗口宽松，避免「刚过窗口一点点就被删」这种
 * 难以复现的排查困境。
 *
 * ## 为什么落在 cacheDir
 *
 * 文件的生命周期只有「工具产出 → 本轮回复后发出」这一段，发完就删。
 * 不需要持久化，也不该被用户当成自己的文件在文件管理器里看到；
 * cacheDir 正是这个语义，系统空间紧张时清掉也无所谓（过期条目本来就该清）。
 *
 * 线程模型：BotManager 用固定线程池跑消息，工具调用在各自的线程上，
 * 发送在消息线程上，两边会同时碰这个队列，所以所有读写都在同一把锁内。
 * 队列本身只有几项、临界区内没有网络 IO，因此不引入协程。
 */
object MediaOutbox {

    /** 待发条目的类型。决定消息层调用 sendImage 还是 sendFile。 */
    enum class Kind { IMAGE, FILE }

    /**
     * 一个待发条目。
     *
     * @param file 落盘后的实际文件，发送成功后由 [consume] 删除
     * @param kind 图片还是文件，决定走哪条发送链路
     * @param name 落盘后的文件名（已 sanitize），发送时作为对端看到的文件名
     * @param createdAt 登记时间。消息层用它和「本轮开始时间」比较，只发本轮新增的
     * @param note 工具给出的一句话说明，仅用于日志排查，不发给用户
     */
    data class Item(
        val file: File,
        val kind: Kind,
        val name: String,
        val createdAt: Long,
        val note: String,
    )

    /**
     * 条目保留时长：10 分钟。
     *
     * 被动回复窗口是 5 分钟，这里翻倍留余量 —— 既覆盖「回复慢一点」的正常情况，
     * 又不至于让发不出去的文件长期占着磁盘。
     */
    private const val TTL_MS: Long = 10 * 60 * 1000L

    /** 文件名最大长度，避免个别文件系统/接口对长名字报错 */
    private const val MAX_NAME = 120

    private val lock = Any()
    private val queue = ArrayList<Item>()

    /** 暂存目录：应用缓存下的 media_outbox。每次都现算，不缓存 File 对象 */
    private fun dir(): File = File(App.instance.cacheDir, "media_outbox")

    /**
     * 登记一个待发文件。
     *
     * 会先清过期条目，再把 bytes 写进暂存目录。文件名做了 sanitize
     * （去掉路径分隔符、控制字符，剥掉开头的点），所以调用方传
     * `../../etc/passwd` 也只会落成 `passwd`，不会逃出暂存目录。
     * 重名时在扩展名前加序号（`a.png` → `a-1.png`），避免互相覆盖。
     *
     * @return 实际落盘的文件名；写入失败返回 null
     */
    fun submit(bytes: ByteArray, fileName: String, kind: Kind, note: String = ""): String? {
        val now = System.currentTimeMillis()
        pruneExpired(now)
        val f = try {
            val d = dir()
            if (!d.exists() && !d.mkdirs()) {
                Logger.w("Media", "暂存目录创建失败: ${d.absolutePath}")
                return null
            }
            createUnique(d, sanitize(fileName))
        } catch (e: Exception) {
            // 目录算不出来（App context 未初始化）或建文件失败，都归到这里
            Logger.w("Media", "创建暂存文件失败: ${e.message}")
            return null
        }
        try {
            f.writeBytes(bytes)
        } catch (e: Exception) {
            Logger.w("Media", "写入暂存文件失败: ${e.message}")
            runCatching { f.delete() }
            return null
        }
        synchronized(lock) { queue.add(Item(f, kind, f.name, now, note)) }
        Logger.i("Media", "已登记待发文件 ${f.name}（${bytes.size} 字节）")
        return f.name
    }

    /**
     * 取登记时间不早于 [sinceMs] 的条目，按登记时间升序。
     *
     * 升序是为了让用户看到的顺序与工具产出的顺序一致（先截的图先发）。
     * 顺带清一次过期条目，避免没人消费时文件一直堆着。
     */
    fun pendingSince(sinceMs: Long): List<Item> {
        pruneExpired()
        synchronized(lock) {
            val out = ArrayList<Item>(queue.size)
            for (item in queue) {
                if (item.createdAt >= sinceMs) out.add(item)
            }
            out.sortBy { it.createdAt }
            return out
        }
    }

    /** 发送成功后调用：移出队列并删除文件。失败时不要调，让条目自然过期，便于排查。 */
    fun consume(item: Item) {
        synchronized(lock) { queue.remove(item) }
        runCatching { item.file.delete() }
    }

    /**
     * 清掉超过 [TTL_MS] 的条目（含文件）。
     *
     * 时间源可注入，方便排查时手工指定时刻；默认用系统时钟。
     */
    fun pruneExpired(nowMs: Long = System.currentTimeMillis()) {
        val dead = ArrayList<Item>()
        synchronized(lock) {
            val iter = queue.iterator()
            while (iter.hasNext()) {
                val item = iter.next()
                if (nowMs - item.createdAt > TTL_MS) {
                    iter.remove()
                    dead.add(item)
                }
            }
        }
        if (dead.isEmpty()) return
        for (item in dead) {
            runCatching { item.file.delete() }
        }
        Logger.i("Media", "清理过期待发文件 ${dead.size} 个")
    }

    /**
     * 创建一个不冲突的新文件并返回它。
     *
     * 用 [File.createNewFile] 而不是先 exists() 再写：后者在并发 submit 时
     * 两个线程可能同时看到「不存在」而选中同一个名字，后写的会把先写的覆盖掉。
     * createNewFile 是原子的，返回 false 就说明名字被别人抢先占了，换个序号再来。
     */
    private fun createUnique(d: File, name: String): File {
        val first = File(d, name)
        if (first.createNewFile()) return first
        val stem = name.substringBeforeLast('.', name)
        val ext = if (name.contains('.')) "." + name.substringAfterLast('.') else ""
        var i = 1
        while (i < 1000) {
            val f = File(d, "$stem-$i$ext")
            if (f.createNewFile()) return f
            i++
        }
        // 极端情况（同一名字被占了近千次）：退回时间戳，宁可名字难看也不覆盖别人的文件
        val last = File(d, "$stem-${System.currentTimeMillis()}$ext")
        if (!last.createNewFile()) throw IllegalStateException("无法创建暂存文件：${last.name}")
        return last
    }

    /**
     * 文件名清洗。
     *
     * 只保留字母、数字、点、减号、下划线，其余（路径分隔符、控制字符、
     * Windows 保留符号）统一换成下划线；再剥掉开头的点，防止落成 `..`
     * 或隐藏文件。全空的退化成 `file`。
     */
    private fun sanitize(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
        val sb = StringBuilder(base.length)
        for (ch in base) {
            val keep = ch.isLetterOrDigit() || ch == '.' || ch == '-' || ch == '_'
            sb.append(if (keep) ch else '_')
        }
        val stripped = sb.toString().trim().trimStart('.')
        val name = if (stripped.isEmpty()) "file" else stripped
        return if (name.length > MAX_NAME) name.take(MAX_NAME) else name
    }
}