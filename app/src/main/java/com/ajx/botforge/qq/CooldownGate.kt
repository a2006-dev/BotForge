package com.ajx.botforge.qq

object CooldownGate {

    private const val DEDUP_CAPACITY = 400

    private const val DEDUP_MAX = 400

    private val handled = object : LinkedHashMap<String, Long>(DEDUP_CAPACITY, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean =
            size > DEDUP_MAX
    }
    private val lock = Any()

    fun isDuplicate(scene: String, messageId: String): Boolean {
        val key = "$scene:$messageId"
        synchronized(lock) {
            if (handled.containsKey(key)) return true
            handled[key] = System.currentTimeMillis()
        }
        return false
    }
}
