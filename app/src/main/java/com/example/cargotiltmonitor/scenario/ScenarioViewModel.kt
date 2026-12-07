package com.example.cargotiltmonitor.scenario

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class ScenarioViewModel(private val store: ScenarioStore) : ViewModel() {

    val state: StateFlow<ScenarioState> = store.rules
        .map { ScenarioState(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ScenarioState(store.rules.value))

    // ЄДИНИЙ вхід у ViewModel
    fun onAction(action: ScenarioAction) {
        when (action) {
            is ScenarioAction.SetEnabled -> store.setEnabled(action.type, action.on)
            is ScenarioAction.SetThreshold -> store.setThreshold(action.type, action.deg)
            ScenarioAction.Reset -> store.reset()
        }
    }
}