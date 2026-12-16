package com.example.cargotiltmonitor.monitor.helpers

import android.os.SystemClock
import com.example.cargotiltmonitor.cloud.CloudConfig
import com.example.cargotiltmonitor.cloud.NetworkChecker
import com.example.cargotiltmonitor.cloud.RemoteCommand
import com.example.cargotiltmonitor.cloud.SensorReading
import com.example.cargotiltmonitor.cloud.SensorRepository
import com.example.cargotiltmonitor.data.OutboxConfig
import com.example.cargotiltmonitor.data.OutboxRepository
import com.example.cargotiltmonitor.monitor.MonitorState
import com.example.cargotiltmonitor.monitor.SyncStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

// Хмара (ЛР №3, №7): тротлінг відправки, offline-черга Room, фонове скидання черги, polling команд.
// Зі станом ViewModel зв'язана лише через три функції: state / reduce / notify.
class CloudSync(
    private val scope: CoroutineScope,
    private val network: NetworkChecker,
    private val cloud: SensorRepository,
    private val outbox: OutboxRepository,
    private val state: () -> MonitorState,
    private val reduce: ((MonitorState) -> MonitorState) -> Unit,
    private val notify: (String) -> Unit
) {
    private var uploadJob: Job? = null
    private var lastSentAt = 0L
    private var lastSentTilt = 0f
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    fun start() {
        // Лічильник черги береться напряму з Room: після перезапуску додатка він не втрачається
        scope.launch { outbox.count.collect { n -> reduce { it.copy(pendingCount = n) } } }
        scope.launch { flushLoop() }
    }

    // Тротлінг: раз на SEND_INTERVAL_MS або при зміні кута на SEND_DELTA_DEG (не частіше MIN_GAP_MS)
    fun maybeUpload(x: Float, y: Float, z: Float, tilt: Float) {
        if (uploadJob?.isActive == true) return
        val now = SystemClock.elapsedRealtime()
        val elapsed = now - lastSentAt
        val changed = abs(tilt - lastSentTilt) >= CloudConfig.SEND_DELTA_DEG
        val due = elapsed >= CloudConfig.SEND_INTERVAL_MS || (changed && elapsed >= CloudConfig.MIN_GAP_MS)
        if (!due) return

        lastSentAt = now
        lastSentTilt = tilt
        uploadJob = scope.launch { upload(SensorReading(x, y, z, tilt)) }
    }

    // Cloud-to-Device: періодичне опитування каналу команд (Polling); зупиняється скасуванням у delay()
    suspend fun pollCommands(onCommand: (RemoteCommand) -> Unit) {
        if (CloudConfig.COMMAND_URL.contains("PASTE")) return
        while (true) {
            if (network.isOnline()) {
                cloud.fetchCommand().onSuccess(onCommand)
            }
            delay(CloudConfig.POLL_INTERVAL_MS)
        }
    }

    // Немає мережі або помилка → запис іде в чергу Room (Offline-first), інакше — одразу в хмару
    private suspend fun upload(reading: SensorReading) {
        if (!network.isOnline()) {
            enqueue(reading, SyncStatus.PENDING, "Немає інтернету: запис у черзі (Pending)")
            return
        }
        val result = cloud.save(reading)
        if (result.isSuccess) {
            val left = state().pendingCount
            reduce {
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
        outbox.add(reading).onFailure { notify("Не вдалося записати в чергу: ${it.javaClass.simpleName}") }
        val previous = state().syncStatus
        reduce { it.copy(syncStatus = status) }
        if (previous != status) notify(text)
    }

    // Фонове скидання черги: коли мережа повернулась і є що відправляти
    private suspend fun flushLoop() {
        while (true) {
            delay(OutboxConfig.FLUSH_INTERVAL_MS)
            if (state().pendingCount == 0 || !network.isOnline()) continue
            val sent = outbox.flush(cloud)
            if (sent == 0) continue
            if (outbox.count.first() == 0) {
                reduce { it.copy(syncStatus = SyncStatus.SYNCED, lastSync = timeFormat.format(Date())) }
                notify("Мережа відновлена: синхронізовано $sent записів")
            }
        }
    }
}
