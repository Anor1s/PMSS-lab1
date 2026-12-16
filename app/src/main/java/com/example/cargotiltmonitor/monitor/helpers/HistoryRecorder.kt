package com.example.cargotiltmonitor.monitor.helpers

import android.os.SystemClock
import com.example.cargotiltmonitor.data.HistoryConfig
import com.example.cargotiltmonitor.data.HistoryRepository
import com.example.cargotiltmonitor.data.SensorRecord
import com.example.cargotiltmonitor.ml.MlConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

// Запис в локальну БД (ЛР №5): раз на секунду (при русі/аномалії — частіше) або при зміні кута на WRITE_DELTA_DEG
class HistoryRecorder(
    private val scope: CoroutineScope,
    private val history: HistoryRepository
) {
    private var lastAt = 0L
    private var lastTilt = 0f

    fun maybeRecord(tilt: Float, moving: Boolean, actuatorsActive: Boolean) {
        val now = SystemClock.elapsedRealtime()
        val elapsed = now - lastAt
        val changed = abs(tilt - lastTilt) >= HistoryConfig.WRITE_DELTA_DEG
        val interval = if (moving) MlConfig.FAST_WRITE_INTERVAL_MS else HistoryConfig.WRITE_INTERVAL_MS
        val due = elapsed >= interval || (changed && elapsed >= HistoryConfig.WRITE_MIN_GAP_MS)
        if (!due) return

        lastAt = now
        lastTilt = tilt
        val record = SensorRecord(
            timestamp = System.currentTimeMillis(),
            sensorValue = tilt,
            actionTriggered = actuatorsActive
        )
        scope.launch { history.add(record) }
    }
}
