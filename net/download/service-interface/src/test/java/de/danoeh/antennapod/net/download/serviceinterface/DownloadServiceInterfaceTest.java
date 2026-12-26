package de.danoeh.antennapod.net.download.serviceinterface;

import android.content.Context;
import de.danoeh.antennapod.model.download.DownloadStatus;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DownloadServiceInterfaceTest {
    private final DownloadServiceInterface downloadService = new DownloadServiceInterface() {
        @Override
        public void downloadNow(Context context, FeedItem item, boolean ignoreConstraints) {
        }

        @Override
        public void download(Context context, FeedItem item) {
        }

        @Override
        public void cancel(Context context, FeedMedia media) {
        }

        @Override
        public void cancelAll(Context context) {
        }

        @Override
        public int getNumberOfActiveDownloads(Context context) {
            return 0;
        }
    };

    @Test
    public void testDownloadingEpisodeSurvivesDownloadUrlChange() {
        FeedMedia media = new FeedMedia(null, "https://example.com/episode.mp3?token=old", 0, null);
        media.setId(42);
        downloadService.setCurrentDownloads(Collections.singletonMap(media.getId(),
                new DownloadStatus(DownloadStatus.STATE_RUNNING, 10)));
        assertTrue(downloadService.isDownloadingEpisode(media.getId()));

        media.updateFromOther(new FeedMedia(null, "https://example.com/episode.mp3?token=new", 0, null));

        assertTrue(downloadService.isDownloadingEpisode(media.getId()));
        assertEquals(10, downloadService.getProgress(media.getId()));
        assertFalse(downloadService.isEpisodeQueued(media.getId()));
        assertFalse(downloadService.isDownloadingEpisode(43));
    }

    @Test
    public void testQueuedAndCompletedStates() {
        downloadService.setCurrentDownloads(Collections.singletonMap(42L,
                new DownloadStatus(DownloadStatus.STATE_QUEUED, 0)));
        assertTrue(downloadService.isDownloadingEpisode(42));
        assertTrue(downloadService.isEpisodeQueued(42));

        downloadService.setCurrentDownloads(Collections.singletonMap(42L,
                new DownloadStatus(DownloadStatus.STATE_COMPLETED, 100)));
        assertFalse(downloadService.isDownloadingEpisode(42));
        assertFalse(downloadService.isEpisodeQueued(42));
        assertEquals(-1, downloadService.getProgress(42));
    }
}
