package com.example.cargotiltmonitor.monitor

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cargotiltmonitor.actuators.ActuatorConfig
import com.example.cargotiltmonitor.actuators.Decision
import com.example.cargotiltmonitor.actuators.DecisionEngine
import com.example.cargotiltmonitor.actuators.SmartActuator
import com.example.cargotiltmonitor.data.HistoryConfig
import com.example.cargotiltmonitor.data.HistoryRepository
import com.example.cargotiltmonitor.data.OutboxConfig
import com.example.cargotiltmonitor.data.OutboxRepository
import com.example.cargotiltmonitor.data.SensorRecord
import com.example.cargotiltmonitor.helpers.BleProfile
import com.example.cargotiltmonitor.helpers.IBleConnector
import com.example.cargotiltmonitor.helpers.NetworkChecker
import com.example.cargotiltmonitor.helpers.SensorReader
import com.example.cargotiltmonitor.ml.ActivityClassifier
import com.example.cargotiltmonitor.ml.AiState
import com.example.cargotiltmonitor.ml.CircularBuffer
import com.example.cargotiltmonitor.ml.Classification
import com.example.cargotiltmonitor.ml.MlConfig
import com.example.cargotiltmonitor.processing.MovingAverage
import com.example.cargotiltmonitor.repository.CloudConfig
import com.example.cargotiltmonitor.repository.RemoteCommand
import com.example.cargotiltmonitor.repository.SensorReading
import com.example.cargotiltmonitor.repository.SensorRepository
import com.example.cargotiltmonitor.scenario.ScenarioEngine
import com.example.cargotiltmonitor.scenario.ScenarioStore
import com.example.cargotiltmonitor.scenario.label
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sqrt

