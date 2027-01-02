package de.danoeh.antennapod.net.download.service.feed;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.work.WorkManager;
import androidx.work.testing.WorkManagerTestInitHelper;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.net.download.serviceinterface.DownloadServiceInterface;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import io.reactivex.rxjava3.plugins.RxJavaPlugins;
import io.reactivex.rxjava3.schedulers.Schedulers;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.List;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
public class DownloadServiceInterfaceImplTest {
    private static final String URL_OLD = "https://example.com/episode.mp3?token=old";
    private static final String URL_NEW = "https://example.com/episode.mp3?token=new";

    private final DownloadServiceInterface downloadService = new DownloadServiceInterfaceImpl();
    private Context context;

    @Before
    public void setUp() {
        RxJavaPlugins.setComputationSchedulerHandler(scheduler -> Schedulers.trampoline());
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        WorkManagerTestInitHelper.initializeTestWorkManager(context);
    }

    @After
    public void tearDown() {
        RxJavaPlugins.reset();
    }

    @Test
    public void testNoSecondDownloadAfterUrlChange() {
        FeedItem item = createItem(42, URL_OLD);
        downloadService.downloadNow(context, item, true);
        assertEquals(1, downloadService.getNumberOfActiveDownloads(context));

        item.getMedia().updateFromOther(new FeedMedia(null, URL_NEW, 0, "audio/mpeg"));

        downloadService.downloadNow(context, item, true);
        assertEquals(1, downloadService.getNumberOfActiveDownloads(context));
    }

    @Test
    public void testCancelAfterUrlChange() {
        FeedItem item = createItem(42, URL_OLD);
        downloadService.downloadNow(context, item, true);
        assertEquals(1, downloadService.getNumberOfActiveDownloads(context));

        item.getMedia().updateFromOther(new FeedMedia(null, URL_NEW, 0, "audio/mpeg"));

        downloadService.cancel(context, item.getMedia());
        assertEquals(0, downloadService.getNumberOfActiveDownloads(context));
    }

    @Test
    public void testEpisodesWithSameUrlAreIndependent() {
        FeedItem item1 = createItem(42, URL_OLD);
        FeedItem item2 = createItem(43, URL_OLD);
        downloadService.downloadNow(context, item1, true);
        downloadService.downloadNow(context, item2, true);
        assertEquals(2, downloadService.getNumberOfActiveDownloads(context));

        downloadService.cancel(context, item1.getMedia());
        assertEquals(1, downloadService.getNumberOfActiveDownloads(context));
    }

    @Test
    public void batchAndManualDownloadsUseTheSameMediaId() throws Exception {
        UserPreferences.init(context);
        FeedItem first = createItem(42, URL_OLD);
        FeedItem second = createItem(43, URL_OLD);
        downloadService.downloadAutomatically(context, List.of(first, second));
        assertEquals(2, downloadService.getNumberOfActiveDownloads(context));

        first.getMedia().updateFromOther(new FeedMedia(null, URL_NEW, 0, "audio/mpeg"));
        downloadService.downloadNow(context, first, true);
        assertEquals(2, activeCount(DownloadServiceInterface.WORK_TAG));
        downloadService.cancel(context, first.getMedia());
        assertEquals(1, downloadService.getNumberOfActiveDownloads(context));
        assertEquals(1, activeCount(DownloadServiceInterface.WORK_TAG_MEDIA_ID + 43));
    }

    private long activeCount(String tag) throws Exception {
        return WorkManager.getInstance(context).getWorkInfosByTag(tag).get().stream()
                .filter(info -> !info.getState().isFinished()).count();
    }

    private FeedItem createItem(long mediaId, String url) {
        FeedItem item = new FeedItem();
        item.addTag(FeedItem.TAG_QUEUE);
        FeedMedia media = new FeedMedia(item, url, 0, "audio/mpeg");
        media.setId(mediaId);
        item.setMedia(media);
        return item;
    }
}
