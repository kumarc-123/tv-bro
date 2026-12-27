package com.phlox.tvwebbrowser.activity.main

import android.view.KeyEvent
import com.phlox.tvwebbrowser.webengine.MediaCommand

/** The media keys that are no shortcuts: a key for Play and one for Pause, the skip keys */
object MediaKeys {
    /** As the buttons of most players */
    const val SKIP_SECONDS = VideoModeController.STEP

    fun commandOf(keyCode: Int): MediaCommand? = when (keyCode) {
        KeyEvent.KEYCODE_MEDIA_PLAY -> MediaCommand.PLAY
        KeyEvent.KEYCODE_MEDIA_PAUSE -> MediaCommand.PAUSE
        KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD, KeyEvent.KEYCODE_MEDIA_STEP_BACKWARD -> MediaCommand.REWIND
        KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD, KeyEvent.KEYCODE_MEDIA_STEP_FORWARD -> MediaCommand.FAST_FORWARD
        else -> null
    }
}
