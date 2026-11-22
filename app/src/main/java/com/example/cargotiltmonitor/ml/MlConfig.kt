package com.example.cargotiltmonitor.ml

object MlConfig {
    const val MODEL_FILE = "motion_classifier.tflite"
    const val WINDOW_SIZE = 20             // вимірів у вікні
    const val SAMPLE_INTERVAL_MS = 50L     // 20 Гц → вікно = 1 секунда
    const val INFER_INTERVAL_MS = 250L     // класифікація 4 рази на секунду
    const val GRAVITY = 9.81f              // м/с² → g (вхід моделі)
    const val MIN_CONFIDENCE = 0.7f        // мінімальна впевненість для реакції на «Аномалію»
    const val ANOMALY_HOLD_MS = 3000L      // скільки тримати актуатори після аномалії
    const val FAST_WRITE_INTERVAL_MS = 250L // частота запису в БД при русі (ЛР №5)

    // Порядок збігається з виходом моделі
    val LABELS = listOf("Спокій", "Рух", "Аномалія")
    const val IDX_MOTION = 1
    const val IDX_ANOMALY = 2
}