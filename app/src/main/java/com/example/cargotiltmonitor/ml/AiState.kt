package com.example.cargotiltmonitor.ml

data class AiState(
    val index: Int = -1,                 // -1 = ще немає результату
    val confidence: Float = 0f,
    val probs: List<Float> = emptyList(),
    val fill: Int = 0,                   // скільки вимірів уже в буфері
    val unavailable: Boolean = false     // модель не завантажилась
) {
    val ready: Boolean get() = index >= 0
}