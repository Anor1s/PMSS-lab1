package com.example.cargotiltmonitor.di

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.cargotiltmonitor.analytics.AnalyticsViewModel
import com.example.cargotiltmonitor.dashboard.DashboardViewModel
import com.example.cargotiltmonitor.monitor.MonitorViewModel
import com.example.cargotiltmonitor.scenario.ScenarioViewModel

class AppViewModelFactory(private val c: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when (modelClass) {
        MonitorViewModel::class.java ->
            MonitorViewModel(c.sensorReader, c.network, c.cloud, c.history, c.outbox, c.actuator, c.classifier, c.scenarios, c.ble)
        AnalyticsViewModel::class.java -> AnalyticsViewModel(c.history)
        DashboardViewModel::class.java -> DashboardViewModel(c.history, c.ble)
        ScenarioViewModel::class.java -> ScenarioViewModel(c.scenarios)
        else -> throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
    } as T
}