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
        assertTrue(downloadService.isDownloadingEpisode(media));

        media.updateFromOther(new FeedMedia(null, "https://example.com/episode.mp3?token=new", 0, null));

        assertTrue(downloadService.isDownloadingEpisode(media));
        assertEquals(10, downloadService.getProgress(media));
        assertFalse(downloadService.isEpisodeQueued(media));
        FeedMedia otherMedia = new FeedMedia(null, "https://example.com/other.mp3", 0, null);
        otherMedia.setId(43);
        assertFalse(downloadService.isDownloadingEpisode(otherMedia));
    }

    @Test
    public void testQueuedAndCompletedStates() {
        FeedMedia media = new FeedMedia(null, "https://example.com/episode.mp3", 0, null);
        media.setId(42);
        downloadService.setCurrentDownloads(Collections.singletonMap(42L,
                new DownloadStatus(DownloadStatus.STATE_QUEUED, 0)));
        assertTrue(downloadService.isDownloadingEpisode(media));
        assertTrue(downloadService.isEpisodeQueued(media));

        downloadService.setCurrentDownloads(Collections.singletonMap(42L,
                new DownloadStatus(DownloadStatus.STATE_COMPLETED, 100)));
        assertFalse(downloadService.isDownloadingEpisode(media));
        assertFalse(downloadService.isEpisodeQueued(media));
        assertEquals(-1, downloadService.getProgress(media));
    }
}
