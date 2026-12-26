package de.danoeh.antennapod.net.download.serviceinterface;

import android.content.Context;
import de.danoeh.antennapod.model.download.DownloadStatus;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;

import java.util.HashMap;
import java.util.Map;

public abstract class DownloadServiceInterface {
    public static final String WORK_TAG = "episodeDownload";
    public static final String WORK_TAG_EPISODE_URL = "episodeUrl:";
    public static final String WORK_TAG_EPISODE_ID = "episodeId:";
    public static final String WORK_DATA_PROGRESS = "progress";
    public static final String WORK_DATA_MEDIA_ID = "media_id";
    public static final String WORK_DATA_WAS_QUEUED = "was_queued";
    private static DownloadServiceInterface impl;
    private Map<Long, DownloadStatus> currentDownloads = new HashMap<>();

    public static DownloadServiceInterface get() {
        return impl;
    }

    public static void setImpl(DownloadServiceInterface impl) {
        DownloadServiceInterface.impl = impl;
    }

    public void setCurrentDownloads(Map<Long, DownloadStatus> currentDownloads) {
        this.currentDownloads = currentDownloads;
    }

    /**
     * Download immediately after user action.
     */
    public abstract void downloadNow(Context context, FeedItem item, boolean ignoreConstraints);

    /**
     * Download when device seems fit.
     */
    public abstract void download(Context context, FeedItem item);

    public abstract void cancel(Context context, FeedMedia media);

    public abstract void cancelAll(Context context);

    public boolean isDownloadingEpisode(long mediaId) {
        return currentDownloads.containsKey(mediaId)
                && currentDownloads.get(mediaId).getState() != DownloadStatus.STATE_COMPLETED;
    }

    public boolean isEpisodeQueued(long mediaId) {
        return currentDownloads.containsKey(mediaId)
                && currentDownloads.get(mediaId).getState() == DownloadStatus.STATE_QUEUED;
    }

    public int getProgress(long mediaId) {
        return isDownloadingEpisode(mediaId) ? currentDownloads.get(mediaId).getProgress() : -1;
    }

    public abstract int getNumberOfActiveDownloads(Context context);
}
