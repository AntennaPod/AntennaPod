package de.danoeh.antennapod.net.download.service.episode.autodownload;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.util.Log;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedPreferences;
import de.danoeh.antennapod.net.download.serviceinterface.DownloadServiceInterface;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import de.danoeh.antennapod.net.common.NetworkUtils;

/**
 * Implements the automatic download algorithm used by AntennaPod. This class assumes that
 * the client uses the {@link EpisodeCleanupAlgorithm}.
 */
public class AutomaticDownloadAlgorithm {
    private static final String TAG = "DownloadAlgorithm";

    /**
     * Looks for undownloaded episodes in the queue or list of new items and request a download if
     * 1. Network is available
     * 2. The device is charging or the user allows auto download on battery
     * 3. There is free space in the episode cache
     * This method is executed on an internal single thread executor.
     *
     * @param context  Used for accessing the DB.
     * @return A Runnable that will be submitted to an ExecutorService.
     */
    public Runnable autoDownloadUndownloadedItems(final Context context) {
        return () -> {

            // true if we should auto download based on network status
            boolean networkShouldAutoDl = NetworkUtils.isAutoDownloadAllowed();

            // true if we should auto download based on power status
            boolean powerShouldAutoDl = deviceCharging(context) || UserPreferences.isEnableAutodownloadOnBattery();

            // we should only auto download if both network AND power are happy
            if (networkShouldAutoDl && powerShouldAutoDl) {

                Log.d(TAG, "Performing auto-dl of undownloaded episodes");

                boolean globalAutoDownloadEnabled = UserPreferences.isEnableAutodownloadGlobal();
                boolean autoDownloadQueueEnabled = UserPreferences.isEnableAutodownloadQueue();
                final List<FeedItem> newItems = DBReader.getAutoDownloadCandidates(
                        globalAutoDownloadEnabled, autoDownloadQueueEnabled);
                final List<FeedItem> candidates = new ArrayList<>();

                for (FeedItem newItem : newItems) {
                    FeedPreferences feedPrefs = newItem.getFeed().getPreferences();
                    boolean shouldAdd = (autoDownloadQueueEnabled && newItem.isTagged(FeedItem.TAG_QUEUE))
                            || (feedPrefs.isAutoDownload(globalAutoDownloadEnabled)
                            && feedPrefs.getFilter().shouldAutoDownload(newItem));
                    if (shouldAdd) {
                        candidates.add(newItem);
                    }
                }

                // filter items that are not auto downloadable
                Iterator<FeedItem> it = candidates.iterator();
                while (it.hasNext()) {
                    FeedItem item = it.next();
                    if (!item.isAutoDownloadEnabled()
                            || item.isDownloaded()
                            || !item.hasMedia()
                            || item.getFeed().isLocalFeed()) {
                        it.remove();
                    }
                }

                List<FeedItem> itemsToDownload = prepareDownloads(context, candidates);
                if (!itemsToDownload.isEmpty()) {
                    Log.d(TAG, "Enqueueing " + itemsToDownload.size() + " items for download");

                    for (FeedItem episode : itemsToDownload) {
                        DownloadServiceInterface.get().download(context, episode);
                    }
                }
            }
        };
    }

    private List<FeedItem> prepareDownloads(Context context, List<FeedItem> candidates) {
        if (candidates.isEmpty()) {
            return Collections.emptyList();
        }
        int limit = UserPreferences.getEpisodeCacheSize();
        boolean cleaned = false;
        while (true) {
            Set<Long> active = DownloadServiceInterface.get().getActiveDownloadIds(context);
            if (active == null) {
                return Collections.emptyList();
            }
            Set<Long> occupied = new HashSet<>(DBReader.getDownloadedMediaIds());
            final int downloaded = occupied.size();
            occupied.addAll(active);
            Iterator<FeedItem> iterator = candidates.iterator();
            while (iterator.hasNext()) {
                if (occupied.contains(iterator.next().getMedia().getId())) {
                    iterator.remove();
                }
            }
            if (limit == UserPreferences.EPISODE_CACHE_SIZE_UNLIMITED) {
                return candidates;
            }
            int available = limit - occupied.size();
            int needed = Math.min(downloaded, candidates.size() - available);
            if (cleaned || needed <= 0 || candidates.isEmpty() || occupied.size() - downloaded >= limit) {
                return candidates.subList(0, Math.min(candidates.size(), Math.max(0, available)));
            }
            EpisodeCleanupAlgorithmFactory.build().performCleanup(context, needed);
            cleaned = true;
        }
    }

    /**
     * @return true if the device is charging
     */
    public static boolean deviceCharging(Context context) {
        // from http://developer.android.com/training/monitoring-device-state/battery-monitoring.html
        IntentFilter intentFilter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent batteryStatus = context.registerReceiver(null, intentFilter);

        int status = batteryStatus.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        return (status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL);

    }
}
