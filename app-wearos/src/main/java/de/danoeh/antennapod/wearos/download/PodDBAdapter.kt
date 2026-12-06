package de.danoeh.antennapod.wearos.download

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.annotation.VisibleForTesting
import de.danoeh.antennapod.model.feed.Feed
import de.danoeh.antennapod.model.feed.FeedItem
import de.danoeh.antennapod.model.feed.FeedMedia
import java.util.Date

class PodDBAdapter private constructor() {
    private val dbHelper = PodDBHelper(context)
    private val db = dbHelper.writableDatabase

    fun getDownloads(): List<FeedItem> {
        val result = mutableListOf<FeedItem>()
        db.query(TABLE_NAME_DOWNLOADS, null, null, null, null, null, "$KEY_PUBDATE DESC").use { cursor ->
            while (cursor.moveToNext()) {
                result.add(toFeedItem(cursor))
            }
        }
        return result
    }

    fun insertDownload(item: FeedItem) {
        val values = ContentValues().apply {
            put(KEY_FEEDITEM, item.id)
            put(KEY_TITLE, item.title)
            put(KEY_FEED_TITLE, item.feed?.title)
            put(KEY_PUBDATE, item.pubDate?.time ?: 0)
            put(KEY_DURATION, item.media?.duration ?: 0)
            put(KEY_DOWNLOAD_URL, item.media?.downloadUrl)
            putNull(KEY_FILE_URL)
            put(KEY_DOWNLOAD_DATE, 0)
        }
        db.replace(TABLE_NAME_DOWNLOADS, null, values)
    }

    fun setDownloaded(itemId: Long, fileUrl: String, downloadDate: Long) {
        val values = ContentValues().apply {
            put(KEY_FILE_URL, fileUrl)
            put(KEY_DOWNLOAD_DATE, downloadDate)
        }
        db.update(TABLE_NAME_DOWNLOADS, values, "$KEY_FEEDITEM = ?", arrayOf(itemId.toString()))
    }

    fun deleteDownload(itemId: Long) {
        db.delete(TABLE_NAME_DOWNLOADS, "$KEY_FEEDITEM = ?", arrayOf(itemId.toString()))
    }

    private fun toFeedItem(cursor: Cursor): FeedItem {
        val item = FeedItem()
        item.id = cursor.getLong(cursor.getColumnIndexOrThrow(KEY_FEEDITEM))
        item.title = cursor.getString(cursor.getColumnIndexOrThrow(KEY_TITLE))
        val feed = Feed(null, null)
        feed.title = cursor.getString(cursor.getColumnIndexOrThrow(KEY_FEED_TITLE))
        item.feed = feed
        val pubDate = cursor.getLong(cursor.getColumnIndexOrThrow(KEY_PUBDATE))
        if (pubDate != 0L) {
            item.pubDate = Date(pubDate)
        }
        item.media = FeedMedia(
            0, item, cursor.getInt(cursor.getColumnIndexOrThrow(KEY_DURATION)), 0, 0, null,
            cursor.getString(cursor.getColumnIndexOrThrow(KEY_FILE_URL)),
            cursor.getString(cursor.getColumnIndexOrThrow(KEY_DOWNLOAD_URL)),
            cursor.getLong(cursor.getColumnIndexOrThrow(KEY_DOWNLOAD_DATE)), null, 0, 0L
        )
        return item
    }

    private class PodDBHelper(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, VERSION) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE $TABLE_NAME_DOWNLOADS (" +
                    "$KEY_FEEDITEM INTEGER PRIMARY KEY, " +
                    "$KEY_TITLE TEXT, " +
                    "$KEY_FEED_TITLE TEXT, " +
                    "$KEY_PUBDATE INTEGER, " +
                    "$KEY_DURATION INTEGER, " +
                    "$KEY_DOWNLOAD_URL TEXT, " +
                    "$KEY_FILE_URL TEXT, " +
                    "$KEY_DOWNLOAD_DATE INTEGER)"
            )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        }
    }

    companion object {
        private const val DATABASE_NAME = "Antennapod.db"
        private const val VERSION = 1
        private const val TABLE_NAME_DOWNLOADS = "Downloads"
        private const val KEY_FEEDITEM = "feeditem"
        private const val KEY_TITLE = "title"
        private const val KEY_FEED_TITLE = "feed_title"
        private const val KEY_PUBDATE = "pubDate"
        private const val KEY_DURATION = "duration"
        private const val KEY_DOWNLOAD_URL = "download_url"
        private const val KEY_FILE_URL = "file_url"
        private const val KEY_DOWNLOAD_DATE = "downloaded"

        @SuppressLint("StaticFieldLeak")
        private lateinit var context: Context

        @SuppressLint("StaticFieldLeak")
        private var instance: PodDBAdapter? = null

        fun init(context: Context) {
            this.context = context.applicationContext
        }

        @Synchronized
        fun getInstance(): PodDBAdapter {
            return instance ?: PodDBAdapter().also { instance = it }
        }

        @VisibleForTesting(otherwise = VisibleForTesting.NONE)
        @Synchronized
        fun tearDownTests() {
            instance?.dbHelper?.close()
            instance = null
        }
    }
}
