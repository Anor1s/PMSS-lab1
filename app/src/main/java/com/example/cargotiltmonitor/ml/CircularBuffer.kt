package com.example.cargotiltmonitor.ml

class CircularBuffer(private val size: Int) {
    private val data = FloatArray(size * 3)
    private var head = 0
    var count = 0
        private set

    val isFull: Boolean get() = count == size

    fun add(x: Float, y: Float, z: Float) {
        val i = head * 3
        data[i] = x; data[i + 1] = y; data[i + 2] = z
        head = (head + 1) % size
        if (count < size) count++
    }

    // Копія вікна від найстарішого до найновішого
    fun toArray(): FloatArray {
        val out = FloatArray(count * 3)
        val start = if (isFull) head else 0
        for (k in 0 until count) {
            val src = ((start + k) % size) * 3
            out[k * 3] = data[src]; out[k * 3 + 1] = data[src + 1]; out[k * 3 + 2] = data[src + 2]
        }
        return out
    }

    fun clear() { head = 0; count = 0 }
}