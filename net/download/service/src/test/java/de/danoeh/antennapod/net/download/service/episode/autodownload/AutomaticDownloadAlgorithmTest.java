package de.danoeh.antennapod.net.download.service.episode.autodownload;

import android.content.Context;
import androidx.preference.PreferenceManager;
import androidx.test.platform.app.InstrumentationRegistry;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedFilter;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedPreferences;
import de.danoeh.antennapod.model.feed.VolumeAdaptionSetting;
import de.danoeh.antennapod.net.common.NetworkUtils;
import de.danoeh.antennapod.net.download.serviceinterface.DownloadServiceInterface;
import de.danoeh.antennapod.net.download.serviceinterface.DownloadServiceInterfaceStub;
import de.danoeh.antennapod.storage.database.PodDBAdapter;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.mockStatic;

@RunWith(RobolectricTestRunner.class)
public class AutomaticDownloadAlgorithmTest extends DbReaderTest.TestBase {
    @Test
    public void fillsAvailableSlotsInQueueOrder() {
        Feed feed = DbTestUtils.saveFeedlist(1, 4, true).get(0);
        List<FeedItem> items = feed.getItems();
        items.forEach(item -> item.setPlayed(false));
        items.get(0).getMedia().setDownloaded(true, System.currentTimeMillis());
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.setCompleteFeed(feed);
        adapter.setQueue(List.of(items.get(0), items.get(2), items.get(1), items.get(3)));
        adapter.close();

        assertDownloads(2, List.of(items.get(2)));
        assertDownloads(3, List.of(items.get(2), items.get(1)));
    }

    @Test
    public void downloadsMatchingInboxEpisodesNewestFirstThenEpisodesInQueueOrder() {
        Feed feed = DbTestUtils.saveFeedlist(1, 5, true).get(0);
        feed.setPreferences(new FeedPreferences(feed.getId(), FeedPreferences.AutoDownloadSetting.ENABLED,
                FeedPreferences.AutoDeleteAction.GLOBAL, VolumeAdaptionSetting.OFF,
                FeedPreferences.NewEpisodesAction.GLOBAL, null, null));
        feed.getPreferences().setFilter(new FeedFilter("", "excluded"));
        List<FeedItem> items = feed.getItems();
        items.forEach(FeedItem::setNew);
        items.get(2).setPlayed(false);
        items.get(3).setPlayed(false);
        items.get(3).setTitle("Excluded");
        items.get(4).setTitle("Excluded from inbox");
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.setCompleteFeed(feed);
        adapter.setQueue(List.of(items.get(2), items.get(3)));
        adapter.close();

        assertDownloads(5, List.of(items.get(1), items.get(0), items.get(2), items.get(3)));
    }

    @Test
    public void downloadsEligibleNewEpisodesBeforeQueuedEpisodesFromDisabledOrArchivedFeeds() {
        List<Feed> feeds = DbTestUtils.saveFeedlist(3, 1, true);
        for (int i = 0; i < feeds.size(); i++) {
            Feed feed = feeds.get(i);
            feed.setPreferences(new FeedPreferences(feed.getId(), FeedPreferences.AutoDownloadSetting.ENABLED,
                    FeedPreferences.AutoDeleteAction.GLOBAL, VolumeAdaptionSetting.OFF,
                    FeedPreferences.NewEpisodesAction.GLOBAL, null, null));
            FeedItem item = feed.getItems().get(0);
            item.setPubDate(new Date(i + 1));
        }
        feeds.get(1).getPreferences().setAutoDownload(FeedPreferences.AutoDownloadSetting.DISABLED);
        feeds.get(2).setState(Feed.STATE_ARCHIVED);
        FeedItem eligible = feeds.get(0).getItems().get(0);
        FeedItem disabled = feeds.get(1).getItems().get(0);
        FeedItem archived = feeds.get(2).getItems().get(0);
        eligible.setNew();
        disabled.setPlayed(false);
        archived.setPlayed(false);
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.setCompleteFeed(feeds.get(0), feeds.get(1), feeds.get(2));
        adapter.setQueue(List.of(disabled, archived));
        adapter.close();

        assertDownloads(1, List.of(eligible));
        assertDownloads(3, List.of(eligible, disabled, archived));
    }

    private void assertDownloads(int cacheSize, List<FeedItem> expected) {
        Context context = InstrumentationRegistry.getInstrumentation().getContext();
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putBoolean(UserPreferences.PREF_AUTODL_GLOBAL, false)
                .putBoolean(UserPreferences.PREF_AUTODL_QUEUE, true)
                .putString(UserPreferences.PREF_EPISODE_CLEANUP,
                        Integer.toString(UserPreferences.EPISODE_CLEANUP_NULL))
                .putString(UserPreferences.PREF_EPISODE_CACHE_SIZE, Integer.toString(cacheSize)).commit();
        List<FeedItem> downloads = new ArrayList<>();
        DownloadServiceInterface.setImpl(new DownloadServiceInterfaceStub() {
            @Override
            public void download(Context context, FeedItem item) {
                downloads.add(item);
            }
        });
        try (var network = mockStatic(NetworkUtils.class);
                var power = mockStatic(AutomaticDownloadAlgorithm.class)) {
            network.when(NetworkUtils::isAutoDownloadAllowed).thenReturn(true);
            power.when(() -> AutomaticDownloadAlgorithm.deviceCharging(context)).thenReturn(true);
            new AutomaticDownloadAlgorithm().autoDownloadUndownloadedItems(context).run();
        }
        assertEquals(expected, downloads);
    }
}
