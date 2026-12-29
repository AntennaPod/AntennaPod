package de.danoeh.antennapod.model.feed;

import org.junit.Test;

import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FeedFilterTest {

    @Test
    public void testNullFilter() {
        FeedFilter filter = new FeedFilter();
        FeedItem item = new FeedItem();
        item.setTitle("Hello world");

        assertFalse(filter.excludeOnly());
        assertFalse(filter.includeOnly());
        assertEquals("", filter.getExcludeFilterRaw());
        assertEquals("", filter.getIncludeFilterRaw());
        assertTrue(filter.shouldAutoDownload(item));
    }

    @Test
    public void testBasicIncludeFilter() {
        String includeFilter = "Hello";
        FeedFilter filter = new FeedFilter(includeFilter, "");
        FeedItem item = new FeedItem();
        item.setTitle("Hello world");

        FeedItem item2 = new FeedItem();
        item2.setTitle("Don't include me");

        assertFalse(filter.excludeOnly());
        assertTrue(filter.includeOnly());
        assertEquals("", filter.getExcludeFilterRaw());
        assertEquals(includeFilter, filter.getIncludeFilterRaw());
        assertTrue(filter.shouldAutoDownload(item));
        assertFalse(filter.shouldAutoDownload(item2));
    }

    @Test
    public void testBasicExcludeFilter() {
        String excludeFilter = "Hello";
        FeedFilter filter = new FeedFilter("", excludeFilter);
        FeedItem item = new FeedItem();
        item.setTitle("Hello world");

        FeedItem item2 = new FeedItem();
        item2.setTitle("Item2");

        assertTrue(filter.excludeOnly());
        assertFalse(filter.includeOnly());
        assertEquals(excludeFilter, filter.getExcludeFilterRaw());
        assertEquals("", filter.getIncludeFilterRaw());
        assertFalse(filter.shouldAutoDownload(item));
        assertTrue(filter.shouldAutoDownload(item2));
    }

    @Test
    public void testComplexIncludeFilter() {
        String includeFilter = "Hello \n\"Two words\"";
        FeedFilter filter = new FeedFilter(includeFilter, "");
        FeedItem item = new FeedItem();
        item.setTitle("hello world");

        FeedItem item2 = new FeedItem();
        item2.setTitle("Two three words");

        FeedItem item3 = new FeedItem();
        item3.setTitle("One two words");

        assertFalse(filter.excludeOnly());
        assertTrue(filter.includeOnly());
        assertEquals("", filter.getExcludeFilterRaw());
        assertEquals(includeFilter, filter.getIncludeFilterRaw());
        assertTrue(filter.shouldAutoDownload(item));
        assertFalse(filter.shouldAutoDownload(item2));
        assertTrue(filter.shouldAutoDownload(item3));
    }

    @Test
    public void testComplexExcludeFilter() {
        String excludeFilter = "Hello \"Two words\"";
        FeedFilter filter = new FeedFilter("", excludeFilter);
        FeedItem item = new FeedItem();
        item.setTitle("hello world");

        FeedItem item2 = new FeedItem();
        item2.setTitle("One three words");

        FeedItem item3 = new FeedItem();
        item3.setTitle("One two words");

        assertTrue(filter.excludeOnly());
        assertFalse(filter.includeOnly());
        assertEquals(excludeFilter, filter.getExcludeFilterRaw());
        assertEquals("", filter.getIncludeFilterRaw());
        assertFalse(filter.shouldAutoDownload(item));
        assertTrue(filter.shouldAutoDownload(item2));
        assertFalse(filter.shouldAutoDownload(item3));
    }

    @Test
    public void testComboFilter() {
        String includeFilter = "Hello world";
        String excludeFilter = "dislike";
        FeedFilter filter = new FeedFilter(includeFilter, excludeFilter);

        FeedItem download = new FeedItem();
        download.setTitle("Hello everyone!");
        // because, while it has words from the include filter it also has exclude words
        FeedItem doNotDownload = new FeedItem();
        doNotDownload.setTitle("I dislike the world");
        // because it has no words from the include filter
        FeedItem doNotDownload2 = new FeedItem();
        doNotDownload2.setTitle("no words to include");

        assertTrue(filter.hasExcludeFilter());
        assertTrue(filter.hasIncludeFilter());
        assertTrue(filter.shouldAutoDownload(download));
        assertFalse(filter.shouldAutoDownload(doNotDownload));
        assertFalse(filter.shouldAutoDownload(doNotDownload2));
    }

    @Test
    public void testIncludeFilterWithMinimalDuration() {
        FeedFilter filter = new FeedFilter("News", "", 60);
        FeedItem item = new FeedItem();
        FeedMedia media = FeedMediaMother.anyFeedMedia();
        item.setMedia(media);
        item.setTitle("Daily News");

        media.setDuration(60_000);
        assertTrue(filter.shouldAutoDownload(item));
        item.setTitle("Sports");
        assertFalse(filter.shouldAutoDownload(item));
        media.setDuration(0);
        assertFalse(filter.shouldAutoDownload(item));
    }

    @Test
    public void testMinimalDurationFilter() {
        FeedItem download = new FeedItem();
        download.setTitle("Hello friend!");
        FeedMedia downloadMedia = FeedMediaMother.anyFeedMedia();
        downloadMedia.setDuration((int) TimeUnit.MILLISECONDS.convert(5, TimeUnit.MINUTES));
        download.setMedia(downloadMedia);
        // because duration of the media in unknown
        FeedItem download2 = new FeedItem();
        download2.setTitle("Hello friend!");
        FeedMedia unknownDurationMedia = FeedMediaMother.anyFeedMedia();
        download2.setMedia(unknownDurationMedia);
        // because it is not long enough
        FeedItem doNotDownload = new FeedItem();
        doNotDownload.setTitle("Hello friend!");
        FeedMedia doNotDownloadMedia = FeedMediaMother.anyFeedMedia();
        doNotDownloadMedia.setDuration((int) TimeUnit.MILLISECONDS.convert(2, TimeUnit.MINUTES));
        doNotDownload.setMedia(doNotDownloadMedia);

        int minimalDurationFilter = 3 * 60;
        FeedFilter filter = new FeedFilter("", "", minimalDurationFilter);

        assertTrue(filter.hasMinimalDurationFilter());
        assertTrue(filter.shouldAutoDownload(download));
        assertFalse(filter.shouldAutoDownload(doNotDownload));
        assertTrue(filter.shouldAutoDownload(download2));
    }

}
