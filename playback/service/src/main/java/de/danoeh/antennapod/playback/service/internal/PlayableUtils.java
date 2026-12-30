package de.danoeh.antennapod.playback.service.internal;

import android.content.Context;

import java.util.Collections;
import java.util.Date;

import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedPreferences;
import de.danoeh.antennapod.net.sync.serviceinterface.SynchronizationQueue;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.storage.preferences.UserPreferences;

/**
 * Provides utility methods for FeedMedia objects.
 */
public abstract class PlayableUtils {
    /**
     * Saves the current position of this object.
     *
     * @param newPosition  new playback position in ms
     * @param timestamp  current time in ms
     */
    public static void saveCurrentPosition(FeedMedia media, int newPosition, long timestamp) {
        media.setPosition(newPosition);
        media.setLastPlayedTimeStatistics(timestamp);
        media.setLastPlayedTimeHistory(new Date(timestamp));
        FeedItem item = media.getItem();
        if (item != null && item.isNew()) {
            DBWriter.markItemsPlayed(FeedItem.UNPLAYED, false, Collections.singletonList(item));
        }
        DBWriter.setFeedMediaPlaybackInformation(media);
    }

    public static void updateDatabaseAfterPlayback(Context context, FeedMedia media, int startPosition,
                                                   boolean ended, boolean skipped, boolean wasPlayed) {
        if (media == null) {
            return;
        }

        FeedItem item = media.getItem();
        int smartMarkAsPlayedSecs = UserPreferences.getSmartMarkAsPlayedSecs();
        boolean almostEnded = media.getDuration() > 0
                && media.getPosition() >= media.getDuration() - smartMarkAsPlayedSecs * 1000;

        SynchronizationQueue.getInstance().enqueueEpisodePlayed(media, startPosition, ended || almostEnded);
        if (item != null) {
            if (ended || almostEnded || (skipped && !UserPreferences.shouldSkipKeepEpisode())) {
                DBWriter.markItemsPlayed(FeedItem.PLAYED, ended || almostEnded, Collections.singletonList(item));
                DBWriter.removeQueueItem(context, ended, item);
                // Reload, the feed preferences might have changed since the media was loaded
                Feed feed = DBReader.getFeed(item.getFeedId(), false, 0, 0);
                if (feed == null || feed.getPreferences() == null) {
                    feed = item.getFeed();
                }
                FeedPreferences.AutoDeleteAction action = feed.getPreferences().getCurrentAutoDelete();
                boolean autoDeleteEnabledGlobally = UserPreferences.isAutoDelete()
                        && (!item.getFeed().isLocalFeed() || UserPreferences.isAutoDeleteLocal());
                boolean shouldAutoDelete = action == FeedPreferences.AutoDeleteAction.ALWAYS
                        || (action == FeedPreferences.AutoDeleteAction.GLOBAL && autoDeleteEnabledGlobally);
                if (shouldAutoDelete && (!item.isTagged(FeedItem.TAG_FAVORITE)
                        || !UserPreferences.shouldFavoriteKeepEpisode())) {
                    DBWriter.deleteFeedMediaOfItem(context, media);
                }
            }
        }
        if (ended || wasPlayed) {
            DBWriter.addItemToPlaybackHistory(media);
        }
    }
}
