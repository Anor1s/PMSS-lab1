package com.example.cargotiltmonitor.scenario

import android.content.Context
import com.example.cargotiltmonitor.monitor.ActuatorType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// Правила зберігаються в SharedPreferences, тому переживають перезапуск додатка
class ScenarioStore(context: Context) {
    private val prefs = context.getSharedPreferences(ScenarioConfig.PREFS, Context.MODE_PRIVATE)
    private val _rules = MutableStateFlow(load())
    val rules: StateFlow<List<Scenario>> = _rules.asStateFlow()

    private fun load() = ActuatorType.entries.map {
        Scenario(it, prefs.getBoolean("${it.name}_on", false), prefs.getFloat("${it.name}_x", ScenarioConfig.DEFAULT_DEG))
    }

    fun setEnabled(type: ActuatorType, on: Boolean) = update(type) { it.copy(enabled = on) }

    fun setThreshold(type: ActuatorType, deg: Float) =
        update(type) { it.copy(thresholdDeg = deg.coerceIn(ScenarioConfig.MIN_DEG, ScenarioConfig.MAX_DEG)) }

    fun reset() {
        prefs.edit().clear().apply()
        _rules.value = load()
    }

    private fun update(type: ActuatorType, change: (Scenario) -> Scenario) {
        val list = _rules.value.map { if (it.type == type) change(it) else it }
        _rules.value = list
        val s = list.first { it.type == type }
        prefs.edit().putBoolean("${type.name}_on", s.enabled).putFloat("${type.name}_x", s.thresholdDeg).apply()
    }
}