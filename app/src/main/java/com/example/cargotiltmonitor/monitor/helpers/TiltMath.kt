package com.example.cargotiltmonitor.monitor.helpers

import com.example.cargotiltmonitor.monitor.MonitorStatus
import kotlin.math.acos
import kotlin.math.sqrt

object TiltConfig {
    const val WARNING_ANGLE = 15f   // градуси
    const val DANGER_ANGLE = 30f    // градуси
    const val MIN_GRAVITY = 0.1f    // нижче — вектор тяжіння вважаємо нульовим
}

object TiltMath {
    // Кут між вектором тяжіння та віссю Y (від вертикалі), в градусах
    fun tilt(x: Float, y: Float, z: Float): Float {
        val g = sqrt(x * x + y * y + z * z)
        return if (g > TiltConfig.MIN_GRAVITY) {
            Math.toDegrees(acos((y / g).coerceIn(-1f, 1f)).toDouble()).toFloat()
        } else 0f
    }

    fun statusFor(tilt: Float): MonitorStatus = when {
        tilt < TiltConfig.WARNING_ANGLE -> MonitorStatus.NORMAL
        tilt < TiltConfig.DANGER_ANGLE -> MonitorStatus.WARNING
        else -> MonitorStatus.DANGER
    }
}
