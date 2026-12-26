package com.phlox.tvwebbrowser.player

import android.app.ActivityManager
import android.content.Context

/**
 * How much of a video the built-in player keeps loaded. ExoPlayer loads 50 seconds ahead up to about 138 MB, which
 * is most of what an app may take on a TV with 1 to 2 GB: the system then kills the page behind the player. Such
 * devices get a smaller limit; the others keep the defaults of ExoPlayer.
 */
object BufferBudget {
    private const val MIB = 1024 * 1024
    private const val GIB = 1024L * MIB

    /** Bytes; null for the default of ExoPlayer */
    fun bytesFor(context: Context): Int? {
        val activityManager = context.getSystemService(ActivityManager::class.java) ?: return null
        val memory = ActivityManager.MemoryInfo().also { activityManager.getMemoryInfo(it) }
        return bytesFor(activityManager.isLowRamDevice, memory.totalMem)
    }

    /** [totalMemory]: the memory the kernel has, a little less than the RAM of the device (0 when unknown) */
    fun bytesFor(lowRamDevice: Boolean, totalMemory: Long): Int? = when {
        lowRamDevice || totalMemory in 1 until 3 * GIB / 2 -> 40 * MIB
        totalMemory in 1 until 5 * GIB / 2 -> 64 * MIB
        else -> null
    }
}
