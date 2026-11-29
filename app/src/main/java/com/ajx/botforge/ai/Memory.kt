package com.ajx.botforge.ai

import android.content.Context
import com.ajx.botforge.data.Logger
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 轻量本地记忆：按 (botId, 会话key) 分文件存 JSON 数组
 * 超过 [MAX_TURNS] 时不丢弃最早的轮次，而是交给 [MemoryCompactor] 压成一条
 * system 摘要放在最前面，尾部保留最近 [MemoryCompactor.KEEP_TURNS] 条原文。
 */
object Memory {

    private const val MAX_TURNS = 120

    private fun dir(ctx: Context): File {
        val d = File(ctx.filesDir, "mem")
        if (!d.exists()) d.mkdirs()
        return d
    }

    private fun fileOf(ctx: Context, key: String): File {
        val safe = key.replace("[^a-zA-Z0-9_\\-]".toRegex(), "_")
        return File(dir(ctx), "$safe.json")
    }

    /** 只认 <key>.json 形式的普通文件；目录、隐藏文件、临时文件返回 null */
    private fun sessionKeyOf(f: File): String? {
        if (!f.isFile) return null
        val name = f.name
        if (name.startsWith(".")) return null
        if (!name.endsWith(".json")) return null
        val key = name.substring(0, name.length - ".json".length)
        if (key.isEmpty()) return null
        return key
    }

    data class Turn(val role: String, val content: String, val ts: Long)

    fun load(ctx: Context, key: String): MutableList<Turn> {
        val f = fileOf(ctx, key)
        if (!f.exists()) return mutableListOf()
        return try {
            val arr = JSONArray(f.readText())
            val list = mutableListOf<Turn>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(Turn(o.optString("role"), o.optString("content"), o.optLong("ts")))
            }
            list
        } catch (e: Exception) {
            Logger.w("Memory", "读取失败 ${f.name}: ${e.message}")
            mutableListOf()
        }
    }

    fun append(ctx: Context, key: String, role: String, content: String) {
        try {
            val list = load(ctx, key)
            list.add(Turn(role, content, System.currentTimeMillis()))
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

    /**
     * 删除会话里第 index 条（按 [load] 的顺序，0 为最早一条）。
     * 越界、会话不存在或读写失败返回 false；删空后直接移除该会话文件。
     */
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
                )
            }
            f.writeText(arr.toString())
            return true
        } catch (e: Exception) {
            Logger.w("Memory", "删除失败 $key: ${e.message}")
            return false
        }
    }

    /** 列出已存在的会话 key（取自文件名，已按 [fileOf] 的规则替换过特殊字符，不可逆） */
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

    /** 每个会话占用的字节数（即文件长度） */
    fun sessionBytes(ctx: Context): Map<String, Long> {
        val out = LinkedHashMap<String, Long>()
        val files = dir(ctx).listFiles() ?: return out
        for (f in files) {
            val key = sessionKeyOf(f)
            if (key != null) out[key] = f.length()
        }
        return out
    }

    /** 清空所有会话文件，保留 mem 目录本身 */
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

    /** 取最近 n 轮，返回 OpenAI 消息数组（不含 system） */
    fun recent(ctx: Context, key: String, n: Int): List<Turn> {
        val all = load(ctx, key)
        return if (all.size <= n) all else all.subList(all.size - n, all.size)
    }
}