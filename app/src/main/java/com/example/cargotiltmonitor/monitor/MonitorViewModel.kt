package com.example.cargotiltmonitor.monitor

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cargotiltmonitor.actuators.ActuatorConfig
import com.example.cargotiltmonitor.actuators.Decision
import com.example.cargotiltmonitor.actuators.DecisionEngine
import com.example.cargotiltmonitor.actuators.SmartActuator
import com.example.cargotiltmonitor.ble.BleProfile
import com.example.cargotiltmonitor.ble.IBleConnector
import com.example.cargotiltmonitor.cloud.NetworkChecker
import com.example.cargotiltmonitor.cloud.RemoteCommand
import com.example.cargotiltmonitor.cloud.SensorRepository
import com.example.cargotiltmonitor.data.HistoryRepository
import com.example.cargotiltmonitor.data.OutboxRepository
import com.example.cargotiltmonitor.monitor.helpers.CloudSync
import com.example.cargotiltmonitor.monitor.helpers.HistoryRecorder
import com.example.cargotiltmonitor.monitor.helpers.TiltConfig
import com.example.cargotiltmonitor.monitor.helpers.TiltMath
import com.example.cargotiltmonitor.ml.ActivityClassifier
import com.example.cargotiltmonitor.ml.AiPipeline
import com.example.cargotiltmonitor.ml.AiState
import com.example.cargotiltmonitor.ml.Classification
import com.example.cargotiltmonitor.ml.MlConfig
import com.example.cargotiltmonitor.processing.MovingAverage
import com.example.cargotiltmonitor.scenario.ScenarioEngine
import com.example.cargotiltmonitor.scenario.ScenarioStore
import com.example.cargotiltmonitor.scenario.label
import com.example.cargotiltmonitor.sensor.SensorReader
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Координатор: читає датчик і розподіляє дані між AiPipeline, HistoryRecorder, CloudSync та актуаторами.
// Залежності передаються через конструктор (Manual DI, див. AppContainer)
class MonitorViewModel(
    private val sensorReader: SensorReader,
    network: NetworkChecker,
    cloud: SensorRepository,
    history: HistoryRepository,
    outbox: OutboxRepository,
    private val actuator: SmartActuator,
    classifier: ActivityClassifier?,
    private val scenarioStore: ScenarioStore,
    private val ble: IBleConnector
) : ViewModel() {

    private val engine = DecisionEngine()
    private val filter = MovingAverage()
    private val scenarioActive = BooleanArray(ActuatorType.entries.size)

    private val _state = MutableStateFlow(MonitorState(flashAvailable = actuator.canFlash))
    val state: StateFlow<MonitorState> = _state.asStateFlow()

    private val _events = Channel<MonitorEvent>()
    val events = _events.receiveAsFlow()

    private val aiPipeline = AiPipeline(classifier, viewModelScope)
    val ai: StateFlow<AiState> = aiPipeline.state

    private val recorder = HistoryRecorder(viewModelScope, history)
    private val cloudSync = CloudSync(
        scope = viewModelScope,
        network = network,
        cloud = cloud,
        outbox = outbox,
        state = { _state.value },
        reduce = { transform -> _state.update(transform) },
        notify = { text -> message(text) }
    )

    private var sensorJob: Job? = null
    private var pollJob: Job? = null
    private var autoActive = false
    private var aiActuating = false
    private var aiUntil = 0L
    private var lastRemote = RemoteCommand()
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    init {
        cloudSync.start()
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
        pollJob = viewModelScope.launch { cloudSync.pollCommands(::applyRemote) }
    }

    // Скасування Flow → unregisterListener() (енергозбереження); актуатори вимикаються
    private fun stopSensor() {
        sensorJob?.cancel()
        sensorJob = null
        pollJob?.cancel()
        pollJob = null
        aiPipeline.reset()
        filter.reset()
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
        val tilt = TiltMath.tilt(filter.x, filter.y, filter.z)
        val status = TiltMath.statusFor(tilt)
        val previous = _state.value.status

        _state.update { it.copy(x = x, y = y, z = z, tilt = tilt, status = status) }

        // Разова подія: тільки в момент переходу в стан НЕБЕЗПЕКА
        if (status == MonitorStatus.DANGER && previous != MonitorStatus.DANGER) {
            message("Небезпека! Нахил понад ${TiltConfig.DANGER_ANGLE.toInt()}°")
            viewModelScope.launch { ble.sendData(BleProfile.CMD_ALARM_ON) } // команда на смарт-хаб (ЛР №2)
        }

        // Локальне автоматичне керування (ЛР №4)
        when (engine.decide(tilt, autoActive)) {
            Decision.ACTIVATE -> { autoActive = true; setAll(true) }
            Decision.RELEASE -> { autoActive = false; if (!aiActuating) releaseUnlessHeld() }
            Decision.KEEP -> Unit
        }

        applyScenarios(tilt)
        aiPipeline.feed(x, y, z, ::onClassification)
        releaseAiIfExpired()
        recorder.maybeRecord(tilt, aiPipeline.isMoving, autoActive || aiActuating || scenarioActive.any { it })
        cloudSync.maybeUpload(x, y, z, tilt)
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

    // Реакція на «Аномалію» (ЛР №6): тримаємо актуатори ANOMALY_HOLD_MS
    private fun onClassification(r: Classification) {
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
}