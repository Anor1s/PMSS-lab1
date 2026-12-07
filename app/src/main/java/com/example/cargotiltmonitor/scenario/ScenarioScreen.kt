package com.example.cargotiltmonitor.scenario

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun ScenarioScreen(vm: ScenarioViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    ScenarioContent(state = state, onAction = vm::onAction)
}

// Чиста функція: State на вході, жодної логіки — лише малювання.
@Composable
fun ScenarioContent(state: ScenarioState, onAction: (ScenarioAction) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Smart-сценарії", fontSize = 26.sp)
        Text("Якщо кут нахилу більший за X°, тоді вмикається вибраний пристрій.", fontSize = 14.sp)

        state.rules.forEach { rule ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(rule.type.label(), fontSize = 18.sp)
                        Switch(checked = rule.enabled, onCheckedChange = { onAction(ScenarioAction.SetEnabled(rule.type, it)) })
                    }
                    Text("Якщо кут > %.0f°, увімкнути".format(rule.thresholdDeg), fontSize = 14.sp)
                    Slider(
                        value = rule.thresholdDeg,
                        onValueChange = { onAction(ScenarioAction.SetThreshold(rule.type, it)) },
                        valueRange = ScenarioConfig.MIN_DEG..ScenarioConfig.MAX_DEG,
                        enabled = rule.enabled
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        Button(onClick = { onAction(ScenarioAction.Reset) }) { Text("Скинути до типових") }
    }
}