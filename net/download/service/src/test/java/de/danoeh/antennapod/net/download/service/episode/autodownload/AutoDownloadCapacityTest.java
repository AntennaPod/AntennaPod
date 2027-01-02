package de.danoeh.antennapod.net.download.service.episode.autodownload;

import android.content.Context;
import androidx.preference.PreferenceManager;
import androidx.test.platform.app.InstrumentationRegistry;

import de.danoeh.antennapod.model.feed.Feed;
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
import org.mockito.ArgumentCaptor;
import org.robolectric.RobolectricTestRunner;

import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@RunWith(RobolectricTestRunner.class)
public class AutoDownloadCapacityTest extends DbReaderTest.TestBase {
    private final Context context = InstrumentationRegistry.getInstrumentation().getContext();
    private final DownloadServiceInterface service = spy(new DownloadServiceInterfaceStub());

    @Test
    public void skipsSchedulingIfActiveDownloadsAreUnknown() {
        save(newFeed(2));
        when(service.getActiveDownloadIds(context)).thenReturn(null);
        assertDownloads(2);
    }

    @Test
    public void reducingLimitBelowDownloadedCountDoesNotScheduleMore() {
        Feed feed = newFeed(3);
        feed.getItems().get(0).getMedia().setDownloaded(true, 1);
        feed.getItems().get(1).getMedia().setDownloaded(true, 1);
        save(feed);
        assertDownloads(1);
    }

    @Test
    public void newestFirstRespectsLimit() {
        Feed feed = newFeed(3);
        save(feed);
        assertDownloads(2, feed.getItems().get(2), feed.getItems().get(1));
    }

    @Test
    public void activeDownloadsConsumeOneSlotAndAreNotRequestedAgain() {
        Feed feed = newFeed(3);
        save(feed);
        when(service.getActiveDownloadIds(context)).thenReturn(Set.of(feed.getItems().get(2).getMedia().getId()));
        assertDownloads(2, feed.getItems().get(1));
    }

    @Test
    public void completedDownloadStillRunningConsumesOnlyOneSlot() {
        Feed feed = newFeed(3);
        feed.getItems().get(2).getMedia().setDownloaded(true, 1);
        save(feed);
        when(service.getActiveDownloadIds(context)).thenReturn(Set.of(feed.getItems().get(2).getMedia().getId()));
        assertDownloads(2, feed.getItems().get(1));
    }

    @Test
    public void anotherEpisodeWithTheCachedUrlRemainsEligible() {
        Feed feed = newFeed(3);
        feed.getItems().get(1).getMedia().updateFromOther(feed.getItems().get(2).getMedia());
        feed.getItems().get(2).getMedia().setDownloaded(true, 1);
        save(feed);
        assertDownloads(2, feed.getItems().get(1));
    }

    @Test
    public void unlimitedCacheKeepsDistinctEpisodesWithTheSameUrl() {
        Feed feed = newFeed(3);
        feed.getItems().get(1).getMedia().updateFromOther(feed.getItems().get(2).getMedia());
        save(feed);
        assertDownloads(UserPreferences.EPISODE_CACHE_SIZE_UNLIMITED,
                feed.getItems().get(2), feed.getItems().get(1), feed.getItems().get(0));
    }

    @Test
    public void manualDownloadDuringCleanupTakesTheLastSlot() {
        Feed feed = newFeed(3);
        feed.getItems().get(0).getMedia().setDownloaded(true, 1);
        save(feed);
        when(service.getActiveDownloadIds(context)).thenReturn(Set.of()).thenReturn(Set.of(123456L));
        assertDownloads(2);
    }

    private Feed newFeed(int size) {
        Feed feed = DbTestUtils.saveFeedlist(1, size, true).get(0);
        feed.setPreferences(new FeedPreferences(feed.getId(), FeedPreferences.AutoDownloadSetting.ENABLED,
                FeedPreferences.AutoDeleteAction.GLOBAL, VolumeAdaptionSetting.OFF,
                FeedPreferences.NewEpisodesAction.GLOBAL, null, null));
        feed.getItems().forEach(FeedItem::setNew);
        return feed;
    }

    private void save(Feed feed) {
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.setCompleteFeed(feed);
        adapter.close();
    }

    private void assertDownloads(int size, FeedItem... expected) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putBoolean(UserPreferences.PREF_AUTODL_GLOBAL, false)
                .putBoolean(UserPreferences.PREF_AUTODL_QUEUE, false)
                .putString(UserPreferences.PREF_EPISODE_CLEANUP, Integer.toString(UserPreferences.EPISODE_CLEANUP_NULL))
                .putString(UserPreferences.PREF_EPISODE_CACHE_SIZE, Integer.toString(size)).commit();
        DownloadServiceInterface previous = DownloadServiceInterface.get();
        DownloadServiceInterface.setImpl(service);
        try (var network = mockStatic(NetworkUtils.class);
                var power = mockStatic(AutomaticDownloadAlgorithm.class)) {
            network.when(NetworkUtils::isAutoDownloadAllowed).thenReturn(true);
            power.when(() -> AutomaticDownloadAlgorithm.deviceCharging(context)).thenReturn(true);
            new AutomaticDownloadAlgorithm().autoDownloadUndownloadedItems(context).run();
            ArgumentCaptor<FeedItem> requests = ArgumentCaptor.forClass(FeedItem.class);
            verify(service, times(expected.length)).download(eq(context), requests.capture());
            assertEquals(List.of(expected), requests.getAllValues());
        } finally {
            DownloadServiceInterface.setImpl(previous);
        }
    }
}
