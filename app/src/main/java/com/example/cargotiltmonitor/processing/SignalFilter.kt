package com.example.cargotiltmonitor.processing

object FilterConfig {
    const val WINDOW = 8   // скільки останніх вимірів усереднюється (шумопоглинання)
}

// Ковзне середнє по осях: гасить одиничні викиди й дрібний шум, щоб не було хибних спрацювань
class MovingAverage(private val size: Int = FilterConfig.WINDOW) {
    private val data = FloatArray(size * 3)
    private var head = 0
    private var count = 0
    var x = 0f
        private set
    var y = 0f
        private set
    var z = 0f
        private set

    fun add(ix: Float, iy: Float, iz: Float) {
        val i = head * 3
        data[i] = ix; data[i + 1] = iy; data[i + 2] = iz
        head = (head + 1) % size
        if (count < size) count++
        var sx = 0f; var sy = 0f; var sz = 0f
        for (k in 0 until count) { sx += data[k * 3]; sy += data[k * 3 + 1]; sz += data[k * 3 + 2] }
        x = sx / count; y = sy / count; z = sz / count
    }

    fun reset() { head = 0; count = 0 }
}