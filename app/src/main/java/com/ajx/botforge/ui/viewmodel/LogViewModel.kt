package com.ajx.botforge.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ajx.botforge.data.Logger
import com.ajx.botforge.ui.data.BotForgeRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class LogState(
    val lines: List<Logger.Line> = emptyList(),
    val tailing: Boolean = true,
    val filterLevel: Int = -1,
    val filterSource: String = "",
    val error: String? = null
) {
    val shown: List<Logger.Line>
        get() = lines.filter { line ->
            (filterLevel < 0 || line.level == filterLevel) &&
                (filterSource.isEmpty() || Logger.sourceOf(line.text) == filterSource)
        }
}

class LogViewModel(
    private val repo: BotForgeRepository = BotForgeRepository()
) : ViewModel() {
    private val _state = MutableStateFlow(LogState())
    val state: StateFlow<LogState> = _state.asStateFlow()

    private var poller: Job? = null

    init {
        reload()
        startPolling()
    }

    fun reload() {
        viewModelScope.launch {
            try {
                val list = Logger.snapshot()
                _state.update { it.copy(lines = list) }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "读取日志失败") }
            }
        }
    }

    fun clear() {
        viewModelScope.launch {
            repo.clearLogs()
            _state.update { it.copy(lines = emptyList()) }
        }
    }

    fun clearDisk() {
        viewModelScope.launch {
            repo.clearDiskLogs()
        }
    }

    fun toggleTailing() {
        val next = !_state.value.tailing
        _state.update { it.copy(tailing = next) }
        if (next) startPolling() else stopPolling()
    }

    fun setFilter(level: Int) {
        _state.update { it.copy(filterLevel = level) }
    }

    fun setSourceFilter(source: String) {
        _state.update { it.copy(filterSource = source) }
    }

    private fun startPolling() {
        stopPolling()
        poller = viewModelScope.launch {
            while (isActive) {
                delay(2000)
                if (!_state.value.tailing) continue
                try {
                    val list = Logger.snapshot()
                    _state.update { it.copy(lines = list) }
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun stopPolling() {
        poller?.cancel()
        poller = null
    }

    override fun onCleared() {
        stopPolling()
        super.onCleared()
    }
}
