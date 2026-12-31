package com.phlox.tvwebbrowser.activity.main.view

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.phlox.tvwebbrowser.R
import com.phlox.tvwebbrowser.activity.main.VideoModeController
import com.phlox.tvwebbrowser.webengine.MediaState
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The seek bar on a 1080p TV. The pictures of it are kept in build/video-osd */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w960dp-h540dp-land-xhdpi")
class VideoOsdPictureTest {
    /** AppCompat tints the glyphs, as in the browser activity */
    class ThemedActivity : AppCompatActivity() {
        override fun onCreate(savedInstanceState: Bundle?) {
            setTheme(R.style.Theme_TVBro)
            super.onCreate(savedInstanceState)
        }
    }

    private fun picture(name: String, delta: Double?, held: Boolean) {
        val activity = Robolectric.buildActivity(ThemedActivity::class.java).setup().get()
        val view = VideoOsdView(ContextThemeWrapper(activity, R.style.ThemeOverlay_TVBro_Video))
        activity.setContentView(view)
        view.setInfo("The Konkan line at dawn", "TV Bro player · 1080p · HLS")
        view.render(VideoModeController.Osd(MediaState(true, 1880.0, 3242.0, true, at = SystemClock.elapsedRealtime()), delta?.let { 1880.0 + it }, delta,
            "Video settings", "Site player", held))
        view.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, 1920, 600)
        val bitmap = Bitmap.createBitmap(1920, 600, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap).apply { drawColor(Color.DKGRAY) })
        File("build/video-osd/$name.png").apply { parentFile!!.mkdirs() }.outputStream()
            .use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }

    @Test fun aPress() = picture("press", 10.0, false)
    @Test fun aHeldKey() = picture("held", -270.0, true)
    @Test fun itPlays() = picture("plays", null, false)
}
