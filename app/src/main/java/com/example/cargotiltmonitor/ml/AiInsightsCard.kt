package com.example.cargotiltmonitor.ml

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val classColors = listOf(Color(0xFF2E7D32), Color(0xFF1565C0), Color(0xFFC62828))

// Блок «AI Insights»: чиста функція стану
@Composable
fun AiInsightsCard(state: AiState, modifier: Modifier = Modifier) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("AI Insights", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            when {
                state.unavailable -> Text("Модель не завантажена", fontSize = 16.sp)
                !state.ready -> Text("Збір даних: ${state.fill}/${MlConfig.WINDOW_SIZE}", fontSize = 16.sp)
                else -> {
                    Text(
                        "Поточний стан: ${MlConfig.LABELS[state.index]} (${(state.confidence * 100).toInt()}%)",
                        fontSize = 18.sp, fontWeight = FontWeight.Bold, color = classColors[state.index]
                    )
                    MlConfig.LABELS.forEachIndexed { i, name ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(name, fontSize = 12.sp, modifier = Modifier.width(70.dp))
                            LinearProgressIndicator(
                                progress = { state.probs.getOrElse(i) { 0f } },
                                color = classColors[i],
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}