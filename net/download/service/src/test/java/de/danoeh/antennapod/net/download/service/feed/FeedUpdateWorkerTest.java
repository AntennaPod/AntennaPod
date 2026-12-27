package de.danoeh.antennapod.net.download.service.feed;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class FeedUpdateWorkerTest {

    @Before
    public void setUp() {
        Context context = InstrumentationRegistry.getInstrumentation().getContext();
        UserPreferences.init(context);
    }

    @Test
    public void testIsRecentlyRefreshed_HourlyInterval() {
        UserPreferences.setUpdateInterval(60);
        long now = TimeUnit.HOURS.toMillis(100);

        Feed refreshedOneHourAgo = new Feed("https://example.com/feed.xml", null);
        refreshedOneHourAgo.setLastRefreshAttempt(now - TimeUnit.MINUTES.toMillis(60));
        assertFalse(FeedUpdateWorker.isRecentlyRefreshed(refreshedOneHourAgo, now));

        Feed refreshedJustOutsideVariation = new Feed("https://example.com/feed.xml", null);
        refreshedJustOutsideVariation.setLastRefreshAttempt(now - TimeUnit.MINUTES.toMillis(46));
        assertFalse(FeedUpdateWorker.isRecentlyRefreshed(refreshedJustOutsideVariation, now));

        Feed refreshedWithinVariation = new Feed("https://example.com/feed.xml", null);
        refreshedWithinVariation.setLastRefreshAttempt(now - TimeUnit.MINUTES.toMillis(30));
        assertTrue(FeedUpdateWorker.isRecentlyRefreshed(refreshedWithinVariation, now));
    }

    @Test
    public void testIsRecentlyRefreshed_MultiHourInterval() {
        UserPreferences.setUpdateInterval(120);
        long now = TimeUnit.HOURS.toMillis(100);

        Feed refreshedTwoHoursAgo = new Feed("https://example.com/feed.xml", null);
        refreshedTwoHoursAgo.setLastRefreshAttempt(now - TimeUnit.MINUTES.toMillis(120));
        assertFalse(FeedUpdateWorker.isRecentlyRefreshed(refreshedTwoHoursAgo, now));

        Feed refreshedJustOutsideVariation = new Feed("https://example.com/feed.xml", null);
        refreshedJustOutsideVariation.setLastRefreshAttempt(now - TimeUnit.MINUTES.toMillis(106));
        assertFalse(FeedUpdateWorker.isRecentlyRefreshed(refreshedJustOutsideVariation, now));

        Feed refreshedRecently = new Feed("https://example.com/feed.xml", null);
        refreshedRecently.setLastRefreshAttempt(now - TimeUnit.MINUTES.toMillis(90));
        assertTrue(FeedUpdateWorker.isRecentlyRefreshed(refreshedRecently, now));
    }

    @Test
    public void testIsRecentlyRefreshed_NeverRefreshed() {
        UserPreferences.setUpdateInterval(60);
        long now = TimeUnit.HOURS.toMillis(100);

        Feed neverRefreshed = new Feed("https://example.com/feed.xml", null);
        neverRefreshed.setLastRefreshAttempt(0);
        assertFalse(FeedUpdateWorker.isRecentlyRefreshed(neverRefreshed, now));
    }
}
