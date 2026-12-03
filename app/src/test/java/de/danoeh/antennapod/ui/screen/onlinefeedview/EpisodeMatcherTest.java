package de.danoeh.antennapod.ui.screen.onlinefeedview;

import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Date;

import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

public class EpisodeMatcherTest {
    private static final long EPISODE_DATE = 1_700_000_000_000L;

    @Test
    public void guidMatchTakesPriority() {
        FeedItem guidMatch = item("Different title", "shared-guid", EPISODE_DATE);
        FeedItem titleMatch = item("Episode title", "other-guid", EPISODE_DATE);

        assertSame(guidMatch, EpisodeMatcher.findEpisode(
                Arrays.asList(titleMatch, guidMatch), "shared-guid", "Episode title", EPISODE_DATE));
    }

    @Test
    public void titleAndDateSelectClosestEpisode() {
        FeedItem older = item("Episode title", "older", EPISODE_DATE - 60_000);
        FeedItem closest = item("Episode title", "closest", EPISODE_DATE + 10_000);

        assertSame(closest, EpisodeMatcher.findEpisode(
                Arrays.asList(older, closest), "missing-guid", "Episode title", EPISODE_DATE));
    }

    @Test
    public void titleMatchingUsesExistingTitleCanonicalization() {
        FeedItem match = item("Episode — “Title”", "guid", EPISODE_DATE);

        assertSame(match, EpisodeMatcher.findEpisode(
                Collections.singletonList(match), null, "Episode - \"Title\"", EPISODE_DATE));
    }

    @Test
    public void duplicateTitleAndEquidistantDatesAreAmbiguous() {
        FeedItem before = item("Episode title", "before", EPISODE_DATE - 10_000);
        FeedItem after = item("Episode title", "after", EPISODE_DATE + 10_000);

        assertNull(EpisodeMatcher.findEpisode(
                Arrays.asList(before, after), null, "Episode title", EPISODE_DATE));
    }

    @Test
    public void uniqueTitleIsFallbackWhenDateIsUnavailable() {
        FeedItem match = item("Episode title", "guid", null);

        assertSame(match, EpisodeMatcher.findEpisode(
                Collections.singletonList(match), null, "Episode title", EPISODE_DATE));
    }

    @Test
    public void duplicateTitlesWithoutUsableDatesAreAmbiguous() {
        FeedItem first = item("Episode title", "first", null);
        FeedItem second = item("Episode title", "second", null);

        assertNull(EpisodeMatcher.findEpisode(
                Arrays.asList(first, second), null, "Episode title", EPISODE_DATE));
    }

    @Test
    public void dateOutsideToleranceDoesNotMatch() {
        FeedItem match = item("Episode title", "guid", EPISODE_DATE + 2 * 24 * 60 * 60 * 1000L);

        assertNull(EpisodeMatcher.findEpisode(
                Collections.singletonList(match), null, "Episode title", EPISODE_DATE));
    }

    private FeedItem item(String title, String guid, Long date) {
        return new FeedItem(1, title, guid, null, date == null ? null : new Date(date),
                FeedItem.UNPLAYED, new Feed("https://example.org/feed", null));
    }
}
