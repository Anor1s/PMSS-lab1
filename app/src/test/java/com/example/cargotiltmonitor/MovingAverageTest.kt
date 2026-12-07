package com.example.cargotiltmonitor

import com.example.cargotiltmonitor.processing.MovingAverage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MovingAverageTest {

    // Один викид (удар/шум) серед спокійних вимірів не повинен давати «НЕБЕЗПЕКУ»
    @Test
    fun singleSpikeIsSuppressed() {
        val f = MovingAverage(8)
        repeat(7) { f.add(0f, 9.81f, 0f) }
        f.add(0f, 0f, 9.81f)               // миттєвий викид: сирий кут = 90°
        assertTrue(f.z < 1.5f)
        assertTrue(f.y > 8f)
    }

    // Стійкий нахил фільтр пропускає: значення сходиться до реального
    @Test
    fun sustainedTiltPassesThrough() {
        val f = MovingAverage(8)
        repeat(20) { f.add(0f, 0f, 9.81f) }
        assertEquals(9.81f, f.z, 0.01f)
        assertEquals(0f, f.y, 0.01f)
    }
}