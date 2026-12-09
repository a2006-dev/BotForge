package com.ajx.botforge.ai
import android.content.Context
import com.ajx.botforge.data.Logger
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
object Memory {
    private const val MAX_TURNS = 120

    /** 同一份记忆文件的读改写串行化：多个群/多轮同时追加会互相覆盖。 */
    private val fileLocks = java.util.concurrent.ConcurrentHashMap<String, Any>()

    private fun lockOf(key: String): Any =
        fileLocks.getOrPut(key) { Any() }
    private fun dir(ctx: Context): File {
        val d = File(ctx.filesDir, "mem")
        if (!d.exists()) d.mkdirs()
        return d
    }
    private fun fileOf(ctx: Context, key: String): File {
        val safe = key.replace("[^a-zA-Z0-9_\\-]".toRegex(), "_")
        return File(dir(ctx), "$safe.json")
    }
    private fun sessionKeyOf(f: File): String? {
        if (!f.isFile) return null
        val name = f.name
        if (name.startsWith(".")) return null
        if (!name.endsWith(".json")) return null
        val key = name.substring(0, name.length - ".json".length)
        if (key.isEmpty()) return null
        return key
    }
    data class Turn(
        val role: String,
        val content: String,
        val ts: Long,
        val speaker: String = ""
    )
    fun load(ctx: Context, key: String): MutableList<Turn> {
        val f = fileOf(ctx, key)
        if (!f.exists()) return mutableListOf()
        return try {
            val arr = JSONArray(f.readText())
            val list = mutableListOf<Turn>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    Turn(
                        o.optString("role"),
                        o.optString("content"),
                        o.optLong("ts"),
                        o.optString("speaker")
                    )
                )
            }
            list
        } catch (e: Exception) {
            Logger.w("Memory", "读取失败 ${f.name}: ${e.message}")
            mutableListOf()
        }
    }
    fun append(ctx: Context, key: String, role: String, content: String, speaker: String = "") {
        synchronized(lockOf(key)) { appendLocked(ctx, key, role, content, speaker) }
    }

    private fun appendLocked(
        ctx: Context,
        key: String,
        role: String,
        content: String,
        speaker: String
    ) {
        try {
            val list = load(ctx, key)
            list.add(Turn(role, content, System.currentTimeMillis(), speaker))
            if (list.size > MAX_TURNS) {
                val compacted = MemoryCompactor.compact(list, MemoryCompactor.KEEP_TURNS)
                list.clear()
                list.addAll(compacted)
            }
            val arr = JSONArray()
            list.forEach {
                arr.put(
                    JSONObject()
                        .put("role", it.role)
                        .put("content", it.content)
                        .put("ts", it.ts)
                        .put("speaker", it.speaker)
                )
            }
            fileOf(ctx, key).writeText(arr.toString())
        } catch (e: Exception) {
            Logger.w("Memory", "写入失败: ${e.message}")
        }
    }
    fun clear(ctx: Context, key: String) {
        try {
            fileOf(ctx, key).delete()
        } catch (_: Exception) {
        }
    }
    fun deleteTurn(ctx: Context, key: String, index: Int): Boolean {
        try {
            val f = fileOf(ctx, key)
            if (!f.exists()) return false
            val list = load(ctx, key)
            if (index < 0 || index >= list.size) return false
            list.removeAt(index)
            if (list.isEmpty()) {
                f.delete()
                return true
            }
            val arr = JSONArray()
            for (t in list) {
                arr.put(
                    JSONObject()
                        .put("role", t.role)
                        .put("content", t.content)
                        .put("ts", t.ts)
                        .put("speaker", t.speaker)
                )
            }
            f.writeText(arr.toString())
            return true
        } catch (e: Exception) {
            Logger.w("Memory", "删除失败 $key: ${e.message}")
            return false
        }
    }
    fun listSessions(ctx: Context): List<String> {
        val out = mutableListOf<String>()
        val files = dir(ctx).listFiles() ?: return out
        for (f in files) {
            val key = sessionKeyOf(f)
            if (key != null) out.add(key)
        }
        out.sort()
        return out
    }
    fun sessionBytes(ctx: Context): Map<String, Long> {
        val out = LinkedHashMap<String, Long>()
        val files = dir(ctx).listFiles() ?: return out
        for (f in files) {
            val key = sessionKeyOf(f)
            if (key != null) out[key] = f.length()
        }
        return out
    }
    fun clearAll(ctx: Context) {
        try {
            val files = dir(ctx).listFiles() ?: return
            for (f in files) {
                if (sessionKeyOf(f) != null) f.delete()
            }
        } catch (e: Exception) {
            Logger.w("Memory", "清空全部失败: ${e.message}")
        }
    }
    fun recent(ctx: Context, key: String, n: Int): List<Turn> {
        val all = load(ctx, key)
        return if (all.size <= n) all else all.subList(all.size - n, all.size)
    }
}
