package com.example.cargotiltmonitor.scenario

import com.example.cargotiltmonitor.monitor.ActuatorType

data class ScenarioState(val rules: List<Scenario> = emptyList())

sealed interface ScenarioAction {
    data class SetEnabled(val type: ActuatorType, val on: Boolean) : ScenarioAction
    data class SetThreshold(val type: ActuatorType, val deg: Float) : ScenarioAction
    data object Reset : ScenarioAction
}