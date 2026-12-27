package com.phlox.tvwebbrowser.activity.main

import android.view.KeyEvent
import com.phlox.tvwebbrowser.webengine.MediaCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaKeysTest {
    @Test
    fun theKeysOfRemotesThatAreNoShortcutsHaveACommand() {
        assertEquals(MediaCommand.PLAY, MediaKeys.commandOf(KeyEvent.KEYCODE_MEDIA_PLAY))
        assertEquals(MediaCommand.PAUSE, MediaKeys.commandOf(KeyEvent.KEYCODE_MEDIA_PAUSE))
        assertEquals(MediaCommand.REWIND, MediaKeys.commandOf(KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD))
        assertEquals(MediaCommand.FAST_FORWARD, MediaKeys.commandOf(KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD))
        //these are shortcuts the user can change
        assertNull(MediaKeys.commandOf(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
        assertNull(MediaKeys.commandOf(KeyEvent.KEYCODE_MEDIA_REWIND))
    }
}
