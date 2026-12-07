package com.example.cargotiltmonitor.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.cargotiltmonitor.helpers.BleStatus
import com.example.cargotiltmonitor.ml.AiInsightsCard
import com.example.cargotiltmonitor.ml.AiState
import com.example.cargotiltmonitor.monitor.ActuatorType
import com.example.cargotiltmonitor.monitor.MonitorAction
import com.example.cargotiltmonitor.monitor.MonitorState
import com.example.cargotiltmonitor.monitor.MonitorStatus
import com.example.cargotiltmonitor.monitor.MonitorViewModel
import com.example.cargotiltmonitor.monitor.SyncStatus
import com.example.cargotiltmonitor.scenario.label
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(monitorVm: MonitorViewModel, dashboardVm: DashboardViewModel) {
    val monitor by monitorVm.state.collectAsStateWithLifecycle()
    val ai by monitorVm.ai.collectAsStateWithLifecycle()
    val dash by dashboardVm.state.collectAsStateWithLifecycle()
    DashboardContent(monitor = monitor, ai = ai, dash = dash, onAction = monitorVm::onAction)
}

// Чиста функція: State на вході, жодної логіки — лише малювання.
@Composable
fun DashboardContent(monitor: MonitorState, ai: AiState, dash: DashboardState, onAction: (MonitorAction) -> Unit) {
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    val (statusText, statusColor) = when (monitor.status) {
        MonitorStatus.NORMAL -> "НОРМА" to Color(0xFF2E7D32)
        MonitorStatus.WARNING -> "ПОПЕРЕДЖЕННЯ" to Color(0xFFF9A825)
        MonitorStatus.DANGER -> "НЕБЕЗПЕКА!" to Color(0xFFC62828)
    }
    val (cloudText, cloudColor) = when (monitor.syncStatus) {
        SyncStatus.IDLE -> "очікування" to Color.Gray
        SyncStatus.SYNCED -> "синхр. ${monitor.lastSync}" to Color(0xFF2E7D32)
        SyncStatus.PENDING -> "Pending (${monitor.pendingCount})" to Color(0xFFF9A825)
        SyncStatus.ERROR -> "помилка (${monitor.pendingCount})" to Color(0xFFC62828)
    }
    val (bleText, bleColor) = when (dash.ble) {
        BleStatus.CONNECTED, BleStatus.DATA_TRANSFER -> "підключено" to Color(0xFF2E7D32)
        BleStatus.SCANNING, BleStatus.CONNECTING -> "з'єднання…" to Color(0xFFF9A825)
        BleStatus.IDLE, BleStatus.DISCONNECTED -> "відключено" to Color.Gray
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Dashboard", fontSize = 26.sp)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("%.1f°".format(monitor.tilt), fontSize = 40.sp, fontWeight = FontWeight.Bold)
            Text(statusText, fontSize = 22.sp, color = statusColor, fontWeight = FontWeight.Bold)
        }

        AiInsightsCard(ai)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Зв'язок", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                StatusRow("Хмара: $cloudText", cloudColor)
                StatusRow("BLE (mock): $bleText", bleColor)
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Останні записи", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                if (dash.recent.isEmpty()) Text("Даних поки немає", fontSize = 14.sp)
                dash.recent.forEach { r ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(timeFormat.format(Date(r.timestamp)), fontSize = 14.sp)
                        Text("%.1f°".format(r.sensorValue), fontSize = 14.sp)
                        Text(if (r.actionTriggered) "актуатори" else "—", fontSize = 14.sp,
                            color = if (r.actionTriggered) Color(0xFFC62828) else Color.Gray)
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("Швидке керування", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                QuickSwitch(ActuatorType.LAMP.label(), monitor.lamp) { onAction(MonitorAction.SetActuator(ActuatorType.LAMP, it)) }
                QuickSwitch(ActuatorType.SIREN.label(), monitor.siren) { onAction(MonitorAction.SetActuator(ActuatorType.SIREN, it)) }
                QuickSwitch(ActuatorType.FLASHLIGHT.label(), monitor.flashlight) { onAction(MonitorAction.SetActuator(ActuatorType.FLASHLIGHT, it)) }
            }
        }
    }
}

@Composable
private fun StatusRow(text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(12.dp).background(color, CircleShape))
        Text(text, fontSize = 15.sp)
    }
}

@Composable
private fun QuickSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 16.sp)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}