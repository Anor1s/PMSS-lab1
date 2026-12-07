package com.example.cargotiltmonitor.repository

object CloudConfig {

    const val URL = "https://webhook.site/0beedf5b-0fe4-4cdb-b97b-c03d99992187"
    const val BASE_URL = "https://webhook.site/"

    // Канал команд (Cloud-to-Device): JSON-документ, який редагується вручну
    const val COMMAND_URL = "https://jsonblob.com/api/jsonBlob/001a20544-3c1a-7883-8027-0160b3d151d4"
    const val POLL_INTERVAL_MS = 3000L  // як часто опитувати хмару на нові команди (мс)

    const val DEVICE_ID = "cargo-tilt-01"
    const val SENSOR_TYPE = "accelerometer"

    const val SEND_INTERVAL_MS = 20000L // як часто слати дані (мс): раз на 20 с
    const val SEND_DELTA_DEG = 5f       // слати раніше, якщо кут змінився на 5° і більше
    const val MIN_GAP_MS = 5000L        // мінімальна пауза між відправками (мс)
    const val TIMEOUT_S = 10L           // таймаут відповіді сервера, секунд
}