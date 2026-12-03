package de.danoeh.antennapod.ui.screen.onlinefeedview;

import androidx.annotation.Nullable;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.storage.database.FeedItemDuplicateGuesser;

import java.util.ArrayList;
import java.util.List;

final class EpisodeMatcher {
    private static final long MAX_DATE_DIFFERENCE_MS = 24L * 60 * 60 * 1000;

    private EpisodeMatcher() {
    }

    @Nullable
    static FeedItem findEpisode(List<FeedItem> items, String guid, String title, Long date) {
        if (guid != null) {
            for (FeedItem item : items) {
                if (guid.equals(item.getItemIdentifier())) {
                    return item;
                }
            }
        }

        if (title == null) {
            return null;
        }

        List<FeedItem> titleMatches = new ArrayList<>();
        FeedItem closestMatch = null;
        long smallestDateDifference = Long.MAX_VALUE;
        boolean ambiguousClosestMatch = false;
        for (FeedItem item : items) {
            if (!FeedItemDuplicateGuesser.sameAndNotEmpty(
                    FeedItemDuplicateGuesser.canonicalizeTitle(title),
                    FeedItemDuplicateGuesser.canonicalizeTitle(item.getTitle()))) {
                continue;
            }
            titleMatches.add(item);
            if (date != null && item.getPubDate() != null) {
                long difference = Math.abs(item.getPubDate().getTime() - date);
                if (difference < smallestDateDifference) {
                    smallestDateDifference = difference;
                    closestMatch = item;
                    ambiguousClosestMatch = false;
                } else if (difference == smallestDateDifference) {
                    ambiguousClosestMatch = true;
                }
            }
        }

        if (date != null && closestMatch != null) {
            return !ambiguousClosestMatch && smallestDateDifference <= MAX_DATE_DIFFERENCE_MS
                    ? closestMatch : null;
        }
        return titleMatches.size() == 1 ? titleMatches.get(0) : null;
    }
}
