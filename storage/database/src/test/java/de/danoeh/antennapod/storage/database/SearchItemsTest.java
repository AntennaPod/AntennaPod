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
import java.util.Arrays;
import java.util.Date;
import java.util.List;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
public class SearchItemsTest {
    private Context context;
    private Feed feed;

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

        feed = new Feed("https://example.com/feed.xml", null, "Test Feed");
        feed.setState(Feed.STATE_SUBSCRIBED);
        feed.setItems(new ArrayList<>());
    }

    @After
    public void tearDown() {
        DBWriter.tearDownTests();
        PodDBAdapter.tearDownTests();
    }

    @Test
    public void testSearchOrdersByMatchCategoryAndDate() {
        addItem("tier5-old", "Unrelated 1", "Second and first reversed", 5_000L);
        addItem("tier5-new", "Unrelated 2", "Second and first newer", 60_000L);
        addItem("tier4", "First only", "Mentions second here", 50_000L);
        addItem("tier3", "Unrelated 3", "All about the first second", 40_000L);
        addItem("tier2", "Second First", "Nothing", 30_000L);
        addItem("tier1-old", "The First Second", "Nothing", 10_000L);
        addItem("tier1-new", "First and then Second", "Nothing", 20_000L);
        addItem("missing-word", "First only", "Does not contain the other word", 70_000L);
        Feed savedFeed = FeedDatabaseWriter.updateFeed(context, feed, false);

        List<String> ids = search(savedFeed.getId(), "first second");
        assertEquals(Arrays.asList("tier1-new", "tier1-old", "tier2", "tier3", "tier4", "tier5-new", "tier5-old"), ids);
    }

    @Test
    public void testSingleWordSearchPrioritizesTitleOverDescription() {
        addItem("desc-match", "Episode 1", "Contains podcast in description", 50_000L);
        addItem("title-match", "Podcast Episode", "Other description", 10_000L);
        FeedDatabaseWriter.updateFeed(context, feed, false);

        assertEquals(Arrays.asList("title-match", "desc-match"), search(0, "podcast"));
    }

    @Test
    public void testSearchHandlesApostropheInQuery() {
        addItem("desc-match", "Episode", "Don't stop listening", 50_000L);
        addItem("title-match", "Don't Stop Now", "Other", 10_000L);
        FeedDatabaseWriter.updateFeed(context, feed, false);

        assertEquals(Arrays.asList("title-match", "desc-match"), search(0, "don't stop"));
    }

    @Test
    public void testSearchIgnoresSurroundingSpaces() {
        addItem("desc-match", "Unrelated", "Second and first", 50_000L);
        addItem("partial-title-match", "First only", "Mentions second here", 10_000L);
        FeedDatabaseWriter.updateFeed(context, feed, false);

        assertEquals(Arrays.asList("partial-title-match", "desc-match"), search(0, " first second "));
    }

    private List<String> search(long feedId, String query) {
        List<String> identifiers = new ArrayList<>();
        for (FeedItem item : DBReader.searchFeedItems(feedId, query, FeedItemFilter.unfiltered())) {
            identifiers.add(item.getItemIdentifier());
        }
        return identifiers;
    }

    private void addItem(String identifier, String title, String description, long pubDateMs) {
        FeedItem item = new FeedItem(0, title, identifier, identifier, new Date(pubDateMs), FeedItem.UNPLAYED, feed);
        item.setDescriptionIfLonger(description);
        item.setMedia(new FeedMedia(item, "https://example.com/media/" + identifier + ".mp3", 1000, "audio/mpeg"));
        feed.getItems().add(item);
    }
}
