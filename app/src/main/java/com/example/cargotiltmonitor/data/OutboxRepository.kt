package com.example.cargotiltmonitor.data

import com.example.cargotiltmonitor.repository.SensorReading
import com.example.cargotiltmonitor.repository.SensorRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

object OutboxConfig {
    const val MAX_PENDING = 5000       // ліміт черги: при переповненні видаляються найстаріші
    const val TRIM_EVERY = 50
    const val FLUSH_BATCH = 50
    const val FLUSH_INTERVAL_MS = 5000L
}

class OutboxRepository(private val dao: PendingDao) {

    val count: Flow<Int> = dao.observeCount()
    private var added = 0

    // Помилка запису (наприклад, закінчилось місце) не валить додаток, а повертається як Result
    suspend fun add(r: SensorReading): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            dao.insert(PendingUpload(x = r.x, y = r.y, z = r.z, tilt = r.tilt, timestamp = r.timestamp))
            if (++added % OutboxConfig.TRIM_EVERY == 0) dao.trim(OutboxConfig.MAX_PENDING)
        }
    }

    // Відправка від найстарішого до найновішого; при першій помилці зупиняємось (запис лишається в черзі)
    suspend fun flush(cloud: SensorRepository): Int = withContext(Dispatchers.IO) {
        var sent = 0
        while (true) {
            val batch = dao.oldest(OutboxConfig.FLUSH_BATCH)
            if (batch.isEmpty()) break
            for (p in batch) {
                if (cloud.save(SensorReading(p.x, p.y, p.z, p.tilt, p.timestamp)).isFailure) return@withContext sent
                dao.delete(p.id)
                sent++
            }
        }
        sent
    }
}