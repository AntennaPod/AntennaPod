package de.danoeh.antennapod.net.discovery;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

import static org.junit.Assert.assertEquals;

/**
 * Test class for {@link CombinedSearcher}
 */
public class CombinedSearcherTest {
    private static final PodcastSearcherRegistry.SearcherInfo ITUNES =
            new PodcastSearcherRegistry.SearcherInfo(new ItunesPodcastSearcher(), 1.0f);
    private static final PodcastSearcherRegistry.SearcherInfo PODCAST_INDEX =
            new PodcastSearcherRegistry.SearcherInfo(new PodcastIndexPodcastSearcher(), 1.0f);

    @Test
    public void testSamePodcastFromTwoProvidersIsListedOnce() {
        PodcastSearchResult itunes = result("Daily News", "https://itunes.apple.com/lookup?id=1", "News Corp");
        PodcastSearchResult podcastIndex = result("Daily News", "https://example.com/daily.xml", "News Corp");
        PodcastSearchResult other = result("Other Show", "https://example.com/other.xml", "Someone");

        List<PodcastSearchResult> results = search(Arrays.asList(ITUNES, PODCAST_INDEX),
                Collections.singletonList(itunes), Arrays.asList(podcastIndex, other));

        assertEquals(Arrays.asList(itunes, other), results);
    }

    @Test
    public void testItunesEntryIsKeptWhenAnotherProviderReturnsItFirst() {
        PodcastSearchResult podcastIndex = result("Daily News", "https://example.com/daily.xml", "News Corp");
        PodcastSearchResult itunes = result("Daily News", "https://itunes.apple.com/lookup?id=1", "News Corp");

        List<PodcastSearchResult> results = search(Arrays.asList(PODCAST_INDEX, ITUNES),
                Collections.singletonList(podcastIndex), Collections.singletonList(itunes));

        assertEquals(Collections.singletonList(itunes), results);
    }

    @Test
    public void testTitleAndAuthorAreComparedIgnoringCaseAndSurroundingSpaces() {
        PodcastSearchResult itunes = result("Daily News", "https://itunes.apple.com/lookup?id=1", "News Corp");
        PodcastSearchResult podcastIndex = result(" daily news ", "https://example.com/daily.xml", "NEWS CORP");

        List<PodcastSearchResult> results = search(Arrays.asList(ITUNES, PODCAST_INDEX),
                Collections.singletonList(itunes), Collections.singletonList(podcastIndex));

        assertEquals(Collections.singletonList(itunes), results);
    }

    @Test
    public void testSameTitleWithDifferentAuthorsIsKept() {
        PodcastSearchResult itunes = result("Daily News", "https://itunes.apple.com/lookup?id=1", "News Corp");
        PodcastSearchResult podcastIndex = result("Daily News", "https://example.com/daily.xml", "Local Radio");

        List<PodcastSearchResult> results = search(Arrays.asList(ITUNES, PODCAST_INDEX),
                Collections.singletonList(itunes), Collections.singletonList(podcastIndex));

        // Both rank the same, so only the set of results is certain, not their order
        assertEquals(2, results.size());
        assertEquals(new HashSet<>(Arrays.asList(itunes, podcastIndex)), new HashSet<>(results));
    }

    @Test
    public void testResultsWithoutAuthorAreKept() {
        PodcastSearchResult unknownAuthor = result("Daily News", "https://itunes.apple.com/lookup?id=1", "Unknown");
        PodcastSearchResult sameUnknownAuthor = result("Daily News", "https://example.com/daily.xml", "Unknown");
        PodcastSearchResult noAuthor = result("Daily News", "https://example.com/other.xml", null);

        List<PodcastSearchResult> results = search(Arrays.asList(ITUNES, PODCAST_INDEX),
                Collections.singletonList(unknownAuthor), Arrays.asList(sameUnknownAuthor, noAuthor));

        assertEquals(3, results.size());
        assertEquals(new HashSet<>(Arrays.asList(unknownAuthor, sameUnknownAuthor, noAuthor)), new HashSet<>(results));
    }

    @Test
    public void testSameTitleAndAuthorFromOneProviderIsKept() {
        PodcastSearchResult first = result("Daily News", "https://example.com/daily.xml", "News Corp");
        PodcastSearchResult second = result("Daily News", "https://example.org/daily.xml", "News Corp");

        List<PodcastSearchResult> results = search(Collections.singletonList(PODCAST_INDEX),
                Arrays.asList(first, second));

        assertEquals(Arrays.asList(first, second), results);
    }

    @Test
    public void testPodcastFoundByBothProvidersRanksFirst() {
        PodcastSearchResult itunesOther = result("Other Show", "https://itunes.apple.com/lookup?id=2", "Someone");
        PodcastSearchResult itunes = result("Daily News", "https://itunes.apple.com/lookup?id=1", "News Corp");
        PodcastSearchResult podcastIndex = result("Daily News", "https://example.com/daily.xml", "News Corp");
        PodcastSearchResult podcastIndexOther = result("Third Show", "https://example.com/third.xml", "Nobody");

        List<PodcastSearchResult> results = search(Arrays.asList(ITUNES, PODCAST_INDEX),
                Arrays.asList(itunesOther, itunes), Arrays.asList(podcastIndex, podcastIndexOther));

        assertEquals(Arrays.asList(itunes, itunesOther, podcastIndexOther), results);
    }

    private static List<PodcastSearchResult> search(List<PodcastSearcherRegistry.SearcherInfo> providers,
                                                    List<PodcastSearchResult> results) {
        return CombinedSearcher.weightSearchResults(Collections.singletonList(results), providers);
    }

    private static List<PodcastSearchResult> search(List<PodcastSearcherRegistry.SearcherInfo> providers,
                                                    List<PodcastSearchResult> first, List<PodcastSearchResult> second) {
        return CombinedSearcher.weightSearchResults(Arrays.asList(first, second), providers);
    }

    private static PodcastSearchResult result(String title, String feedUrl, String author) {
        return new PodcastSearchResult(title, null, feedUrl, author);
    }
}
