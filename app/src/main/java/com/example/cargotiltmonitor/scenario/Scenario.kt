package com.example.cargotiltmonitor.scenario

import com.example.cargotiltmonitor.monitor.ActuatorType

object ScenarioConfig {
    const val PREFS = "scenarios"
    const val DEFAULT_DEG = 20f
    const val MIN_DEG = 5f
    const val MAX_DEG = 60f
    const val HYSTERESIS_DEG = 3f
}

// Правило користувача: «якщо кут нахилу > thresholdDeg, тоді увімкнути type»
data class Scenario(val type: ActuatorType, val enabled: Boolean, val thresholdDeg: Float)

object ScenarioEngine {
    // Гістерезис не дає правилу «блимати» біля порога
    fun isActive(tilt: Float, thresholdDeg: Float, wasActive: Boolean): Boolean =
        if (wasActive) tilt >= thresholdDeg - ScenarioConfig.HYSTERESIS_DEG else tilt > thresholdDeg
}

fun ActuatorType.label(): String = when (this) {
    ActuatorType.LAMP -> "Лампа (реле)"
    ActuatorType.SIREN -> "Сирена (вібрація)"
    ActuatorType.FLASHLIGHT -> "Ліхтарик"
}