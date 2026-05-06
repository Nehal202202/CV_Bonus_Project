package com.carbottles.tracking

class BottleTracker {

    companion object {
        // How much the center must move (as fraction of image size) to count as fallen
        private const val POSITION_CHANGE_THRESHOLD = 0.12f
        // How much the box area must change (as fraction) to count as fallen
        private const val AREA_CHANGE_THRESHOLD = 0.35f
        // Max distance to match a detection to a tracked bottle across frames
        private const val MATCH_DISTANCE_THRESHOLD = 0.15f
    }

    private data class TrackedBottle(
        val id: Int,
        val initialCenterX: Float,
        val initialCenterY: Float,
        val initialArea: Float,
        var lastCenterX: Float,
        var lastCenterY: Float,
        var lastArea: Float,
        var fallen: Boolean = false
    )

    private val trackedBottles = mutableMapOf<Int, TrackedBottle>()
    private var nextId = 0
    var fallenCount = 0
        private set

    // Returns how many new bottles fell this frame
    fun update(detections: List<BoundingBox>): Int {
        val bottleDetections = detections.filter { it.label.contains("bottle", ignoreCase = true) }
        val newlyFallen = mutableSetOf<Int>()

        val matched = mutableSetOf<Int>()

        for (box in bottleDetections) {
            val trackId = findClosestTrack(box, matched)
            if (trackId != null) {
                matched.add(trackId)
                val track = trackedBottles[trackId]!!
                if (!track.fallen && hasFallen(track, box)) {
                    track.fallen = true
                    newlyFallen.add(trackId)
                }
                track.lastCenterX = box.centerX
                track.lastCenterY = box.centerY
                track.lastArea = box.area
            } else {
                val id = nextId++
                trackedBottles[id] = TrackedBottle(
                    id = id,
                    initialCenterX = box.centerX,
                    initialCenterY = box.centerY,
                    initialArea = box.area,
                    lastCenterX = box.centerX,
                    lastCenterY = box.centerY,
                    lastArea = box.area
                )
            }
        }

        fallenCount += newlyFallen.size
        return newlyFallen.size
    }

    fun reset() {
        trackedBottles.clear()
        nextId = 0
        fallenCount = 0
    }

    private fun findClosestTrack(box: BoundingBox, alreadyMatched: Set<Int>): Int? {
        var bestId: Int? = null
        var bestDist = MATCH_DISTANCE_THRESHOLD

        for ((id, track) in trackedBottles) {
            if (id in alreadyMatched) continue
            val dx = box.centerX - track.lastCenterX
            val dy = box.centerY - track.lastCenterY
            val dist = Math.sqrt((dx * dx + dy * dy).toDouble()).toFloat()
            if (dist < bestDist) {
                bestDist = dist
                bestId = id
            }
        }
        return bestId
    }

    private fun hasFallen(track: TrackedBottle, current: BoundingBox): Boolean {
        val dx = current.centerX - track.initialCenterX
        val dy = current.centerY - track.initialCenterY
        val positionChange = Math.sqrt((dx * dx + dy * dy).toDouble()).toFloat()

        val areaChange = if (track.initialArea > 0f)
            Math.abs(current.area - track.initialArea) / track.initialArea
        else 0f

        return positionChange > POSITION_CHANGE_THRESHOLD || areaChange > AREA_CHANGE_THRESHOLD
    }
}
