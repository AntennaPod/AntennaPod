package de.danoeh.antennapod.net.common;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Test class for {@link UrlChecker}
 */
@RunWith(RobolectricTestRunner.class)
public class UrlCheckerTest {

    @Test
    public void testValidLocalhostUrl() {
        assertTrue(UrlChecker.isValidUrl("http://localhost:8080/feed"));
    }

    @Test
    public void testValidSingleLabelHostUrl() {
        assertTrue(UrlChecker.isValidUrl("https://podcast-server/feed"));
        assertTrue(UrlChecker.isValidUrl("HTTP://podcast-server/feed"));
    }

    @Test
    public void testValidIpv6Url() {
        assertTrue(UrlChecker.isValidUrl("http://[::1]:8080/feed"));
    }

    @Test
    public void testValidUrl() {
        assertTrue(UrlChecker.isValidUrl("https://example.com/feed"));
        assertTrue(UrlChecker.isValidUrl("example.com/feed"));
        assertTrue(UrlChecker.isValidUrl("http://192.168.1.2:8080/feed"));
        assertTrue(UrlChecker.isValidUrl("192.168.1.2:8080/feed"));
    }

    @Test
    public void testSearchQueryIsNotUrl() {
        assertFalse(UrlChecker.isValidUrl("podcast"));
        assertFalse(UrlChecker.isValidUrl("some podcast"));
        assertFalse(UrlChecker.isValidUrl("podcast-server"));
    }

    @Test
    public void testInvalidUrl() {
        assertFalse(UrlChecker.isValidUrl(""));
        assertFalse(UrlChecker.isValidUrl(" "));
        assertFalse(UrlChecker.isValidUrl("not a url"));
        assertFalse(UrlChecker.isValidUrl("http://"));
        assertFalse(UrlChecker.isValidUrl("http:localhost/feed"));
        assertFalse(UrlChecker.isValidUrl("http:/localhost/feed"));
        assertFalse(UrlChecker.isValidUrl("http://localhost:invalid/feed"));
        assertFalse(UrlChecker.isValidUrl("http://podcast server/feed"));
    }

    @Test
    public void testValidHost() {
        assertTrue(UrlChecker.isValidHost("localhost"));
        assertTrue(UrlChecker.isValidHost("proxy.example.com"));
        assertTrue(UrlChecker.isValidHost("127.0.0.1"));
    }

    @Test
    public void testValidIpv6Host() {
        assertTrue(UrlChecker.isValidHost("::"));
        assertTrue(UrlChecker.isValidHost("[::]"));
        assertTrue(UrlChecker.isValidHost("::1"));
        assertTrue(UrlChecker.isValidHost("[::1]"));
        assertTrue(UrlChecker.isValidHost("2001:db8::8a2e:370:7334"));
        assertTrue(UrlChecker.isValidHost("::ffff:192.168.0.1"));
    }

    @Test
    public void testInvalidHost() {
        assertFalse(UrlChecker.isValidHost(""));
        assertFalse(UrlChecker.isValidHost("proxy host"));
        assertFalse(UrlChecker.isValidHost("127.0.0.1:9050"));
        assertFalse(UrlChecker.isValidHost(":::"));
        assertFalse(UrlChecker.isValidHost("1:2:3:4:5:6:7:8:9"));
        assertFalse(UrlChecker.isValidHost("[::1"));
        assertFalse(UrlChecker.isValidHost("[::1]:9050"));
        assertFalse(UrlChecker.isValidHost("::1]/x[::1"));
    }

    @Test
    public void testCorrectURLHttp() {
        final String in = "http://example.com";
        final String out = UrlChecker.prepareUrl(in);
        assertEquals(in, out);
    }

    @Test
    public void testCorrectURLHttps() {
        final String in = "https://example.com";
        final String out = UrlChecker.prepareUrl(in);
        assertEquals(in, out);
    }

    @Test
    public void testMissingProtocol() {
        final String in = "example.com";
        final String out = UrlChecker.prepareUrl(in);
        assertEquals("http://example.com", out);
    }

    @Test
    public void testFeedProtocol() {
        final String in = "feed://example.com";
        final String out = UrlChecker.prepareUrl(in);
        assertEquals("http://example.com", out);
    }

    @Test
    public void testPcastProtocolNoScheme() {
        final String in = "pcast://example.com";
        final String out = UrlChecker.prepareUrl(in);
        assertEquals("http://example.com", out);
    }

    @Test
    public void testItpcProtocol() {
        final String in = "itpc://example.com";
        final String out = UrlChecker.prepareUrl(in);
        assertEquals("http://example.com", out);
    }

    @Test
    public void testItpcProtocolWithScheme() {
        final String in = "itpc://https://example.com";
        final String out = UrlChecker.prepareUrl(in);
        assertEquals("https://example.com", out);
    }

    @Test
    public void testWhiteSpaceUrlShouldNotAppend() {
        final String in = "\n http://example.com \t";
        final String out = UrlChecker.prepareUrl(in);
        assertEquals("http://example.com", out);
    }

