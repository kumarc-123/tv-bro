package com.phlox.tvwebbrowser.widgets.cursor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CursorMotionTest {
    /** The way in a second at full speed, a frame every [frameMs] */
    private fun wayInASecond(frameMs: Long): Float {
        val motion = CursorMotion()
        repeat(100) { motion.step(100, 1f, 60f) }
        var way = 0f
        repeat((1000 / frameMs).toInt()) { way += motion.step(frameMs, 1f, 60f) }
        return way
    }

    @Test
    fun theCursorIsAsFastWhenFramesAreDropped() {
        assertEquals(3600f, wayInASecond(10), 1f)
        assertEquals(3600f, wayInASecond(20), 1f)
        assertEquals(3600f, wayInASecond(50), 1f)
    }

    @Test
    fun itSpeedsUpToTheCap() {
        val motion = CursorMotion()
        val steps = List(10) { motion.step(16, 0.5f, 40f) }
        assertTrue(steps[1] > steps[0])
        assertEquals(40f * 16 / CursorMotion.FRAME_MS, steps.last(), 0.01f)
    }

    @Test
    fun itDoesNotJumpAfterAPause() {
        val motion = CursorMotion()
        repeat(100) { motion.step(16, 1f, 10f) }
        assertEquals(10f * CursorMotion.MAX_STEP_MS / CursorMotion.FRAME_MS, motion.step(5000, 1f, 10f), 0.01f)
    }

    @Test
    fun aStoppedCursorStartsSlowAgain() {
        val motion = CursorMotion()
        val first = motion.step(16, 0.1f, 40f)
        repeat(50) { motion.step(16, 0.1f, 40f) }
        motion.stop()
        assertEquals(first, motion.step(16, 0.1f, 40f), 0f)
    }
}
