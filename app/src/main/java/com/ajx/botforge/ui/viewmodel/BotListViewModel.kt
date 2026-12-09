package com.ajx.botforge.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ajx.botforge.ui.data.BotForgeRepository
import com.ajx.botforge.ui.text.Txt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class BotListViewModel(
    private val repo: BotForgeRepository = BotForgeRepository()
) : ViewModel() {
    private val _state = MutableStateFlow(BotListState())
    val state: StateFlow<BotListState> = _state.asStateFlow()

    private var refreshSeq = 0

    init {
        refresh()
    }

    fun refresh() {
        val seq = ++refreshSeq
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null, refreshError = null) }
            try {
                val list = repo.bots()
                if (seq != refreshSeq) return@launch
                _state.update {
                    it.copy(loading = false, bots = list, error = null, refreshError = null)
                }
            } catch (e: Exception) {
                if (seq != refreshSeq) return@launch
                val msg = e.message ?: Txt.BOT_READ_FAILED
                _state.update {
                    if (it.bots.isEmpty()) {
                        it.copy(loading = false, error = msg, refreshError = null)
                    } else {
                        it.copy(loading = false, refreshError = msg, error = null)
                    }
                }
            }
        }
    }

    fun toggleEnabled(id: String, enabled: Boolean) {
        viewModelScope.launch {
            _state.update { it.copy(actionError = null, actionErrorId = null) }
            try {
                repo.setBotEnabled(id, enabled)
            } catch (e: Exception) {
                _state.update {
                    it.copy(actionError = e.message ?: Txt.SAVE_FAILED, actionErrorId = id)
                }
                return@launch
            }
            refresh()
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            _state.update { it.copy(actionError = null, actionErrorId = null) }
            try {
                repo.deleteBot(id)
            } catch (e: Exception) {
                _state.update {
                    it.copy(actionError = e.message ?: Txt.LIST_DELETE_FAILED, actionErrorId = id)
                }
                return@launch
            }
            refresh()
        }
    }
}
