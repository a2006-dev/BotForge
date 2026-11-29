package com.ajx.botforge.ai.tool
import java.security.SecureRandom
object AskGate {
    const val TTL_MS: Long = 60_000L
    const val CODE_LENGTH: Int = 6
    private const val ALPHABET: String = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    enum class Outcome {
        OK,
        INVALID,
        FOREIGN,
    }
    data class Pending(
        val code: String,
        val pkgId: String,
        val toolName: String,
        val sessionKey: String,
        val argsDigest: String,
        val createdAt: Long,
        val expiresAt: Long,
        val attempts: Int,
    ) {
        fun remainingMs(now: Long): Long = (expiresAt - now).coerceAtLeast(0L)
    }
    private data class Key(val sessionKey: String, val pkgId: String, val toolName: String)
    private val lock = Any()
    private val pendingByCode = HashMap<String, Pending>()
    private val codeByKey = HashMap<Key, String>()
    private val attemptsByKey = HashMap<Key, Int>()
    private val granted = HashSet<Key>()
    private val denied = HashSet<Key>()
    private val sessionScope = ThreadLocal<String?>()
    private val rng: SecureRandom by lazy { SecureRandom() }
    @Volatile
    private var clock: () -> Long = { System.currentTimeMillis() }

    fun sessionKey(scene: String, userOpenId: String, groupOpenId: String): String {
        val owner = if (scene == "group") groupOpenId else userOpenId
        if (owner.isBlank()) return ""
        return scene + ":" + owner
    }
    fun <T> withSession(
        scene: String,
        userOpenId: String,
        groupOpenId: String,
        block: () -> T
    ): T {
        val prev = sessionScope.get()
        sessionScope.set(sessionKey(scene, userOpenId, groupOpenId))
        try {
            return block()
        } finally {
            if (prev == null) sessionScope.remove() else sessionScope.set(prev)
        }
    }
    fun currentSession(): String = sessionScope.get().orEmpty()

    fun useClock(now: () -> Long) {
        clock = now
    }
    fun useSystemClock() {
        clock = { System.currentTimeMillis() }
    }
    fun now(): Long = clock()

    fun request(pkgId: String, toolName: String, argsDigest: String): String {
        val session = currentSession()
        synchronized(lock) {
            val t = clock()
            pruneExpired(t)
            val key = Key(session, pkgId, toolName)
            codeByKey[key]?.let { dropCode(it) }
            val attempts = (attemptsByKey[key] ?: 0) + 1
            attemptsByKey[key] = attempts
            val code = newCode(t)
            pendingByCode[code] = Pending(
                code = code,
                pkgId = pkgId,
                toolName = toolName,
                sessionKey = session,
                argsDigest = argsDigest,
                createdAt = t,
                expiresAt = t + TTL_MS,
                attempts = attempts,
            )
            codeByKey[key] = code
            return code
        }
    }
    private fun newCode(t: Long): String {
        while (true) {
            val sb = StringBuilder(CODE_LENGTH)
            repeat(CODE_LENGTH) {
                sb.append(ALPHABET[rng.nextInt(ALPHABET.length)])
            }
            val code = sb.toString()
            val clash = pendingByCode[code]
            if (clash == null) return code
            if (clash.expiresAt <= t) {
                dropCode(code)
                return code
            }
        }
    }

    fun confirm(code: String, sessionKey: String): Outcome {
        val normalized = normalize(code)
        if (normalized.isEmpty()) return Outcome.INVALID
        if (sessionKey.isEmpty()) return Outcome.FOREIGN
        synchronized(lock) {
            pruneExpired(clock())
            val p = pendingByCode[normalized] ?: return Outcome.INVALID
            if (p.sessionKey != sessionKey) return Outcome.FOREIGN
            dropCode(normalized)
            val key = Key(p.sessionKey, p.pkgId, p.toolName)
            granted.add(key)
            denied.remove(key)
            attemptsByKey.remove(key)
            return Outcome.OK
        }
    }
    fun deny(code: String, sessionKey: String): Outcome {
        val normalized = normalize(code)
        if (normalized.isEmpty()) return Outcome.INVALID
        if (sessionKey.isEmpty()) return Outcome.FOREIGN
        synchronized(lock) {
            pruneExpired(clock())
            val p = pendingByCode[normalized] ?: return Outcome.INVALID
            if (p.sessionKey != sessionKey) return Outcome.FOREIGN
            dropCode(normalized)
            val key = Key(p.sessionKey, p.pkgId, p.toolName)
            granted.remove(key)
            denied.add(key)
            attemptsByKey.remove(key)
            return Outcome.OK
        }
    }

    fun isGranted(pkgId: String, toolName: String): Boolean {
        val session = currentSession()
        return synchronized(lock) { granted.contains(Key(session, pkgId, toolName)) }
    }
    fun wasDenied(pkgId: String, toolName: String): Boolean {
        val session = currentSession()
        return synchronized(lock) { denied.contains(Key(session, pkgId, toolName)) }
    }
    fun pending(code: String): Pending? {
        val normalized = normalize(code)
        if (normalized.isEmpty()) return null
        synchronized(lock) {
            pruneExpired(clock())
            return pendingByCode[normalized]
        }
    }
    fun latestCreatedSince(sinceMs: Long, sessionKey: String): Pending? {
        if (sessionKey.isEmpty()) return null
        synchronized(lock) {
            pruneExpired(clock())
            var best: Pending? = null
            for (p in pendingByCode.values) {
                if (p.sessionKey != sessionKey) continue
                if (p.createdAt < sinceMs) continue
                val cur = best
                if (cur == null || p.createdAt > cur.createdAt) best = p
            }
            return best
        }
    }
    fun pendingCount(): Int {
        synchronized(lock) {
            pruneExpired(clock())
            return pendingByCode.size
        }
    }

    fun revoke(sessionKey: String, pkgId: String, toolName: String) {
        synchronized(lock) { granted.remove(Key(sessionKey, pkgId, toolName)) }
    }
    fun reset() {
        sessionScope.remove()
        synchronized(lock) {
            pendingByCode.clear()
            codeByKey.clear()
            attemptsByKey.clear()
            granted.clear()
            denied.clear()
            clock = { System.currentTimeMillis() }
        }
    }
    private fun dropCode(code: String) {
        val p = pendingByCode.remove(code) ?: return
        val key = Key(p.sessionKey, p.pkgId, p.toolName)
        if (codeByKey[key] == code) codeByKey.remove(key)
    }
    private fun pruneExpired(t: Long) {
        if (pendingByCode.isEmpty()) return
        val stale = pendingByCode.values
            .filter { it.expiresAt <= t }
            .map { it.code }
        stale.forEach { dropCode(it) }
    }
    private fun normalize(input: String): String {
        val sb = StringBuilder(input.length)
        input.forEach { c ->
            when (c) {
                ' ', '\u3000', '\t', '\n', '\r', '-' -> Unit
                else -> sb.append(c)
            }
        }
        return sb.toString().uppercase()
    }
}
