package de.danoeh.antennapod.event;

import androidx.annotation.NonNull;

import java.util.List;

import de.danoeh.antennapod.model.feed.FeedItem;

/**
 * Episodes were removed from the database entirely, not just their downloaded files.
 */
public class FeedItemsRemovedEvent {
    @NonNull public final List<FeedItem> items;

    public FeedItemsRemovedEvent(@NonNull List<FeedItem> items) {
        this.items = items;
    }
}
