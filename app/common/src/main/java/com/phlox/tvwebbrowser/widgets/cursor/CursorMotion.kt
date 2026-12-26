package com.phlox.tvwebbrowser.widgets.cursor

/**
 * The speed of the virtual cursor over time. Speeds are in pixels per frame of a 60 Hz display, as the settings
 * mean them, but a step follows the time that passed: the cursor crosses the screen as fast on a TV that drops
 * frames, or shows 24 or 120 of them a second. No views and no clock of its own.
 */
class CursorMotion {
    /** Pixels per 60 Hz frame */
    private var speed = 0f

    fun stop() {
        speed = 0f
    }

    /**
     * The way to go in the [elapsedMs] since the previous step, pixels. [acceleration]: pixels per frame gained in a
     * millisecond, up to [maxSpeed]. A long pause counts as [MAX_STEP_MS]: the cursor does not jump after it.
     */
    fun step(elapsedMs: Long, acceleration: Float, maxSpeed: Float): Float {
        val elapsed = elapsedMs.coerceIn(0, MAX_STEP_MS)
        speed = (speed + acceleration * elapsed).coerceAtMost(maxSpeed)
        return speed * elapsed / FRAME_MS
    }

    companion object {
        const val FRAME_MS = 1000f / 60f
        const val MAX_STEP_MS = 100L
    }
}
