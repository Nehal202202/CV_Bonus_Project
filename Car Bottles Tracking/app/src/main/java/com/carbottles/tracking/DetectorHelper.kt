package com.carbottles.tracking

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.gpu.GpuDelegate
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

class DetectorHelper(private val context: Context) {

    companion object {
        const val MODEL_FILE = "model.tflite"
        const val LABELS_FILE = "labels.txt"
        const val INPUT_SIZE = 640
        const val CONFIDENCE_THRESHOLD = 0.4f
        const val IOU_THRESHOLD = 0.5f
    }

    private var interpreter: Interpreter? = null
    private var labels: List<String> = emptyList()
    var isModelLoaded = false
        private set

    // Output shape: [1, 4+numClasses, 8400] — standard YOLOv8 TFLite export
    private var numClasses = 0

    fun setup() {
        try {
            labels = loadLabels()
            numClasses = labels.size
            val model = loadModelFile()
            val options = Interpreter.Options().apply {
                numThreads = 4
                // Uncomment to use GPU delegate if supported:
                // addDelegate(GpuDelegate())
            }
            interpreter = Interpreter(model, options)
            isModelLoaded = true
        } catch (e: Exception) {
            isModelLoaded = false
        }
    }

    fun detect(bitmap: Bitmap): List<BoundingBox> {
        if (!isModelLoaded || interpreter == null) return emptyList()

        val resized = Bitmap.createScaledBitmap(bitmap, INPUT_SIZE, INPUT_SIZE, false)
        val inputBuffer = bitmapToByteBuffer(resized)

        // Output: [1, 4+numClasses, 8400]
        val numAnchors = 8400
        val outputArray = Array(1) { Array(4 + numClasses) { FloatArray(numAnchors) } }

        interpreter!!.run(inputBuffer, outputArray)

        return parseOutput(outputArray[0], bitmap.width, bitmap.height)
    }

    private fun parseOutput(output: Array<FloatArray>, imgWidth: Int, imgHeight: Int): List<BoundingBox> {
        val numAnchors = output[0].size
        val boxes = mutableListOf<BoundingBox>()

        for (i in 0 until numAnchors) {
            val cx = output[0][i]
            val cy = output[1][i]
            val w  = output[2][i]
            val h  = output[3][i]

            var maxConf = 0f
            var classId = 0
            for (c in 0 until numClasses) {
                val conf = output[4 + c][i]
                if (conf > maxConf) {
                    maxConf = conf
                    classId = c
                }
            }

            if (maxConf < CONFIDENCE_THRESHOLD) continue

            // YOLOv8 coords are normalized to [0, 1] relative to INPUT_SIZE
            val x1 = ((cx - w / 2f) / INPUT_SIZE) * imgWidth
            val y1 = ((cy - h / 2f) / INPUT_SIZE) * imgHeight
            val x2 = ((cx + w / 2f) / INPUT_SIZE) * imgWidth
            val y2 = ((cy + h / 2f) / INPUT_SIZE) * imgHeight

            boxes.add(BoundingBox(
                x1 = x1.coerceIn(0f, imgWidth.toFloat()),
                y1 = y1.coerceIn(0f, imgHeight.toFloat()),
                x2 = x2.coerceIn(0f, imgWidth.toFloat()),
                y2 = y2.coerceIn(0f, imgHeight.toFloat()),
                confidence = maxConf,
                classId = classId,
                label = labels.getOrElse(classId) { "class$classId" }
            ))
        }

        return applyNms(boxes)
    }

    private fun applyNms(boxes: List<BoundingBox>): List<BoundingBox> {
        val sorted = boxes.sortedByDescending { it.confidence }.toMutableList()
        val result = mutableListOf<BoundingBox>()

        while (sorted.isNotEmpty()) {
            val best = sorted.removeAt(0)
            result.add(best)
            sorted.removeAll { iou(best, it) > IOU_THRESHOLD && it.classId == best.classId }
        }
        return result
    }

    private fun iou(a: BoundingBox, b: BoundingBox): Float {
        val interX1 = maxOf(a.x1, b.x1)
        val interY1 = maxOf(a.y1, b.y1)
        val interX2 = minOf(a.x2, b.x2)
        val interY2 = minOf(a.y2, b.y2)
        val interArea = maxOf(0f, interX2 - interX1) * maxOf(0f, interY2 - interY1)
        val unionArea = a.area + b.area - interArea
        return if (unionArea > 0f) interArea / unionArea else 0f
    }

    private fun bitmapToByteBuffer(bitmap: Bitmap): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(1 * INPUT_SIZE * INPUT_SIZE * 3 * 4)
        buffer.order(ByteOrder.nativeOrder())
        val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
        bitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        for (pixel in pixels) {
            buffer.putFloat(((pixel shr 16) and 0xFF) / 255f) // R
            buffer.putFloat(((pixel shr 8) and 0xFF) / 255f)  // G
            buffer.putFloat((pixel and 0xFF) / 255f)           // B
        }
        return buffer
    }

    private fun loadModelFile(): MappedByteBuffer {
        val fd = context.assets.openFd(MODEL_FILE)
        val stream = FileInputStream(fd.fileDescriptor)
        return stream.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
    }

    private fun loadLabels(): List<String> {
        return context.assets.open(LABELS_FILE)
            .bufferedReader()
            .readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    fun close() {
        interpreter?.close()
    }
}
