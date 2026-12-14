package com.ajx.botforge.data

import com.ajx.botforge.qq.QqApi

/**
 * 把「小明」这类人话解析成 openid。
 *
 * 模型和用户都不会说 openid，只会说名字。这里统一处理三件事：
 * 1. 本地登记表按 备注 > 昵称 > 尾号 匹配；
 * 2. 本地查不到时，用群成员接口补一次昵称再查（该接口是内邀能力，可能失败）；
 * 3. 重名时不替用户选，把候选列出来。
 */
object MemberResolver {
    sealed class Result {
        data class Found(val memberOpenId: String, val display: String) : Result()

        /** 重名，调用方要问清楚是谁。 */
        data class Ambiguous(val candidates: List<String>) : Result()

        /** 找不到，或昵称接口不可用导致无从查找。 */
        data class Missing(val reason: String) : Result()
    }

    /** 昵称接口是否可用。未知时先试一次，失败后置 false，避免每个事件都打一次接口。 */
    @Volatile
    private var nickApiAvailable: Boolean? = null

    @Volatile
    private var nickApiReason: String = ""

    fun nickUnavailableReason(): String = nickApiReason

    fun isNickApiAvailable(): Boolean? = nickApiAvailable

    /**
     * 拉一次群成员昵称并写进登记表。
     * 失败不影响主流程，只是名字匹配会更依赖人工备注。
     */
    fun syncNicks(bot: Config.Bot, groupOpenId: String): Boolean {
        if (groupOpenId.isEmpty()) return false
        if (nickApiAvailable == false) return false
        var cursor = ""
        var pages = 0
        var wrote = 0
        while (pages < 20) {
            val r = runCatching { QqApi.listGroupMembers(bot, groupOpenId, cursor) }.getOrNull()
            if (r == null || !r.ok) {
                nickApiAvailable = false
                nickApiReason = r?.error?.takeIf { it.isNotBlank() }
                    ?: "获取群成员列表失败，昵称可能不完整。"
                return wrote > 0
            }
            nickApiAvailable = true
            val pairs = r.members
                .filter { it.second.isNotBlank() }
                .toMap()
            if (pairs.isNotEmpty()) {
                MemberRegistry.setNicks(bot.id, groupOpenId, pairs)
                wrote += pairs.size
            }
            cursor = r.nextCursor
            pages += 1
            if (cursor.isEmpty()) break
        }
        return wrote > 0
    }

    /**
     * 解析一个名字。
     *
     * @param allowSync 本地查不到时是否允许补一次昵称同步。事件热路径上传 false，
     *                  避免每条消息都打接口；用户显式要求操作某人时传 true。
     */
    fun resolve(
        bot: Config.Bot,
        groupOpenId: String,
        query: String,
        allowSync: Boolean = true
    ): Result {
        val q = query.trim()
        if (q.isEmpty()) return Result.Missing("没有给出要操作的人。")

        var hits = MemberRegistry.findByName(bot.id, groupOpenId, q)
        if (hits.isEmpty() && allowSync) {
            syncNicks(bot, groupOpenId)
            hits = MemberRegistry.findByName(bot.id, groupOpenId, q)
        }
        if (hits.isEmpty()) {
            val why = if (nickApiAvailable == false) {
                "在本地记录里没找到「$q」。$nickApiReason 可以让用户直接给 openid，或者先让人在本群发一条消息建立记录。"
            } else {
                "在本地记录里没找到「$q」。让人在本群发一条消息后就有了记录。"
            }
            return Result.Missing(why)
        }
        val distinct = hits.distinctBy { it.memberOpenId }
        if (distinct.size == 1) {
            val m = distinct[0]
            return Result.Found(m.memberOpenId, m.displayName())
        }
        return Result.Ambiguous(distinct.take(8).map { it.displayName() + "(" + it.shortId() + ")" })
    }

    /** 批量解析，用于「把 A 和 B 禁言」这种一次多人的情况。 */
    fun resolveMany(
        bot: Config.Bot,
        groupOpenId: String,
        names: List<String>
    ): Pair<List<String>, List<String>> {
        val ok = mutableListOf<String>()
        val bad = mutableListOf<String>()
        for (n in names) {
            when (val r = resolve(bot, groupOpenId, n, allowSync = true)) {
                is Result.Found -> ok.add(r.memberOpenId)
                is Result.Ambiguous -> bad.add("「$n」重名：" + r.candidates.joinToString("、"))
                is Result.Missing -> bad.add("「$n」找不到")
            }
        }
        return ok to bad
    }
}