    @Test
    public void testWhiteSpaceShouldAppend() {
        final String in = "\n example.com \t";
        final String out = UrlChecker.prepareUrl(in);
        assertEquals("http://example.com", out);
    }

    @Test
    public void testAntennaPodSubscribeProtocolNoScheme() {
        final String in = "antennapod-subscribe://example.com";
        final String out = UrlChecker.prepareUrl(in);
        assertEquals("http://example.com", out);
    }

    @Test
    public void testPcastProtocolWithScheme() {
        final String in = "pcast://https://example.com";
        final String out = UrlChecker.prepareUrl(in);
        assertEquals("https://example.com", out);
    }

    @Test
    public void testAntennaPodSubscribeProtocolWithScheme() {
        final String in = "antennapod-subscribe://https://example.com";
        final String out = UrlChecker.prepareUrl(in);
        assertEquals("https://example.com", out);
    }

    @Test
    public void testSubscribeOnAndroidUrl() {
        assertEquals("https://Example.com/Feed?Token=AbC",
                UrlChecker.prepareUrl("https://subscribeonandroid.com/Example.com/Feed?Token=AbC"));
    }

    @Test
    public void testSubscribeOnAndroidUrlWithUppercaseHost() {
        assertEquals("https://Example.com/Feed?Token=AbC",
                UrlChecker.prepareUrl("https://SUBSCRIBEONANDROID.COM/Example.com/Feed?Token=AbC"));
    }

    @Test
    public void testSubscribeOnAndroidUrlWithMixedCaseHost() {
        assertEquals("https://Example.com/Feed?Token=AbC",
                UrlChecker.prepareUrl("https://WwW.SuBsCrIbEoNaNdRoId.CoM/Example.com/Feed?Token=AbC"));
    }

    @Test
    public void testSubscribeOnAndroidUrlWithoutScheme() {
        assertEquals("http://Example.com/Feed?Token=AbC",
                UrlChecker.prepareUrl("SUBSCRIBEONANDROID.COM/Example.com/Feed?Token=AbC"));
    }

    @Test
    public void testAntennaPodSubscribeDeeplink() throws UnsupportedEncodingException {
        final String feed = "http://example.org/podcast.rss";
        assertEquals(feed, UrlChecker.prepareUrl("https://antennapod.org/deeplink/subscribe?url=" + feed));
        assertEquals(feed, UrlChecker.prepareUrl("http://antennapod.org/deeplink/subscribe?url=" + feed));
        assertEquals(feed, UrlChecker.prepareUrl("http://antennapod.org/deeplink/subscribe/?url=" + feed));
        assertEquals(feed, UrlChecker.prepareUrl("https://www.antennapod.org/deeplink/subscribe?url=" + feed));
        assertEquals(feed, UrlChecker.prepareUrl("http://www.antennapod.org/deeplink/subscribe?url=" + feed));
        assertEquals(feed, UrlChecker.prepareUrl("http://www.antennapod.org/deeplink/subscribe/?url=" + feed));
        assertEquals(feed, UrlChecker.prepareUrl("http://www.antennapod.org/deeplink/subscribe?url="
                + URLEncoder.encode(feed, "UTF-8")));
        assertEquals(feed, UrlChecker.prepareUrl("http://www.antennapod.org/deeplink/subscribe?url="
                + "example.org/podcast.rss"));
        assertEquals(feed, UrlChecker.prepareUrl("https://antennapod.org/deeplink/subscribe?url=" + feed + "&title=a"));
        assertEquals(feed, UrlChecker.prepareUrl("https://antennapod.org/deeplink/subscribe?url="
                + URLEncoder.encode(feed) + "&title=a"));
    }

    @Test
    public void testAntennaPodEpisodeDeeplink() {
        final String feed = "https://example.org/podcast.rss";
        final String deepLink = "https://antennapod.org/deeplink/episode?url="
                + URLEncoder.encode(feed) + "&eGuid=episode-123&eTitle=Episode&eDate=123456789";

        assertEquals(feed, UrlChecker.prepareUrl(deepLink));
        assertFalse(UrlChecker.isDeeplinkWithoutUrl(deepLink));
    }

    @Test
    public void testExtractEpisodeDeeplinkFromShareText() {
        final String deepLink = "https://antennapod.org/deeplink/episode?url=%68%74%74ps%3A%2F%2Fexample.org%2Ffeed"
                + "&eTitle=Episode%3A%20One";
        final String text = "Podcast: Episode: One\n\nAntennaPod episode link: " + deepLink
                + "\n\nMedia file: https://example.org/episode.mp3";

        String extracted = UrlChecker.extractDeeplink(text);
        assertEquals(deepLink, extracted);
        assertTrue(UrlChecker.isEpisodeDeeplink(extracted));
        assertFalse(UrlChecker.isDeeplinkWithoutUrl(extracted));
        assertEquals("https://example.org/feed", UrlChecker.prepareUrl(extracted));
    }

