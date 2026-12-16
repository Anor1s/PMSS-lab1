package com.example.cargotiltmonitor.dashboard

import com.example.cargotiltmonitor.data.SensorRecord
import com.example.cargotiltmonitor.ble.BleStatus

data class DashboardState(
    val recent: List<SensorRecord> = emptyList(),   // останні 5 записів, найновіші першими
    val ble: BleStatus = BleStatus.IDLE
)