package de.danoeh.antennapod.net.sync.service;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.work.WorkerParameters;
import androidx.work.testing.TestListenableWorkerBuilder;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.net.download.serviceinterface.FeedUpdateManager;
import de.danoeh.antennapod.net.download.serviceinterface.FeedUpdateManagerStub;
import de.danoeh.antennapod.net.sync.serviceinterface.SyncProvider;
import de.danoeh.antennapod.net.sync.serviceinterface.SyncProviderStub;
import de.danoeh.antennapod.net.sync.serviceinterface.SynchronizationQueue;
import de.danoeh.antennapod.net.sync.serviceinterface.SynchronizationQueueStub;
import de.danoeh.antennapod.storage.database.FeedDatabaseWriter;
import de.danoeh.antennapod.storage.database.PodDBAdapter;
import de.danoeh.antennapod.storage.preferences.SynchronizationSettings;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class SyncServiceTest {
    private Context context;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        UserPreferences.init(context);
        SynchronizationSettings.init(context);
        PodDBAdapter.init(context);
        PodDBAdapter.deleteDatabase();
        SynchronizationQueue.setInstance(new SynchronizationQueueStub());
    }

    @After
    public void tearDown() {
        PodDBAdapter.tearDownTests();
    }

    @Test
    public void archivedFeedThatWasNeverRefreshedDoesNotTriggerRefresh() throws Exception {
        Feed newFeed = new Feed("https://example.com/feed", null, "Archived");
        newFeed.setState(Feed.STATE_ARCHIVED);
        Feed feed = FeedDatabaseWriter.updateFeed(context, newFeed, false);
        assertEquals(Feed.STATE_ARCHIVED, feed.getState());
        assertTrue(feed.getPreferences().getKeepUpdated());
        assertEquals(0, feed.getLastRefreshAttempt());
        AtomicBoolean refreshRequested = new AtomicBoolean(false);
        FeedUpdateManager.setInstance(new FeedUpdateManagerStub() {
            @Override
            public void runOnce(Context context) {
                refreshRequested.set(true);
            }
        });

        TestListenableWorkerBuilder.from(context, SyncServiceWithStubProvider.class).build().doWork();

        assertFalse(refreshRequested.get());
    }

    public static class SyncServiceWithStubProvider extends SyncService {
        public SyncServiceWithStubProvider(@NonNull Context context, @NonNull WorkerParameters params) {
            super(context, params);
        }

        @Override
        SyncProvider getActiveSyncProvider() {
            return new SyncProviderStub();
        }
    }
}
