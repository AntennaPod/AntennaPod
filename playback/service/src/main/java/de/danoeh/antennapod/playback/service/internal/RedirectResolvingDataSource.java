package de.danoeh.antennapod.playback.service.internal;

import android.net.Uri;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.datasource.TransferListener;
import de.danoeh.antennapod.net.common.RedirectChecker;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@OptIn(markerClass = UnstableApi.class)
class RedirectResolvingDataSource implements DataSource {
    private final DataSource upstream;
    private final ConcurrentHashMap<String, String> redirectCache;

    RedirectResolvingDataSource(DataSource upstream, ConcurrentHashMap<String, String> redirectCache) {
        this.upstream = upstream;
        this.redirectCache = redirectCache;
    }

    @Override
    public void addTransferListener(@NonNull TransferListener transferListener) {
        upstream.addTransferListener(transferListener);
    }

    @Override
    public long open(@NonNull DataSpec dataSpec) throws IOException {
        try {
            return upstream.open(resolve(dataSpec));
        } catch (HttpDataSource.InvalidResponseCodeException e) {
            String originalUrl = dataSpec.uri.toString();
            String resolvedUrl = redirectCache.remove(originalUrl);
            if (resolvedUrl == null || resolvedUrl.equals(originalUrl)) {
                throw e;
            }
            upstream.close();
            return upstream.open(resolve(dataSpec));
        }
    }

    private DataSpec resolve(DataSpec dataSpec) {
        String originalUrl = dataSpec.uri.toString();
        if (!originalUrl.startsWith("http")) {
            return dataSpec;
        }
        String resolvedUrl = redirectCache.get(originalUrl);
        if (resolvedUrl == null) {
            resolvedUrl = RedirectChecker.getFinalUrl(originalUrl);
            redirectCache.putIfAbsent(originalUrl, resolvedUrl);
        }
        if (resolvedUrl.equals(originalUrl)) {
            return dataSpec;
        }
        return dataSpec.withUri(Uri.parse(resolvedUrl));
    }

    @Override
    public int read(@NonNull byte[] buffer, int offset, int length) throws IOException {
        return upstream.read(buffer, offset, length);
    }

    @Nullable
    @Override
    public Uri getUri() {
        return upstream.getUri();
    }

    @NonNull
    @Override
    public Map<String, List<String>> getResponseHeaders() {
        return upstream.getResponseHeaders();
    }

    @Override
    public void close() throws IOException {
        upstream.close();
    }
}
