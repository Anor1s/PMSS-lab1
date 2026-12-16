package com.example.cargotiltmonitor.ml

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Конвеєр ШІ (ЛР №6): тротлінг до 20 Гц → кільцевий буфер → інференс раз на INFER_INTERVAL_MS у фоні
class AiPipeline(
    private val classifier: ActivityClassifier?,
    private val scope: CoroutineScope
) {
    private val window = CircularBuffer(MlConfig.WINDOW_SIZE)
    private val _state = MutableStateFlow(AiState(unavailable = classifier == null))
    val state: StateFlow<AiState> = _state.asStateFlow()

    private var job: Job? = null
    private var lastSampleAt = 0L
    private var lastInferAt = 0L

    val isMoving: Boolean get() = _state.value.index >= MlConfig.IDX_MOTION

    fun feed(x: Float, y: Float, z: Float, onResult: (Classification) -> Unit) {
        val model = classifier ?: return
        val now = SystemClock.elapsedRealtime()
        if (now - lastSampleAt < MlConfig.SAMPLE_INTERVAL_MS) return
        lastSampleAt = now
        window.add(x / MlConfig.GRAVITY, y / MlConfig.GRAVITY, z / MlConfig.GRAVITY)

        if (!window.isFull) {
            _state.update { it.copy(fill = window.count) }
            return
        }
        if (job?.isActive == true || now - lastInferAt < MlConfig.INFER_INTERVAL_MS) return
        lastInferAt = now
        val input = window.toArray()
        job = scope.launch {
            val result = withContext(Dispatchers.Default) { runCatching { model.classify(input) }.getOrNull() }
            if (result != null) {
                _state.value = AiState(
                    index = result.index,
                    confidence = result.confidence,
                    probs = result.probs,
                    fill = MlConfig.WINDOW_SIZE
                )
                onResult(result)
            }
        }
    }

    fun reset() {
        job?.cancel()
        job = null
        window.clear()
        _state.value = AiState(unavailable = classifier == null)
    }
}
