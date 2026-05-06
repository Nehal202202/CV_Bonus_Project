package com.carbottles.tracking

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View

class OverlayView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private val carPaint = Paint().apply {
        color = Color.parseColor("#2196F3") // blue
        style = Paint.Style.STROKE
        strokeWidth = 5f
    }
    private val bottlePaint = Paint().apply {
        color = Color.parseColor("#4CAF50") // green
        style = Paint.Style.STROKE
        strokeWidth = 5f
    }
    private val fallenPaint = Paint().apply {
        color = Color.parseColor("#F44336") // red
        style = Paint.Style.STROKE
        strokeWidth = 5f
    }
    private val textPaint = Paint().apply {
        color = Color.WHITE
        textSize = 36f
        typeface = Typeface.DEFAULT_BOLD
    }
    private val textBgPaint = Paint().apply {
        style = Paint.Style.FILL
    }

    private var detections: List<BoundingBox> = emptyList()
    private var fallenIds: Set<Int> = emptySet()
    private var scaleX = 1f
    private var scaleY = 1f

    // Call this to update what gets drawn
    fun setResults(boxes: List<BoundingBox>, fallenClassIds: Set<Int>, imageWidth: Int, imageHeight: Int) {
        detections = boxes
        fallenIds = fallenClassIds
        scaleX = width.toFloat() / imageWidth
        scaleY = height.toFloat() / imageHeight
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        for (box in detections) {
            val left   = box.x1 * scaleX
            val top    = box.y1 * scaleY
            val right  = box.x2 * scaleX
            val bottom = box.y2 * scaleY

            val isCar = box.label.contains("car", ignoreCase = true)
            val isFallen = box.classId in fallenIds ||
                    box.label.contains("fallen", ignoreCase = true)

            val paint = when {
                isCar    -> carPaint
                isFallen -> fallenPaint
                else     -> bottlePaint
            }
            canvas.drawRect(left, top, right, bottom, paint)

            val label = "${box.label} ${"%.0f".format(box.confidence * 100)}%"
            val textWidth = textPaint.measureText(label)
            textBgPaint.color = paint.color
            canvas.drawRect(left, top - 44f, left + textWidth + 8f, top, textBgPaint)
            canvas.drawText(label, left + 4f, top - 10f, textPaint)
        }
    }
}
