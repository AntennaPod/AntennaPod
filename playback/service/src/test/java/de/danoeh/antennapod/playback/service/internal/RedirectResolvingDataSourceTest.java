package de.danoeh.antennapod.playback.service.internal;

import android.net.Uri;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.HttpDataSource;
import de.danoeh.antennapod.net.common.RedirectChecker;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.robolectric.RobolectricTestRunner;

import java.io.IOException;
import java.util.Collections;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@RunWith(RobolectricTestRunner.class)
public class RedirectResolvingDataSourceTest {
    private static final String ORIGINAL_URL = "https://example.com/episode.mp3";
    private static final String EXPIRED_URL = "https://cdn.example.com/episode.mp3?signature=expired";
    private static final String FRESH_URL = "https://cdn.example.com/episode.mp3?signature=fresh";
    private static final long LENGTH = 42;

    private final DataSource upstream = mock(DataSource.class);
    private final ConcurrentHashMap<String, String> redirectCache = new ConcurrentHashMap<>();
    private final RedirectResolvingDataSource dataSource = new RedirectResolvingDataSource(upstream, redirectCache);
    private MockedStatic<RedirectChecker> redirectChecker;

    @Before
    public void setUp() {
        redirectChecker = mockStatic(RedirectChecker.class);
    }

    @After
    public void tearDown() {
        redirectChecker.close();
    }

    @Test
    public void redirectIsResolvedOnlyOnce() throws IOException {
        redirectChecker.when(() -> RedirectChecker.getFinalUrl(ORIGINAL_URL)).thenReturn(FRESH_URL);
        when(upstream.open(withUrl(FRESH_URL))).thenReturn(LENGTH);

        assertEquals(LENGTH, dataSource.open(spec(ORIGINAL_URL)));
        assertEquals(LENGTH, dataSource.open(spec(ORIGINAL_URL)));

        redirectChecker.verify(() -> RedirectChecker.getFinalUrl(ORIGINAL_URL), times(1));
        verify(upstream, times(2)).open(withUrl(FRESH_URL));
    }

    @Test
    public void expiredRedirectIsResolvedAgain() throws IOException {
        redirectCache.put(ORIGINAL_URL, EXPIRED_URL);
        redirectChecker.when(() -> RedirectChecker.getFinalUrl(ORIGINAL_URL)).thenReturn(FRESH_URL);
        when(upstream.open(withUrl(EXPIRED_URL))).thenThrow(httpError(403));
        when(upstream.open(withUrl(FRESH_URL))).thenReturn(LENGTH);

        assertEquals(LENGTH, dataSource.open(spec(ORIGINAL_URL)));

        assertEquals(FRESH_URL, redirectCache.get(ORIGINAL_URL));
        InOrder inOrder = inOrder(upstream);
        inOrder.verify(upstream).open(withUrl(EXPIRED_URL));
        inOrder.verify(upstream).close();
        inOrder.verify(upstream).open(withUrl(FRESH_URL));
    }

    @Test
    public void failingRedirectIsRetriedOnlyOnce() throws IOException {
        redirectCache.put(ORIGINAL_URL, EXPIRED_URL);
        redirectChecker.when(() -> RedirectChecker.getFinalUrl(ORIGINAL_URL)).thenReturn(FRESH_URL);
        when(upstream.open(any())).thenThrow(httpError(403));

        assertThrows(HttpDataSource.InvalidResponseCodeException.class, () -> dataSource.open(spec(ORIGINAL_URL)));

        verify(upstream, times(2)).open(any());
    }

    @Test
    public void errorWithoutRedirectIsNotRetried() throws IOException {
        redirectChecker.when(() -> RedirectChecker.getFinalUrl(ORIGINAL_URL)).thenReturn(ORIGINAL_URL);
        when(upstream.open(any())).thenThrow(httpError(404));

        assertThrows(HttpDataSource.InvalidResponseCodeException.class, () -> dataSource.open(spec(ORIGINAL_URL)));

        verify(upstream, times(1)).open(any());
    }

    @Test
    public void localFileIsNotResolved() throws IOException {
        String localUrl = "file:///sdcard/episode.mp3";
        when(upstream.open(withUrl(localUrl))).thenReturn(LENGTH);

        assertEquals(LENGTH, dataSource.open(spec(localUrl)));

        redirectChecker.verify(() -> RedirectChecker.getFinalUrl(anyString()), never());
    }

    private static DataSpec spec(String url) {
        return new DataSpec(Uri.parse(url));
    }

    private static DataSpec withUrl(String url) {
        return argThat(dataSpec -> dataSpec != null && url.equals(dataSpec.uri.toString()));
    }

    private static HttpDataSource.InvalidResponseCodeException httpError(int code) {
        return new HttpDataSource.InvalidResponseCodeException(code, null, null, Collections.emptyMap(),
                spec(ORIGINAL_URL), new byte[0]);
    }
}
