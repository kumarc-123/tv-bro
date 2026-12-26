package com.phlox.tvwebbrowser.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BufferBudgetTest {
    private val mib = 1024 * 1024
    private val gib = 1024L * mib

    @Test
    fun devicesShortOfMemoryLoadLess() {
        assertEquals(40 * mib, BufferBudget.bytesFor(false, gib))
        assertEquals(64 * mib, BufferBudget.bytesFor(false, 2 * gib))
        assertEquals(40 * mib, BufferBudget.bytesFor(true, 3 * gib))
    }

    @Test
    fun othersKeepTheDefaultOfThePlayer() {
        assertNull(BufferBudget.bytesFor(false, 3 * gib))
        assertNull(BufferBudget.bytesFor(false, 0))
    }
}
