package de.danoeh.antennapod.storage.database;

import android.content.Context;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedItemFilter;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.net.sync.serviceinterface.SynchronizationQueue;
import de.danoeh.antennapod.net.sync.serviceinterface.SynchronizationQueueStub;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
public class SearchItemsTest {
    private Context context;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        UserPreferences.init(context);
        PodDBAdapter.init(context);
        PodDBAdapter.deleteDatabase();
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.close();
        SynchronizationQueue.setInstance(new SynchronizationQueueStub());
    }

    @After
    public void tearDown() {
        DBWriter.tearDownTests();
        PodDBAdapter.tearDownTests();
    }

    @Test
    public void testSearchOrdersByMatchCategoryAndDate() {
        Feed feed = new Feed("https://example.com/feed.xml", null, "Test Feed");
        feed.setState(Feed.STATE_SUBSCRIBED);
        feed.setItems(new ArrayList<>());

        feed.getItems().add(createItem("tier5-old", "Unrelated 1",
                "Broker and power reversed", 5_000L, feed));
        feed.getItems().add(createItem("tier5-new", "Unrelated 2",
                "Broker and power newer", 60_000L, feed));
        feed.getItems().add(createItem("tier4", "Power only",
                "Mentions broker here", 50_000L, feed));
        feed.getItems().add(createItem("tier3", "Unrelated 3",
                "All about the power broker", 40_000L, feed));
        feed.getItems().add(createItem("tier2", "Broker Power",
                "Nothing", 30_000L, feed));
        feed.getItems().add(createItem("tier1-old", "The Power Broker",
                "Nothing", 10_000L, feed));
        feed.getItems().add(createItem("tier1-new", "Power of the Broker",
                "Nothing", 20_000L, feed));
        feed.getItems().add(createItem("missing-word", "Power only",
                "Does not contain the second term", 70_000L, feed));

        Feed savedFeed = FeedDatabaseWriter.updateFeed(context, feed, false);

        List<FeedItem> results = DBReader.searchFeedItems(savedFeed.getId(), "power broker",
                FeedItemFilter.unfiltered());

        assertEquals(7, results.size());
        assertEquals("tier1-new", results.get(0).getItemIdentifier());
        assertEquals("tier1-old", results.get(1).getItemIdentifier());
        assertEquals("tier2", results.get(2).getItemIdentifier());
        assertEquals("tier3", results.get(3).getItemIdentifier());
        assertEquals("tier4", results.get(4).getItemIdentifier());
        assertEquals("tier5-new", results.get(5).getItemIdentifier());
        assertEquals("tier5-old", results.get(6).getItemIdentifier());
    }

    @Test
    public void testSingleWordSearchPrioritizesTitleOverDescription() {
        Feed feed = new Feed("https://example.com/feed.xml", null, "Test Feed");
        feed.setState(Feed.STATE_SUBSCRIBED);
        feed.setItems(new ArrayList<>());

        feed.getItems().add(createItem("desc-match", "Episode 1",
                "Contains podcast in description", 50_000L, feed));
        feed.getItems().add(createItem("title-match", "Podcast Episode",
                "Other description", 10_000L, feed));

        FeedDatabaseWriter.updateFeed(context, feed, false);

        List<FeedItem> results = DBReader.searchFeedItems(0, "podcast", FeedItemFilter.unfiltered());

        assertEquals(2, results.size());
        assertEquals("title-match", results.get(0).getItemIdentifier());
        assertEquals("desc-match", results.get(1).getItemIdentifier());
    }

    @Test
    public void testSearchHandlesApostropheInQuery() {
        Feed feed = new Feed("https://example.com/feed.xml", null, "Test Feed");
        feed.setState(Feed.STATE_SUBSCRIBED);
        feed.setItems(new ArrayList<>());

        feed.getItems().add(createItem("desc-match", "Episode",
                "Don't stop listening", 50_000L, feed));
        feed.getItems().add(createItem("title-match", "Don't Stop Now",
                "Other", 10_000L, feed));

        FeedDatabaseWriter.updateFeed(context, feed, false);

        List<FeedItem> results = DBReader.searchFeedItems(0, "don't stop", FeedItemFilter.unfiltered());

        assertEquals(2, results.size());
        assertEquals("title-match", results.get(0).getItemIdentifier());
        assertEquals("desc-match", results.get(1).getItemIdentifier());
    }

    private FeedItem createItem(String identifier, String title, String description, long pubDateMs, Feed feed) {
        FeedItem item = new FeedItem(0, title, identifier, "https://example.com/" + identifier,
                new Date(pubDateMs), FeedItem.UNPLAYED, feed);
        item.setDescriptionIfLonger(description);
        item.setMedia(new FeedMedia(item, "https://example.com/media/" + identifier + ".mp3", 1000, "audio/mpeg"));
        return item;
    }
}
