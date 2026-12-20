package de.danoeh.antennapod.wearos.download

import androidx.test.core.app.ApplicationProvider
import de.danoeh.antennapod.model.feed.Feed
import de.danoeh.antennapod.model.feed.FeedItem
import de.danoeh.antennapod.model.feed.FeedMedia
import java.util.Date
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PodDBAdapterTest {
    private lateinit var adapter: PodDBAdapter

    @Before
    fun setUp() {
        PodDBAdapter.init(ApplicationProvider.getApplicationContext())
        adapter = PodDBAdapter.getInstance()
    }

    @After
    fun tearDown() {
        PodDBAdapter.tearDownTests()
    }

    @Test
    fun insertDownloadedAndReadBack() {
        adapter.insertDownload(item(1, 1000))
        adapter.insertDownload(item(2, 2000))
        adapter.setDownloaded(1, "/media/1", 5000)
        val items = adapter.getDownloads().associateBy { it.id }
        val first = items.getValue(1)
        assertEquals("Episode 1", first.title)
        assertEquals("Feed", first.feed?.title)
        assertEquals(Date(1000), first.pubDate)
        assertEquals(60000, first.media?.duration)
        assertEquals("https://example.com/1.mp3", first.media?.downloadUrl)
        assertEquals("/media/1", first.media?.localFileUrl)
        assertEquals(5000L, first.media?.downloadDate)
        assertEquals(0L, items.getValue(2).media?.downloadDate)
    }

    @Test
    fun deleteAndReinsert() {
        adapter.insertDownload(item(1, 1000))
        adapter.insertDownload(item(2, 2000))
        adapter.setDownloaded(1, "/media/1", 5000)
        adapter.deleteDownload(2)
        adapter.insertDownload(item(1, 1000))
        assertEquals(0L, adapter.getDownloads().single().media?.downloadDate)
    }

    private fun item(id: Long, pubDate: Long): FeedItem {
        val item = FeedItem()
        item.id = id
        item.title = "Episode $id"
        item.pubDate = Date(pubDate)
        val feed = Feed(null, null)
        feed.title = "Feed"
        item.feed = feed
        item.media = FeedMedia(0, item, 60000, 0, 0, null, null, "https://example.com/$id.mp3", 0, null, 0, 0L)
        return item
    }
}
