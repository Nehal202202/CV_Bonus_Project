package com.carbottles.tracking

data class BoundingBox(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val confidence: Float,
    val classId: Int,
    val label: String
) {
    val centerX get() = (x1 + x2) / 2f
    val centerY get() = (y1 + y2) / 2f
    val width get() = x2 - x1
    val height get() = y2 - y1
    val area get() = width * height
}
