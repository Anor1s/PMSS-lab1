package com.example.cargotiltmonitor.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cargotiltmonitor.data.HistoryRepository
import com.example.cargotiltmonitor.helpers.IBleConnector
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class DashboardViewModel(history: HistoryRepository, ble: IBleConnector) : ViewModel() {

    companion object {
        const val RECENT_COUNT = 5
    }

    // Room сам оновлює список при кожному новому записі; BLE-статус — це Flow від мока
    val state: StateFlow<DashboardState> = combine(
        history.observeLast(RECENT_COUNT).map { it.asReversed() },
        ble.status
    ) { recent, bleStatus -> DashboardState(recent, bleStatus) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardState())
}