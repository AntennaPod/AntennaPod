package de.danoeh.antennapod.ui.share;

import android.content.Context;
import android.net.Uri;
import androidx.test.platform.app.InstrumentationRegistry;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.net.common.UrlChecker;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.Date;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class ShareUtilsTest {
    private static final String FEED_URL = "https://example.org/feed?a=1&b=2";
    private static final String MEDIA_URL = "https://example.org/episode one.mp3";
    private static final String EPISODE_TITLE = "Part 1: Questions & Answers?";
    private static final String GUID = "https://example.org/?p=123";

    @Test
    public void episodeDeepLinkRoundTrip() {
        String link = ShareUtils.getEpisodeDeepLink(createItem(), true);
        Uri uri = Uri.parse(link);

        assertEquals(FEED_URL, UrlChecker.prepareUrl(link));
        assertEquals("Podcast: Title", uri.getQueryParameter("title"));
        assertEquals(GUID, uri.getQueryParameter("eGuid"));
        assertEquals(EPISODE_TITLE, uri.getQueryParameter("eTitle"));
        assertEquals("1700000000000", uri.getQueryParameter("eDate"));
        assertEquals(MEDIA_URL, uri.getQueryParameter("eMedia"));
        assertEquals("61", uri.getQueryParameter("eTime"));
    }

    @Test
    public void episodeDeepLinkHidesContainedUrls() {
        String link = ShareUtils.getEpisodeDeepLink(createItem(), true);

        assertTrue(link.startsWith("https://antennapod.org/deeplink/episode?"));
        assertEquals(0, link.lastIndexOf("htt"));
    }

    @Test
    public void episodeDeepLinkWithoutPosition() {
        String link = ShareUtils.getEpisodeDeepLink(createItem(), false);

        assertNull(Uri.parse(link).getQueryParameter("eTime"));
    }

    @Test
    public void socialShareTextContainsExtractableDeepLink() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        FeedItem item = createItem();
        String text = ShareUtils.getSocialFeedItemShareText(context, item, true, false);

        assertEquals(ShareUtils.getEpisodeDeepLink(item, true), UrlChecker.extractDeeplink(text));
    }

    @Test
    public void abbreviatedShareTextShortensDeepLink() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        FeedItem item = createItem();
        String text = ShareUtils.getSocialFeedItemShareText(context, item, true, true);

        assertFalse(text.contains(ShareUtils.getEpisodeDeepLink(item, true)));
    }

    private FeedItem createItem() {
        Feed feed = new Feed(FEED_URL, null, "Podcast: Title");
        FeedItem item = new FeedItem(1, EPISODE_TITLE, GUID, null,
                new Date(1_700_000_000_000L), FeedItem.UNPLAYED, feed);
        FeedMedia media = new FeedMedia(item, MEDIA_URL, 0, "audio/mpeg");
        media.setPosition(61_000);
        item.setMedia(media);
        return item;
    }
}
