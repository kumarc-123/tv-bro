package com.phlox.tvwebbrowser.data

import com.phlox.tvwebbrowser.Config
import com.phlox.tvwebbrowser.activity.main.AddressSuggestions
import com.phlox.tvwebbrowser.activity.main.HistoryNavigator
import com.phlox.tvwebbrowser.browser.VisitedHistoryLogger
import com.phlox.tvwebbrowser.model.HistoryItem
import com.phlox.tvwebbrowser.model.dao.HistoryDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The browsing history.
 */
class HistoryRepository(private val dao: HistoryDao) : VisitedHistoryLogger.Store, HistoryNavigator.Store,
    AddressSuggestions.Store {
    companion object {
        private const val DAY = 24 * 60 * 60 * 1000L
        /** Under the limit of the arguments of a query of old SQLite versions (999) */
        private const val MAX_QUERY_ARGS = 500
    }

    /**
     * What else is kept of the visited pages and goes with them (the unfinished videos of the home screen); called on
     * the main thread
     */
    interface Follower {
        fun onDeleted(urls: Collection<String>)
        /** The visits before [time] (milliseconds since the epoch) are deleted; Long.MAX_VALUE: all of them */
        fun onDeletedBefore(time: Long)
    }

    var follower: Follower? = null

    private suspend fun deleteBefore(time: Long) {
        dao.deleteWhereTimeLessThan(time)
        withContext(Dispatchers.Main.immediate) { follower?.onDeletedBefore(time) }
    }

    /**
     * Deletes the visits older than the [retention] (Settings, Advanced). Nothing else limits the history.
     */
    suspend fun trim(retention: Config.HistoryRetention, now: Long = System.currentTimeMillis()) {
        deleteBefore(now - retention.days * DAY)
    }

    suspend fun last(limit: Int): List<HistoryItem> = dao.last(limit)

    /** The latest visits of web pages (not the links opened in other apps) */
    suspend fun lastPages(limit: Int): List<HistoryItem> = dao.lastPages(limit)

    /** The web pages visited most (not the links opened in other apps) */
    suspend fun mostVisited(): List<HistoryItem> = dao.frequentlyUsedUrls()

    /** The urls of all the visits, each once (the visited links of pages) */
    suspend fun allUrls(): List<String> = dao.allUrls()

    /** Which of the [urls] were visited */
    suspend fun visitedAmong(urls: Collection<String>): Set<String> {
        val result = HashSet<String>()
        for (chunk in urls.distinct().chunked(MAX_QUERY_ARGS)) result.addAll(dao.visitedAmong(chunk))
        return result
    }

    /**
     * The whole history, the latest items first: it is searched in memory (SQLite's LIKE folds the case
     * of ASCII letters only), and [trim] keeps at most a year of it.
     */
    override suspend fun all(): List<HistoryItem> = dao.allByTime()

    override suspend fun delete(items: List<HistoryItem>) {
        dao.delete(*items.toTypedArray())
        withContext(Dispatchers.Main.immediate) { follower?.onDeleted(items.map { it.url }) }
    }

    override suspend fun deleteAll() = deleteBefore(Long.MAX_VALUE)

    override suspend fun insert(item: HistoryItem): Long = dao.insert(item)

    override suspend fun updateTitle(id: Long, title: String) = dao.updateTitle(id, title)
}
