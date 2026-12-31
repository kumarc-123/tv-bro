package com.phlox.tvwebbrowser.home

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowInstrumentation
import java.io.File

/** The home screen on a 1080p TV: the remote goes over it. The pictures of it are kept in build/home-screen */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w960dp-h540dp-land-xhdpi")
class HomeScreenTest {
    private val log = ArrayList<String>()
    private val actions = object : HomeActions {
        override fun search() { log += "search" }
        override fun voiceSearch() { log += "voice" }
        override fun open(url: String) { log += url }
        override fun carryOn(video: WatchedVideo) { log += "carry on ${video.title}" }
        override fun forget(video: WatchedVideo) { log += "forget ${video.title}" }
        override fun addSite() { log += "add" }
        override fun editSite(site: HomeSite) { log += "edit ${site.name}" }
        override fun addSiteOf(url: String) { log += "add site of $url" }
        override fun bookmarks() { log += "bookmarks" }
        override fun history() { log += "history" }
    }
    private var focused: HomeFocus? = null
    private var request by mutableStateOf<HomeFocusRequest?>(null)
    private lateinit var view: ComposeView

    private fun show(state: HomeState) {
        //a remote, not a finger
        ShadowInstrumentation.getInstrumentation().setInTouchMode(false)
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        view = ComposeView(activity)
        activity.setContentView(view)
        view.setContent { HomeScreen(state, actions, request, loadLogo = ::logo) { focused = it } }
        idle()
    }

    private suspend fun logo(url: String): ImageBitmap? {
        val colors = listOf(Color.RED, Color.rgb(30, 90, 200), Color.rgb(20, 150, 90))
        val number = Regex("site(\\d)").find(url)?.groupValues?.get(1)?.toInt() ?: return null
        if (number % 4 == 0) return null
        return Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawCircle(32f, 32f, 32f, Paint().apply { color = colors[number % 3] })
        }.asImageBitmap()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun focus(item: HomeFocus) {
        view.requestFocus()
        request = HomeFocusRequest(item)
        idle()
    }

    private fun press(vararg keys: Int) {
        for (key in keys) {
            view.rootView.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
            view.rootView.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
            idle()
        }
    }

    private fun save(name: String) {
        val picture = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(picture))
        val file = File("build/home-screen/$name.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun picture(): File {
        val bitmap = Bitmap.createBitmap(740, 416, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(230, 180, 110))
        canvas.drawCircle(520f, 170f, 60f, Paint().apply { color = Color.rgb(255, 230, 160) })
        canvas.drawRect(0f, 260f, 740f, 416f, Paint().apply { color = Color.rgb(20, 50, 48) })
        return File.createTempFile("page", ".png").also { file ->
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private val sites = listOf("Rail Films", "YouTube", "Vimeo", "Archive.org", "TED", "NPTEL", "Khan Academy", "NASA")
        .mapIndexed { i, name -> HomeSite(name, "https://site${i + 1}.example/", i) }

    private fun full() = HomeState(sites, canEditSites = true, videos = listOf(
        HomeVideo(WatchedVideo("https://site1.example/a", "The Konkan line at dawn", 1880.0, 3242.0, 2), "Rail Films", picture()),
        HomeVideo(WatchedVideo("https://site1.example/b", "Night mail to Hubballi", 725.0, 2460.0, 1), "Rail Films", null)
    ), lastPage = "https://last.example/", voiceSearch = true)

    @Test
    fun theRemoteGoesOverTheKeys() {
        show(full())
        focus(HomeFocus.KEY_1)
        assertEquals(HomeFocus.KEY_1, focused)
        //the picture of the video is read on another thread
        repeat(50) { Thread.sleep(10); idle() }
        save("home")

        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(HomeFocus.KEY_2, focused)
        press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(HomeFocus.KEY_5, focused)
        assertEquals(listOf("https://site5.example/"), log)
        press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(HomeFocus.KEY_0, focused)
        press(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals("bookmarks", log.last())
    }

    @Test
    fun theVideosAndTheSearchAreLeftOfTheKeys() {
        show(full())
        focus(HomeFocus.VIDEO)
        save("video-focused")
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals("carry on The Konkan line at dawn", log.last())
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(HomeFocus.NEXT_VIDEO, focused)
        press(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_UP)
        assertEquals(HomeFocus.SEARCH, focused)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(HomeFocus.VOICE, focused)
    }

    @Test
    fun anEmptyScreenOffersToAddASite() {
        show(HomeState(canEditSites = true))
        focus(HomeFocus.KEY_1)
        save("empty")
        assertEquals(HomeFocus.KEY_1, focused)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf("add"), log)
    }

    @Test
    fun aPageOnItsWayIsNamed() {
        show(full().copy(opening = "kino.example"))
        save("opening")
        press(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(emptyList<String>(), log)
    }

    @Test
    fun theFocusOfAnItemThatIsGoneGoesToTheFirstOne() {
        show(HomeState(sites.take(2)))
        focus(HomeFocus.VIDEO)
        assertEquals(HomeFocus.KEY_1, focused)
    }
}