// Залежності передаються через конструктор (Manual DI, див. AppContainer)
class MonitorViewModel(
    private val sensorReader: SensorReader,
    private val network: NetworkChecker,
    private val cloud: SensorRepository,
    private val history: HistoryRepository,
    private val outbox: OutboxRepository,
    private val actuator: SmartActuator,
    private val classifier: ActivityClassifier?,
    private val scenarioStore: ScenarioStore,
    private val ble: IBleConnector
) : ViewModel() {

    companion object {
        // Порогові значення (градуси)
        const val WARNING_ANGLE = 15f
        const val DANGER_ANGLE = 30f
    }

    private val engine = DecisionEngine()
    private val window = CircularBuffer(MlConfig.WINDOW_SIZE)
    private val filter = MovingAverage()
    private val scenarioActive = BooleanArray(ActuatorType.entries.size)

    private val _state = MutableStateFlow(MonitorState(flashAvailable = actuator.canFlash))
    val state: StateFlow<MonitorState> = _state.asStateFlow()

    private val _events = Channel<MonitorEvent>()
    val events = _events.receiveAsFlow()

    private val _ai = MutableStateFlow(AiState(unavailable = classifier == null))
    val ai: StateFlow<AiState> = _ai.asStateFlow()

    private var sensorJob: Job? = null
    private var inferJob: Job? = null
    private var uploadJob: Job? = null
    private var pollJob: Job? = null
    private var lastSentAt = 0L
    private var lastSentTilt = 0f
    private var lastRecordAt = 0L
    private var lastRecordTilt = 0f
    private var autoActive = false
    private var lastSampleAt = 0L
    private var lastInferAt = 0L
    private var aiActuating = false
    private var aiUntil = 0L
    private var lastRemote = RemoteCommand()
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    init {
        // Лічильник черги береться напряму з Room: після перезапуску додатка він не втрачається
        viewModelScope.launch { outbox.count.collect { n -> _state.update { it.copy(pendingCount = n) } } }
        viewModelScope.launch { flushLoop() }
    }

    // ЄДИНИЙ вхід у ViewModel
    fun onAction(action: MonitorAction) {
        when (action) {
            MonitorAction.Start -> startSensor()
            MonitorAction.Stop -> stopSensor()
            is MonitorAction.SetActuator -> setActuator(action.type, action.on)
        }
    }

    private fun message(text: String) = viewModelScope.launch { _events.send(MonitorEvent.ShowMessage(text)) }

    private fun startSensor() {
        if (sensorJob != null) return
        _state.update { it.copy(isRunning = true) }
        sensorJob = viewModelScope.launch {
            sensorReader.readings().collect { v -> onReading(v[0], v[1], v[2]) }
        }
        pollJob = viewModelScope.launch { pollCommands() }
    }

    // Скасування Flow → unregisterListener() (енергозбереження); актуатори вимикаються
    private fun stopSensor() {
        sensorJob?.cancel()
        sensorJob = null
        pollJob?.cancel()
        pollJob = null
        inferJob?.cancel()
        inferJob = null
        window.clear()
        filter.reset()
        _ai.value = AiState(unavailable = classifier == null)
        actuator.release()
        autoActive = false
        aiActuating = false
        aiUntil = 0L
        scenarioActive.fill(false)
        lastRemote = RemoteCommand()
        _state.update { it.copy(isRunning = false, lamp = false, siren = false, flashlight = false) }
    }

    override fun onCleared() {
        actuator.release()
    }

    private fun onReading(x: Float, y: Float, z: Float) {
        // Шумопоглинання: кут і пороги рахуємо за згладженими значеннями (ML отримує сирі — йому потрібні різкі зміни)
        filter.add(x, y, z)
        val tilt = calculateTilt(filter.x, filter.y, filter.z)
        val status = statusFor(tilt)
        val previous = _state.value.status

        _state.update { it.copy(x = x, y = y, z = z, tilt = tilt, status = status) }

        // Разова подія: тільки в момент переходу в стан НЕБЕЗПЕКА
        if (status == MonitorStatus.DANGER && previous != MonitorStatus.DANGER) {
            message("Небезпека! Нахил понад ${DANGER_ANGLE.toInt()}°")
            viewModelScope.launch { ble.sendData(BleProfile.CMD_ALARM_ON) } // команда на смарт-хаб (ЛР №2)
        }

        // Локальне автоматичне керування (ЛР №4)
        when (engine.decide(tilt, autoActive)) {
            Decision.ACTIVATE -> { autoActive = true; setAll(true) }
            Decision.RELEASE -> { autoActive = false; if (!aiActuating) releaseUnlessHeld() }
            Decision.KEEP -> Unit
        }

        applyScenarios(tilt)
        feedAi(x, y, z)
        releaseAiIfExpired()
        maybeRecord(tilt)
        maybeUpload(x, y, z, tilt)
    }

    // Smart-сценарії користувача (ЛР №7): «якщо кут > X, увімкнути пристрій»
    private fun applyScenarios(tilt: Float) {
        val rules = scenarioStore.rules.value
        ActuatorType.entries.forEach { type ->
            val rule = rules.firstOrNull { it.type == type && it.enabled }
            val was = scenarioActive[type.ordinal]
            val now = rule != null && ScenarioEngine.isActive(tilt, rule.thresholdDeg, was)
            if (now == was) return@forEach
            scenarioActive[type.ordinal] = now
            if (now) {
                setActuator(type, true)
                message("Сценарій: кут > ${rule!!.thresholdDeg.toInt()}° → ${type.label()}")
            } else if (!autoActive && !aiActuating) {
                setActuator(type, false)
            }
        }
    }

    // Вимикає всі пристрої, крім тих, що утримуються активним сценарієм
    private fun releaseUnlessHeld() {
        ActuatorType.entries.forEach { if (!scenarioActive[it.ordinal]) setActuator(it, false) }
    }

    // ML (ЛР №6)
    private fun feedAi(x: Float, y: Float, z: Float) {
        val model = classifier ?: return
        val now = SystemClock.elapsedRealtime()
        if (now - lastSampleAt < MlConfig.SAMPLE_INTERVAL_MS) return
        lastSampleAt = now
        window.add(x / MlConfig.GRAVITY, y / MlConfig.GRAVITY, z / MlConfig.GRAVITY)

        if (!window.isFull) {
            _ai.update { it.copy(fill = window.count) }
            return
        }
        if (inferJob?.isActive == true || now - lastInferAt < MlConfig.INFER_INTERVAL_MS) return
        lastInferAt = now
        val input = window.toArray()
        inferJob = viewModelScope.launch {
            val result = withContext(Dispatchers.Default) { runCatching { model.classify(input) }.getOrNull() }
            if (result != null) onClassification(result)
        }
    }

    private fun onClassification(r: Classification) {
        _ai.value = AiState(index = r.index, confidence = r.confidence, probs = r.probs, fill = MlConfig.WINDOW_SIZE)

        if (r.index == MlConfig.IDX_ANOMALY && r.confidence >= MlConfig.MIN_CONFIDENCE) {
            aiUntil = SystemClock.elapsedRealtime() + MlConfig.ANOMALY_HOLD_MS
            if (!aiActuating) {
                aiActuating = true
                if (!autoActive) setAll(true)
                message("ШІ: виявлено аномалію (${(r.confidence * 100).toInt()}%)")
            }
        }
    }

    private fun releaseAiIfExpired() {
        if (aiActuating && SystemClock.elapsedRealtime() >= aiUntil) {
            aiActuating = false
            if (!autoActive) releaseUnlessHeld()
        }
    }

    // Запис в локальну БД (ЛР №5): раз на секунду (при русі/аномалії — частіше) або при зміні кута на WRITE_DELTA_DEG
    private fun maybeRecord(tilt: Float) {
        val now = SystemClock.elapsedRealtime()
        val elapsed = now - lastRecordAt
        val changed = abs(tilt - lastRecordTilt) >= HistoryConfig.WRITE_DELTA_DEG
        val moving = _ai.value.index >= MlConfig.IDX_MOTION
        val interval = if (moving) MlConfig.FAST_WRITE_INTERVAL_MS else HistoryConfig.WRITE_INTERVAL_MS
        val due = elapsed >= interval || (changed && elapsed >= HistoryConfig.WRITE_MIN_GAP_MS)
        if (!due) return

        lastRecordAt = now
        lastRecordTilt = tilt
        val active = autoActive || aiActuating || scenarioActive.any { it }
        val record = SensorRecord(timestamp = System.currentTimeMillis(), sensorValue = tilt, actionTriggered = active)
        viewModelScope.launch { history.add(record) }
    }

    private fun setAll(on: Boolean) {
        ActuatorType.entries.forEach { setActuator(it, on) }
    }

    private fun setActuator(type: ActuatorType, on: Boolean) {
        when (type) {
            ActuatorType.LAMP -> _state.update { it.copy(lamp = on) }
            ActuatorType.SIREN -> {
                if (on) actuator.triggerAlarm() else actuator.stopAlarm()
                _state.update { it.copy(siren = on) }
            }
            ActuatorType.FLASHLIGHT -> {
                val applied = actuator.toggleFlashlight(on)
                if (on && !applied && !_state.value.flashlight) message("Апаратного ліхтарика немає: лише віртуальний")
                _state.update { it.copy(flashlight = on) }
            }
        }
    }

    // Cloud-to-Device: періодичне опитування каналу команд (Polling); зупиняється скасуванням у delay()
    private suspend fun pollCommands() {
        if (CloudConfig.COMMAND_URL.contains("PASTE")) return
        while (true) {
            if (network.isOnline()) {
                cloud.fetchCommand().onSuccess { applyRemote(it) }
            }
            delay(CloudConfig.POLL_INTERVAL_MS)
        }
    }

    // Застосовуємо лише ті поля, які змінились, щоб не перебивати ручне керування щоразу
    private fun applyRemote(cmd: RemoteCommand) {
        if (cmd == lastRemote) return
        if (cmd.lamp != lastRemote.lamp) cmd.lamp?.let { setActuator(ActuatorType.LAMP, it == ActuatorConfig.CMD_ON) }
        if (cmd.siren != lastRemote.siren) cmd.siren?.let { setActuator(ActuatorType.SIREN, it == ActuatorConfig.CMD_ON) }
        if (cmd.flashlight != lastRemote.flashlight) cmd.flashlight?.let { setActuator(ActuatorType.FLASHLIGHT, it == ActuatorConfig.CMD_ON) }
        lastRemote = cmd
        val text = "lamp=${cmd.lamp}, siren=${cmd.siren}, flashlight=${cmd.flashlight}"
        _state.update { it.copy(lastCommand = "$text (${timeFormat.format(Date())})") }
        message("Команда з хмари: $text")
    }

    // Тротлінг: раз на SEND_INTERVAL_MS або при зміні кута на SEND_DELTA_DEG (не частіше MIN_GAP_MS)
    private fun maybeUpload(x: Float, y: Float, z: Float, tilt: Float) {
        if (uploadJob?.isActive == true) return
        val now = SystemClock.elapsedRealtime()
        val elapsed = now - lastSentAt
        val changed = abs(tilt - lastSentTilt) >= CloudConfig.SEND_DELTA_DEG
        val due = elapsed >= CloudConfig.SEND_INTERVAL_MS || (changed && elapsed >= CloudConfig.MIN_GAP_MS)
        if (!due) return

        lastSentAt = now
        lastSentTilt = tilt
        uploadJob = viewModelScope.launch { upload(SensorReading(x, y, z, tilt)) }
    }

    // Немає мережі або помилка → запис іде в чергу Room (Offline-first), інакше — одразу в хмару
    private suspend fun upload(reading: SensorReading) {
        if (!network.isOnline()) {
            enqueue(reading, SyncStatus.PENDING, "Немає інтернету: запис у черзі (Pending)")
            return
        }
        val result = cloud.save(reading)
        if (result.isSuccess) {
            val left = _state.value.pendingCount
            _state.update {
                it.copy(
                    syncStatus = if (left > 0) SyncStatus.PENDING else SyncStatus.SYNCED,
                    lastSync = timeFormat.format(Date())
                )
            }
        } else {
            enqueue(reading, SyncStatus.ERROR, "Помилка хмари: ${result.exceptionOrNull()?.javaClass?.simpleName}")
        }
    }

    // Повідомлення лише при зміні статусу, щоб не засмічувати екран
    private suspend fun enqueue(reading: SensorReading, status: SyncStatus, text: String) {
        outbox.add(reading).onFailure { message("Не вдалося записати в чергу: ${it.javaClass.simpleName}") }
        val previous = _state.value.syncStatus
        _state.update { it.copy(syncStatus = status) }
        if (previous != status) message(text)
    }

    // Фонове скидання черги: коли мережа повернулась і є що відправляти
    private suspend fun flushLoop() {
        while (true) {
            delay(OutboxConfig.FLUSH_INTERVAL_MS)
            if (_state.value.pendingCount == 0 || !network.isOnline()) continue
            val sent = outbox.flush(cloud)
            if (sent == 0) continue
            if (outbox.count.first() == 0) {
                _state.update { it.copy(syncStatus = SyncStatus.SYNCED, lastSync = timeFormat.format(Date())) }
                message("Мережа відновлена: синхронізовано $sent записів")
            }
        }
    }

    // Кут між вектором тяжіння та віссю Y (від вертикалі), в градусах
    private fun calculateTilt(x: Float, y: Float, z: Float): Float {
        val g = sqrt(x * x + y * y + z * z)
        return if (g > 0.1f) {
            Math.toDegrees(acos((y / g).coerceIn(-1f, 1f)).toDouble()).toFloat()
        } else 0f
    }

    private fun statusFor(tilt: Float): MonitorStatus = when {
        tilt < WARNING_ANGLE -> MonitorStatus.NORMAL
        tilt < DANGER_ANGLE -> MonitorStatus.WARNING
        else -> MonitorStatus.DANGER
    }
}