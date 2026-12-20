package de.danoeh.antennapod.ui.screen.onlinefeedview;

import androidx.annotation.Nullable;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.storage.database.FeedItemDuplicateGuesser;

import java.util.List;

final class EpisodeMatcher {
    private static final long MAX_DATE_DIFFERENCE_MS = 24L * 60 * 60 * 1000;

    private EpisodeMatcher() {
    }

    @Nullable
    static FeedItem findEpisode(List<FeedItem> items, String guid, String title, Long date) {
        String canonicalTitle = FeedItemDuplicateGuesser.canonicalizeTitle(title);
        FeedItem closestMatch = null;
        long smallestDateDifference = Long.MAX_VALUE;
        for (FeedItem item : items) {
            if (guid != null && guid.equals(item.getItemIdentifier())) {
                return item;
            }
            if (!FeedItemDuplicateGuesser.sameAndNotEmpty(canonicalTitle,
                    FeedItemDuplicateGuesser.canonicalizeTitle(item.getTitle()))) {
                continue;
            }
            long difference = date == null || item.getPubDate() == null
                    ? 0 : Math.abs(item.getPubDate().getTime() - date);
            if (difference <= MAX_DATE_DIFFERENCE_MS && difference < smallestDateDifference) {
                smallestDateDifference = difference;
                closestMatch = item;
            }
        }
        return closestMatch;
    }
}
