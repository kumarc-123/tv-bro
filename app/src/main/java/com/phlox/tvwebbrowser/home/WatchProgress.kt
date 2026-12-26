package com.phlox.tvwebbrowser.home

import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import androidx.annotation.MainThread
import com.phlox.tvwebbrowser.data.HistoryRepository
import com.phlox.tvwebbrowser.utils.SerialWriteQueue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * The unfinished videos of a profile, kept in [dir] (`videos.json` and the pictures of their pages) so the home
 * screen can offer them ([WatchList] has the rules). Everything goes through the queue of [writes], one by one. They
 * are part of the browsing history: what is deleted there is deleted here too ([HistoryRepository.follower]).
 */
class WatchProgress(private val dir: File, private val writes: SerialWriteQueue) : HistoryRepository.Follower {
    companion object {
        private const val TAG = "WatchProgress"
        private const val FILE = "videos.json"
        /** The home screen shows them about 370 dp wide */
        private const val PICTURE_WIDTH = 740
        private const val PICTURE_QUALITY = 80

        fun toJson(videos: List<WatchedVideo>): String = JSONArray().apply {
            for (video in videos) put(JSONObject().apply {
                put("url", video.url)
                put("title", video.title)
                put("position", video.position)
                put("duration", video.duration)
                put("updated", video.updated)
                video.picture?.let { put("picture", it) }
            })
        }.toString()

        fun fromJson(text: String): List<WatchedVideo> {
            val array = JSONArray(text)
            return (0 until array.length()).map { i ->
                val json = array.getJSONObject(i)
                WatchedVideo(json.getString("url"), json.optString("title"), json.getDouble("position"),
                    json.getDouble("duration"), json.getLong("updated"), json.optString("picture").ifEmpty { null })
            }
        }
    }

    private val _videos = MutableStateFlow<List<WatchedVideo>>(emptyList())
    /** The latest first; empty until [load] */
    val videos: StateFlow<List<WatchedVideo>> = _videos.asStateFlow()
    private var loaded = false

    @MainThread
    fun load() {
        if (!loaded) writes.enqueue { ensureLoaded() }
    }

    @MainThread
    fun record(url: String, title: String, position: Double, duration: Double?) {
        val now = System.currentTimeMillis()
        change { WatchList.record(it, url, title, position, duration, now) }
    }

    /** The [picture] of the page [url]: kept if one of its videos is in the list. It may be drawn over later */
    @MainThread
    fun setPicture(url: String, picture: Bitmap) {
        //before the first load nothing was recorded in this process, so the page has no new video
        if (WatchList.find(_videos.value, url) == null || picture.width == 0) return
        val width = PICTURE_WIDTH.coerceAtMost(picture.width)
        val height = (picture.height.toLong() * width / picture.width).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(picture, width, height, true)
        //the same bitmap comes back when its size fits
        val copy = if (scaled === picture) picture.copy(Bitmap.Config.RGB_565, false) ?: return else scaled
        writes.enqueue {
            ensureLoaded()
            val name = withContext(Dispatchers.IO) { writePicture(copy) } ?: return@enqueue
            val video = WatchList.find(_videos.value, url)
            update(if (video == null) _videos.value else _videos.value.map { if (it === video) it.copy(picture = name) else it })
            deleteUnusedPictures()
        }
    }

    /** Its directory is deleted, after the pending writes: nothing of it stays in memory, and nothing is written */
    @MainThread
    fun onFilesDeleted() {
        loaded = false
        _videos.value = emptyList()
    }

    fun pictureFile(video: WatchedVideo): File? = video.picture?.let { File(dir, it) }

    @MainThread
    fun remove(url: String) = change { WatchList.forget(it, listOf(url)) }

    override fun onDeleted(urls: Collection<String>) = change { WatchList.forget(it, urls) }

    override fun onDeletedBefore(time: Long) = change { WatchList.forgetBefore(it, time) }

    private fun change(edit: (List<WatchedVideo>) -> List<WatchedVideo>) {
        writes.enqueue {
            ensureLoaded()
            val before = _videos.value
            update(edit(before))
            if (_videos.value.mapNotNull { it.picture } != before.mapNotNull { it.picture }) deleteUnusedPictures()
        }
    }

    private suspend fun ensureLoaded() {
        if (loaded) return
        loaded = true
        _videos.value = withContext(Dispatchers.IO) {
            try {
                val file = File(dir, FILE)
                if (file.isFile) fromJson(file.readText()) else emptyList()
            } catch (e: Exception) {
                Log.e(TAG, "The list of videos can not be read", e)
                emptyList()
            }
        }
    }

    private suspend fun update(videos: List<WatchedVideo>) {
        if (videos == _videos.value) return
        _videos.value = videos
        withContext(Dispatchers.IO) {
            try {
                dir.mkdirs()
                //a whole file or the old one, whenever the process dies
                val temporary = File(dir, "$FILE.tmp")
                temporary.writeText(toJson(videos))
                if (!temporary.renameTo(File(dir, FILE))) Log.e(TAG, "The list of videos can not be replaced")
            } catch (e: Exception) {
                Log.e(TAG, "The list of videos can not be written", e)
            }
        }
    }

    private fun writePicture(picture: Bitmap): String? {
        val name = UUID.randomUUID().toString() + ".webp"
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        return try {
            dir.mkdirs()
            File(dir, name).outputStream().use { picture.compress(format, PICTURE_QUALITY, it) }
            name
        } catch (e: Exception) {
            Log.e(TAG, "The picture can not be written", e)
            File(dir, name).delete()
            null
        }
    }

    private suspend fun deleteUnusedPictures() {
        val used = _videos.value.mapNotNullTo(HashSet()) { it.picture }
        withContext(Dispatchers.IO) {
            dir.listFiles()?.forEach { if (it.name.endsWith(".webp") && it.name !in used) it.delete() }
        }
    }
}
