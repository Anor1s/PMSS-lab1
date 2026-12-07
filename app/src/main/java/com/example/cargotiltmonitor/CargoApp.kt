package com.example.cargotiltmonitor

import android.app.Application
import com.example.cargotiltmonitor.di.AppContainer

class CargoApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}