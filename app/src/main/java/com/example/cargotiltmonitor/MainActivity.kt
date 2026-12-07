package com.example.cargotiltmonitor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.cargotiltmonitor.analytics.AnalyticsScreen
import com.example.cargotiltmonitor.analytics.AnalyticsViewModel
import com.example.cargotiltmonitor.ble.BleScreen
import com.example.cargotiltmonitor.ble.BleViewModel
import com.example.cargotiltmonitor.dashboard.DashboardScreen
import com.example.cargotiltmonitor.dashboard.DashboardViewModel
import com.example.cargotiltmonitor.di.AppViewModelFactory
import com.example.cargotiltmonitor.monitor.MonitorAction
import com.example.cargotiltmonitor.monitor.MonitorScreen
import com.example.cargotiltmonitor.monitor.MonitorViewModel
import com.example.cargotiltmonitor.scenario.ScenarioScreen
import com.example.cargotiltmonitor.scenario.ScenarioViewModel

class MainActivity : ComponentActivity() {
    private val factory by lazy { AppViewModelFactory((application as CargoApp).container) }
    private val vm: MonitorViewModel by viewModels { factory }
    private val dashboardVm: DashboardViewModel by viewModels { factory }
    private val analyticsVm: AnalyticsViewModel by viewModels { factory }
    private val scenarioVm: ScenarioViewModel by viewModels { factory }
    private val bleVm: BleViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { AppRoot(vm, dashboardVm, bleVm, analyticsVm, scenarioVm) } }
    }

    override fun onResume() {
        super.onResume()
        vm.onAction(MonitorAction.Start)
    }

    override fun onPause() {
        vm.onAction(MonitorAction.Stop)
        super.onPause()
    }
}

@Composable
private fun AppRoot(
    vm: MonitorViewModel,
    dashboardVm: DashboardViewModel,
    bleVm: BleViewModel,
    analyticsVm: AnalyticsViewModel,
    scenarioVm: ScenarioViewModel
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Text("🏠") }, label = { Text("Головна") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Text("📐") }, label = { Text("Датчик") })
                NavigationBarItem(selected = tab == 2, onClick = { tab = 2 }, icon = { Text("📡") }, label = { Text("BLE") })
                NavigationBarItem(selected = tab == 3, onClick = { tab = 3 }, icon = { Text("📈") }, label = { Text("Графік") })
                NavigationBarItem(selected = tab == 4, onClick = { tab = 4 }, icon = { Text("⚙️") }, label = { Text("Сценарії") })
            }
        }
    ) { inner ->
        Box(Modifier.padding(inner)) {
            when (tab) {
                0 -> DashboardScreen(vm, dashboardVm)
                1 -> MonitorScreen(vm)
                2 -> BleScreen(bleVm)
                3 -> AnalyticsScreen(analyticsVm)
                else -> ScenarioScreen(scenarioVm)
            }
        }
    }
}