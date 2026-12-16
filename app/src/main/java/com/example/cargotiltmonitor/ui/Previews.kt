package com.example.cargotiltmonitor.ui

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.example.cargotiltmonitor.analytics.AnalyticsContent
import com.example.cargotiltmonitor.analytics.AnalyticsState
import com.example.cargotiltmonitor.analytics.ChartPoint
import com.example.cargotiltmonitor.ble.BleContent
import com.example.cargotiltmonitor.ble.BleProfile
import com.example.cargotiltmonitor.ble.BleState
import com.example.cargotiltmonitor.ble.BleStatus
import com.example.cargotiltmonitor.dashboard.DashboardContent
import com.example.cargotiltmonitor.dashboard.DashboardState
import com.example.cargotiltmonitor.data.SensorRecord
import com.example.cargotiltmonitor.ml.AiState
import com.example.cargotiltmonitor.monitor.ActuatorType
import com.example.cargotiltmonitor.monitor.MonitorContent
import com.example.cargotiltmonitor.monitor.MonitorState
import com.example.cargotiltmonitor.monitor.MonitorStatus
import com.example.cargotiltmonitor.monitor.SyncStatus
import com.example.cargotiltmonitor.scenario.Scenario
import com.example.cargotiltmonitor.scenario.ScenarioConfig
import com.example.cargotiltmonitor.scenario.ScenarioContent
import com.example.cargotiltmonitor.scenario.ScenarioState
import com.example.cargotiltmonitor.ui.theme.CargoTiltMonitorTheme

// Приклади станів для @Preview (лише для Android Studio, у збірку додатка не потрапляють)
private object Sample {
    const val T0 = 1_700_000_000_000L
    const val STEP_MS = 1_000L
    const val POINTS = 30
    const val ACTION_FROM = 20

    val calm = MonitorState(x = 0.1f, y = 9.8f, z = 0.2f, tilt = 2.0f, isRunning = true, syncStatus = SyncStatus.SYNCED, lastSync = "12:00:00")
    val danger = MonitorState(
        x = 5.2f, y = 7.4f, z = 3.1f, tilt = 38.4f, status = MonitorStatus.DANGER, isRunning = true,
        syncStatus = SyncStatus.PENDING, pendingCount = 3, lamp = true, siren = true, flashlight = true,
        flashAvailable = true, lastCommand = "lamp=on (12:00:00)"
    )
    val ai = AiState(index = 2, confidence = 0.93f, probs = listOf(0.02f, 0.05f, 0.93f), fill = 20)
    val records = List(5) { i -> SensorRecord(id = i.toLong(), timestamp = T0 - i * STEP_MS, sensorValue = 38.4f - i, actionTriggered = i < 3) }
    val points = List(POINTS) { i -> ChartPoint(T0 + i * STEP_MS, 5f + i, i >= ACTION_FROM) }
}

@Composable
private fun Themed(content: @Composable () -> Unit) {
    CargoTiltMonitorTheme(dynamicColor = false) { Surface { content() } }
}

@Preview(showBackground = true, name = "Monitor · НОРМА")
@Composable
private fun MonitorCalmPreview() = Themed {
    MonitorContent(state = Sample.calm, ai = AiState(index = 0, confidence = 0.98f, probs = listOf(0.98f, 0.02f, 0f), fill = 20), onAction = {})
}

@Preview(showBackground = true, name = "Monitor · НЕБЕЗПЕКА")
@Composable
private fun MonitorDangerPreview() = Themed {
    MonitorContent(state = Sample.danger, ai = Sample.ai, onAction = {})
}

@Preview(showBackground = true, name = "Dashboard")
@Composable
private fun DashboardPreview() = Themed {
    DashboardContent(
        monitor = Sample.danger,
        ai = Sample.ai,
        dash = DashboardState(recent = Sample.records, ble = BleStatus.CONNECTED),
        onAction = {}
    )
}

@Preview(showBackground = true, name = "Графік")
@Composable
private fun AnalyticsPreview() = Themed {
    AnalyticsContent(
        state = AnalyticsState(points = Sample.points, min = 5f, max = 34f, avg = 19.5f, actionCount = 10),
        onAction = {}
    )
}

@Preview(showBackground = true, name = "BLE")
@Composable
private fun BlePreview() = Themed {
    BleContent(
        state = BleState(
            status = BleStatus.CONNECTED,
            devices = BleProfile.MOCK_DEVICES,
            selected = BleProfile.MOCK_DEVICES.first(),
            log = listOf("12:00:01.000  Підключено", "12:00:02.000  ALARM_ON → ACK")
        ),
        onAction = {}
    )
}

@Preview(showBackground = true, name = "Сценарії")
@Composable
private fun ScenarioPreview() = Themed {
    ScenarioContent(
        state = ScenarioState(
            rules = ActuatorType.entries.map { Scenario(it, enabled = it != ActuatorType.FLASHLIGHT, thresholdDeg = ScenarioConfig.DEFAULT_DEG) }
        ),
        onAction = {}
    )
}
