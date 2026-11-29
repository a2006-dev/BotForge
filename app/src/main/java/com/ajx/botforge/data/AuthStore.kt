package com.ajx.botforge.data

import android.content.SharedPreferences
import java.security.MessageDigest
import java.security.SecureRandom

object AuthStore {

    private const val KEY_OWNER = "auth_owner_openid"
    private const val KEY_OWNER_NAME = "auth_owner_name"
    private const val KEY_OWNER_AT = "auth_owner_at"
    private const val KEY_ADMINS = "auth_admins"
    private const val KEY_CODE = "auth_pending_code"
    private const val KEY_CODE_AT = "auth_pending_code_at"
    private const val KEY_CODE_BOT = "auth_pending_code_bot"

    const val CODE_TTL_MS = 5 * 60 * 1000L

    private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

    private lateinit var sp: SharedPreferences
    private val rnd = SecureRandom()

    fun init(prefs: SharedPreferences) {
        sp = prefs
    }

    val ownerOpenId: String
        get() = sp.getString(KEY_OWNER, "").orEmpty()

    val ownerName: String
        get() = sp.getString(KEY_OWNER_NAME, "").orEmpty()

    val ownerBoundAt: Long
        get() = sp.getLong(KEY_OWNER_AT, 0L)

    val hasOwner: Boolean get() = ownerOpenId.isNotEmpty()

    fun admins(): List<Admin> {
        val raw = sp.getString(KEY_ADMINS, "").orEmpty()
        if (raw.isEmpty()) return emptyList()
        return raw.split("\n").mapNotNull { line ->
            val parts = line.split("|")
            if (parts.isEmpty() || parts[0].isBlank()) null
            else Admin(
                openId = parts[0],
                scope = parts.getOrNull(1).orEmpty(),
                note = parts.getOrNull(2).orEmpty(),
                addedAt = parts.getOrNull(3)?.toLongOrNull() ?: 0L
            )
        }
    }

    data class Admin(
        val openId: String,

        val scope: String,
        val note: String = "",
        val addedAt: Long = 0L
    ) {
        val isGlobal: Boolean get() = scope.isEmpty()

        fun describe(): String = when {
            isGlobal -> "全局管理员"
            else -> "群管理员（限群 ${scope.take(8)}…）"
        }
    }

    private fun writeAdmins(list: List<Admin>) {
        val text = list.joinToString("\n") { a ->
            listOf(a.openId, a.scope, a.note.replace("\n", " "), a.addedAt.toString())
                .joinToString("|")
        }
        sp.edit().putString(KEY_ADMINS, text).apply()
    }

    fun addAdmin(admin: Admin): Result<Unit> {
        if (admin.openId.isBlank()) return Result.failure(IllegalArgumentException("openid 不能为空"))
        if (admin.openId == ownerOpenId) return Result.failure(IllegalArgumentException("该用户已是主人"))
        val list = admins().toMutableList()
        if (list.any { it.openId == admin.openId && it.scope == admin.scope }) {
            return Result.failure(IllegalArgumentException("该管理员已存在"))
        }
        list.add(admin.copy(addedAt = System.currentTimeMillis()))
        writeAdmins(list)
        return Result.success(Unit)
    }

    fun removeAdmin(openId: String, scope: String): Boolean {
        val list = admins().toMutableList()
        val ok = list.removeAll { it.openId == openId && it.scope == scope }
        if (ok) writeAdmins(list)
        return ok
    }

    fun clearAdmins() {
        sp.edit().remove(KEY_ADMINS).apply()
    }

    enum class Role(val label: String, val level: Int) {
        USER("普通用户", 0),
        ADMIN("管理员", 1),
        OWNER("主人", 2)
    }

    fun roleOf(userOpenId: String, groupOpenId: String): Role {
        if (userOpenId.isBlank()) return Role.USER
        if (userOpenId == ownerOpenId) return Role.OWNER
        val list = admins()

        val hit = list.any { a ->
            a.openId == userOpenId && (a.isGlobal || (groupOpenId.isNotEmpty() && a.scope == groupOpenId))
        }
        return if (hit) Role.ADMIN else Role.USER
    }

    fun isPrivileged(userOpenId: String, groupOpenId: String): Boolean =
        roleOf(userOpenId, groupOpenId).level >= Role.ADMIN.level

    fun isOwnerOnly(userOpenId: String): Boolean =
        userOpenId.isNotEmpty() && userOpenId == ownerOpenId

    data class PendingCode(
        val code: String,

        val botId: String,
        val createdAt: Long
    ) {
        fun remainMs(now: Long = System.currentTimeMillis()): Long =
            (createdAt + CODE_TTL_MS - now).coerceAtLeast(0L)

        fun isExpired(now: Long = System.currentTimeMillis()): Boolean = remainMs(now) == 0L
    }

    fun pendingCode(): PendingCode? {
        val code = sp.getString(KEY_CODE, "").orEmpty()
        if (code.isEmpty()) return null
        val at = sp.getLong(KEY_CODE_AT, 0L)
        val bot = sp.getString(KEY_CODE_BOT, "").orEmpty()
        val p = PendingCode(code, bot, at)
        if (p.isExpired()) {
            clearCode()
            return null
        }
        return p
    }

    fun generateCode(botId: String = ""): PendingCode {
        val sb = StringBuilder(8)
        repeat(8) {
            sb.append(ALPHABET[rnd.nextInt(ALPHABET.length)])
        }
        val p = PendingCode(sb.toString(), botId, System.currentTimeMillis())
        sp.edit()
            .putString(KEY_CODE, p.code)
            .putLong(KEY_CODE_AT, p.createdAt)
            .putString(KEY_CODE_BOT, p.botId)
            .apply()
        return p
    }

    fun clearCode() {
        sp.edit().remove(KEY_CODE).remove(KEY_CODE_AT).remove(KEY_CODE_BOT).apply()
    }

    fun consumeCode(input: String): Result<PendingCode> {
        val p = pendingCode() ?: return Result.failure(IllegalStateException("验证码已过期，请在 APP 里重新生成"))
        val a = normalize(input)
        if (a.isEmpty()) return Result.failure(IllegalArgumentException("请输入验证码"))
        if (a != normalize(p.code)) return Result.failure(IllegalArgumentException("验证码不正确"))
        clearCode()
        return Result.success(p)
    }

    private fun normalize(s: String): String =
        s.trim()
            .replace("　", "")
            .replace(" ", "")
            .uppercase()

    fun bindOwner(openId: String, name: String = ""): Result<Unit> {
        if (openId.isBlank()) return Result.failure(IllegalArgumentException("openid 不能为空"))
        if (hasOwner && ownerOpenId != openId) {
            return Result.failure(IllegalStateException("已存在主人，请先在 APP 里解除绑定"))
        }
        sp.edit()
            .putString(KEY_OWNER, openId)
            .putString(KEY_OWNER_NAME, name)
            .putLong(KEY_OWNER_AT, System.currentTimeMillis())
            .apply()
        return Result.success(Unit)
    }

    fun unbindOwner() {
        sp.edit()
            .remove(KEY_OWNER)
            .remove(KEY_OWNER_NAME)
            .remove(KEY_OWNER_AT)
            .apply()
    }

    fun bindCommand(code: String): String = "/绑定主人 " + code.trim().uppercase()

    fun mask(openId: String): String {
        if (openId.length <= 10) return openId
        return openId.take(4) + "…" + openId.takeLast(4)
    }

    fun shortHash(openId: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val d = md.digest(openId.toByteArray())
        return d.take(3).joinToString("") { "%02x".format(it) }
    }
}
