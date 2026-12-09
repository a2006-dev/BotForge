package com.ajx.botforge.data

sealed class LoadResult<out T> {
    data class Success<T>(val data: List<T>) : LoadResult<T>()

    data class Failure(val error: String, val rawBackupPath: String?) : LoadResult<Nothing>()
}

data class ConfigLoadError(
    val section: String,
    val reason: String,
    val rawBackupPath: String?,
    val at: Long = System.currentTimeMillis()
)
