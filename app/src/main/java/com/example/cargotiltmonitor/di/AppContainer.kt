package com.example.cargotiltmonitor.di

import android.app.Application
import com.example.cargotiltmonitor.actuators.SmartActuator
import com.example.cargotiltmonitor.data.AppDatabase
import com.example.cargotiltmonitor.data.HistoryRepository
import com.example.cargotiltmonitor.data.OutboxRepository
import com.example.cargotiltmonitor.helpers.BleHub
import com.example.cargotiltmonitor.helpers.IBleConnector
import com.example.cargotiltmonitor.helpers.NetworkChecker
import com.example.cargotiltmonitor.helpers.SensorReader
import com.example.cargotiltmonitor.ml.ActivityClassifier
import com.example.cargotiltmonitor.repository.CloudClient
import com.example.cargotiltmonitor.repository.SensorRepository
import com.example.cargotiltmonitor.scenario.ScenarioStore

// Manual DI: усі залежності створюються в одному місці й передаються у ViewModel через конструктор
class AppContainer(private val app: Application) {
    private val db: AppDatabase by lazy { AppDatabase.getInstance(app) }
    val history: HistoryRepository by lazy { HistoryRepository(db.sensorDao()) }
    val outbox: OutboxRepository by lazy { OutboxRepository(db.pendingDao()) }
    val cloud: SensorRepository by lazy { SensorRepository(CloudClient.api) }
    val scenarios: ScenarioStore by lazy { ScenarioStore(app) }
    val classifier: ActivityClassifier? by lazy { runCatching { ActivityClassifier(app) }.getOrNull() }
    val network: NetworkChecker by lazy { NetworkChecker(app) }
    val sensorReader: SensorReader by lazy { SensorReader(app) }
    val actuator: SmartActuator by lazy { SmartActuator(app) }
    val ble: IBleConnector get() = BleHub.connector
}