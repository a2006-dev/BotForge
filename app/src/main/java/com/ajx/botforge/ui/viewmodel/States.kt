package com.ajx.botforge.ui.viewmodel

import com.ajx.botforge.data.Config
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BotListState(
    val loading: Boolean = true,
    val bots: List<Config.Bot> = emptyList(),
    val error: String? = null,
    val refreshError: String? = null,
    val actionError: String? = null,
    val actionErrorId: String? = null
) {
    val enabledCount: Int get() = bots.count { it.enabled }
}

data class GroupListState(
    val loading: Boolean = true,
    val botName: String = "",
    val groups: List<Config.GroupCfg> = emptyList(),
    val error: String? = null
)

data class PersonaListState(
    val loading: Boolean = true,
    val personas: List<Config.Persona> = emptyList(),
    val usage: Map<String, Int> = emptyMap(),
    val error: String? = null,
    val refreshError: String? = null,
    val actionError: String? = null,
    val actionErrorId: String? = null
)

data class ModelListState(
    val loading: Boolean = true,
    val models: List<Config.Model> = emptyList(),
    val usage: Map<String, Int> = emptyMap(),
    val error: String? = null,
    val refreshError: String? = null,
    val actionError: String? = null,
    val actionErrorId: String? = null
)
