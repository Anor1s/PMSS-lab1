package com.example.cargotiltmonitor.ml

import android.content.Context
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

data class Classification(val index: Int, val confidence: Float, val probs: List<Float>)

// Обгортка над TensorFlow Lite: вхід [1, 20, 3] (g), вихід [1, 3] (ймовірності класів)
class ActivityClassifier(context: Context) : AutoCloseable {

    private val interpreter = Interpreter(loadModelFile(context))
    private val output = Array(1) { FloatArray(MlConfig.LABELS.size) }
    private var closed = false

    // Вікно у вигляді плоского масиву [x0,y0,z0, x1,y1,z1, ...] в одиницях g
    @Synchronized
    fun classify(window: FloatArray): Classification {
        check(!closed) { "Classifier closed" }
        val n = MlConfig.WINDOW_SIZE
        val input = Array(1) { Array(n) { i -> floatArrayOf(window[i * 3], window[i * 3 + 1], window[i * 3 + 2]) } }
        interpreter.run(input, output)
        val p = output[0]
        var best = 0
        for (i in p.indices) if (p[i] > p[best]) best = i
        return Classification(best, p[best], p.toList())
    }

    @Synchronized
    override fun close() {
        closed = true
        interpreter.close()
    }

    private fun loadModelFile(context: Context): MappedByteBuffer {
        val fd = context.assets.openFd(MlConfig.MODEL_FILE)
        return FileInputStream(fd.fileDescriptor).use {
            it.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
        }
    }
}