    @Test
    public void testExtractSubscribeDeeplinkFromShareText() {
        final String deepLink = "https://antennapod.org/deeplink/subscribe/?url=%68%74%74ps%3A%2F%2Fexample.org%2Ffeed"
                + "&title=Podcast%3A+Title";
        final String text = "Podcast: Title\n\n" + deepLink;

        String extracted = UrlChecker.extractDeeplink(text);
        assertEquals(deepLink, extracted);
        assertFalse(UrlChecker.isDeeplinkWithoutUrl(extracted));
        assertEquals("https://example.org/feed", UrlChecker.prepareUrl(extracted));
    }

    @Test
    public void testExtractDeeplinkKeepsOtherText() {
        assertEquals("https://example.org/feed", UrlChecker.extractDeeplink("https://example.org/feed"));
        assertEquals("Podcast: Title", UrlChecker.extractDeeplink("Podcast: Title"));
    }

    @Test
    public void testAntennaPodEpisodeSchemeDeeplink() {
        final String feed = "https://example.org/podcast.rss";
        final String deepLink = "antennapod-subscribe://episode?url="
                + URLEncoder.encode(feed) + "&title=Podcast&eGuid=episode-123&eTitle=Episode&eTime=42";

        assertTrue(UrlChecker.isEpisodeDeeplink(deepLink));
        assertEquals(feed, UrlChecker.prepareUrl(deepLink));
        assertFalse(UrlChecker.isDeeplinkWithoutUrl(deepLink));
    }

    @Test
    public void testAntennaPodSubscribeSchemeIsNotEpisodeDeeplink() {
        assertFalse(UrlChecker.isEpisodeDeeplink("antennapod-subscribe://episodes.example.org/feed"));
    }

    @Test
    public void testAntennaPodEpisodeDeeplinkWithoutFeedUrl() {
        assertTrue(UrlChecker.isDeeplinkWithoutUrl("https://antennapod.org/deeplink/episode?eTitle=Episode"));
    }

    @Test
    public void testProtocolRelativeUrlIsAbsolute() {
        final String in = "https://example.com";
        final String inBase = "http://examplebase.com";
        final String out = UrlChecker.prepareUrl(in, inBase);
        assertEquals(in, out);
    }

    @Test
    public void testProtocolRelativeUrlIsRelativeHttps() {
        final String in = "//example.com";
        final String inBase = "https://examplebase.com";
        final String out = UrlChecker.prepareUrl(in, inBase);
        assertEquals("https://example.com", out);
    }

    @Test
    public void testProtocolRelativeUrlIsHttpsWithApSubscribeProtocol() {
        final String in = "//example.com";
        final String inBase = "antennapod-subscribe://https://examplebase.com";
        final String out = UrlChecker.prepareUrl(in, inBase);
        assertEquals("https://example.com", out);
    }

    @Test
    public void testProtocolRelativeUrlBaseUrlNull() {
        final String in = "example.com";
        final String out = UrlChecker.prepareUrl(in, null);
        assertEquals("http://example.com", out);
    }

    @Test
    public void testUrlEqualsSame() {
        assertTrue(UrlChecker.urlEquals("https://www.example.com/test", "https://www.example.com/test"));
        assertTrue(UrlChecker.urlEquals("https://www.example.com/test", "https://www.example.com/test/"));
        assertTrue(UrlChecker.urlEquals("https://www.example.com/test", "https://www.example.com//test"));
        assertTrue(UrlChecker.urlEquals("https://www.example.com", "https://www.example.com/"));
        assertTrue(UrlChecker.urlEquals("https://www.example.com", "http://www.example.com"));
        assertTrue(UrlChecker.urlEquals("http://www.example.com/", "https://www.example.com/"));
        assertTrue(UrlChecker.urlEquals("https://www.example.com/?id=42", "https://www.example.com/?id=42"));
        assertTrue(UrlChecker.urlEquals("https://example.com/podcast%20test", "https://example.com/podcast test"));
        assertTrue(UrlChecker.urlEquals("https://example.com/?a=podcast%20test", "https://example.com/?a=podcast test"));
        assertTrue(UrlChecker.urlEquals("https://example.com/?", "https://example.com/"));
        assertTrue(UrlChecker.urlEquals("https://example.com/?", "https://example.com"));
        assertTrue(UrlChecker.urlEquals("https://Example.com", "https://example.com"));
        assertTrue(UrlChecker.urlEquals("https://example.com/test", "https://example.com/Test"));
        assertTrue(UrlChecker.urlEquals("antennapod_local:abc", "antennapod_local:abc"));
    }

    @Test
    public void testUrlEqualsDifferent() {
        assertFalse(UrlChecker.urlEquals("https://www.example.com/test", "https://www.example2.com/test"));
        assertFalse(UrlChecker.urlEquals("https://www.example.com/test", "https://www.example.de/test"));
        assertFalse(UrlChecker.urlEquals("https://example.com/", "https://otherpodcast.example.com/"));
        assertFalse(UrlChecker.urlEquals("https://www.example.com/?id=42&a=b", "https://www.example.com/?id=43&a=b"));
        assertFalse(UrlChecker.urlEquals("https://example.com/podcast%25test", "https://example.com/podcast test"));
        assertFalse(UrlChecker.urlEquals("antennapod_local:abc", "https://example.com/"));
    }
}
