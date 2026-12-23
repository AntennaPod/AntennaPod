package de.danoeh.antennapod.ui.glide;

import androidx.annotation.NonNull;
import com.bumptech.glide.Priority;
import com.bumptech.glide.load.data.DataFetcher;
import com.bumptech.glide.load.model.GlideUrl;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.apache.commons.io.IOUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.io.File;
import java.io.InputStream;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
public class ResizingOkHttpStreamFetcherTest {

    @Test
    public void testTempFilesDeletedWithoutCleanup() throws Exception {
        final byte[] image = {1, 2, 3, 4};
        OkHttpClient client = new OkHttpClient.Builder()
                .addInterceptor(chain -> new Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(ResponseBody.create(image, null))
                        .build())
                .build();
        final int filesBefore = countTempFiles();
        CompletableFuture<InputStream> result = new CompletableFuture<>();
        new ResizingOkHttpStreamFetcher(client, new GlideUrl("http://example.com/image.png"))
                .loadData(Priority.NORMAL, new DataFetcher.DataCallback<InputStream>() {
                    @Override
                    public void onDataReady(InputStream data) {
                        result.complete(data);
                    }

                    @Override
                    public void onLoadFailed(@NonNull Exception e) {
                        result.completeExceptionally(e);
                    }
                });
        try (InputStream stream = result.get(10, TimeUnit.SECONDS)) {
            client.dispatcher().executorService().shutdown();
            client.dispatcher().executorService().awaitTermination(10, TimeUnit.SECONDS);
            assertEquals(filesBefore, countTempFiles());
            assertArrayEquals(image, IOUtils.toByteArray(stream));
        }
    }

    private int countTempFiles() {
        return new File(System.getProperty("java.io.tmpdir"))
                .listFiles((dir, name) -> name.startsWith("resize_")).length;
    }
}
