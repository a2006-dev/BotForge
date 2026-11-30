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

class PersonaListViewModel(
    private val repo: BotForgeRepository = BotForgeRepository()
) : ViewModel() {

    private val _state = MutableStateFlow(PersonaListState())
    val state: StateFlow<PersonaListState> = _state.asStateFlow()

    private var refreshSeq = 0

    init {
        refresh()
    }

    fun refresh() {
        val seq = ++refreshSeq
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null, refreshError = null) }
            try {
                val personas = repo.personas()
                val bots = repo.bots()
                if (seq != refreshSeq) return@launch
                val usage = personas.associate { p -> p.id to bots.count { it.personaId == p.id } }
                _state.update {
                    it.copy(
                        loading = false,
                        personas = personas,
                        usage = usage,
                        error = null,
                        refreshError = null
                    )
                }
            } catch (e: Exception) {
                if (seq != refreshSeq) return@launch
                val msg = e.message ?: Txt.READ_FAILED
                _state.update {
                    if (it.personas.isEmpty()) {
                        it.copy(loading = false, error = msg, refreshError = null)
                    } else {
                        it.copy(loading = false, refreshError = msg, error = null)
                    }
                }
            }
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            _state.update { it.copy(actionError = null, actionErrorId = null) }
            try {
                repo.deletePersona(id)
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

class ModelListViewModel(
    private val repo: BotForgeRepository = BotForgeRepository()
) : ViewModel() {

    private val _state = MutableStateFlow(ModelListState())
    val state: StateFlow<ModelListState> = _state.asStateFlow()

    private var refreshSeq = 0

    init {
        refresh()
    }

    fun refresh() {
        val seq = ++refreshSeq
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null, refreshError = null) }
            try {
                val models = repo.models()
                val bots = repo.bots()
                if (seq != refreshSeq) return@launch
                val usage = models.associate { m -> m.id to bots.count { it.modelId == m.id } }
                _state.update {
                    it.copy(
                        loading = false,
                        models = models,
                        usage = usage,
                        error = null,
                        refreshError = null
                    )
                }
            } catch (e: Exception) {
                if (seq != refreshSeq) return@launch
                val msg = e.message ?: Txt.READ_FAILED
                _state.update {
                    if (it.models.isEmpty()) {
                        it.copy(loading = false, error = msg, refreshError = null)
                    } else {
                        it.copy(loading = false, refreshError = msg, error = null)
                    }
                }
            }
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            _state.update { it.copy(actionError = null, actionErrorId = null) }
            try {
                repo.deleteModel(id)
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