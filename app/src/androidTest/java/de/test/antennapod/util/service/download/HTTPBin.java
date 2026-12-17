package de.test.antennapod.util.service.download;

import android.util.Base64;
import android.util.Log;

import androidx.annotation.NonNull;
import mockwebserver3.Dispatcher;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;
import okio.Buffer;
import org.apache.commons.io.IOUtils;
import org.apache.commons.lang3.StringUtils;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.URLConnection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPOutputStream;

import de.danoeh.antennapod.BuildConfig;

/**
 * Http server for testing purposes
 * <p/>
 * Supported features:
 * <p/>
 * /status/code: Returns HTTP response with the given status code
 * /redirect/n:  Redirects n times
 * /delay/n:     Delay response for n seconds
 * /basic-auth/username/password: Basic auth with username and password
 * /gzip/n:      Send gzipped data of size n bytes
 * /files/id:     Accesses the file with the specified ID (this has to be added first via serveFile).
 */
public class HTTPBin extends Dispatcher {
    private static final String TAG = "HTTPBin";

    private static final String MIME_HTML = "text/html";
    private static final String MIME_PLAIN = "text/plain";

    private final MockWebServer server = new MockWebServer();
    private final List<File> servedFiles;

    public HTTPBin() {
        this.servedFiles = new ArrayList<>();
    }

    public void start() throws IOException {
        server.setDispatcher(this);
        server.start(); // Let system pick a free port
    }

    public void stop() {
        server.close();
    }

    public String getBaseUrl() {
        return StringUtils.removeEnd(server.url("/").toString(), "/");
    }

    /**
     * Adds the given file to the server.
     *
     * @return The ID of the file or -1 if the file could not be added to the server.
     */
    public synchronized int serveFile(File file) {
        if (file == null) throw new IllegalArgumentException("file = null");
        if (!file.exists()) {
            return -1;
        }
        for (int i = 0; i < servedFiles.size(); i++) {
            if (servedFiles.get(i).getAbsolutePath().equals(file.getAbsolutePath())) {
                return i;
            }
        }
        servedFiles.add(file);
        return servedFiles.size() - 1;
    }

    public synchronized File accessFile(int id) {
        if (id < 0 || id >= servedFiles.size()) {
            return null;
        } else {
            return servedFiles.get(id);
        }
    }

    @NonNull
    @Override
    public MockResponse dispatch(@NonNull RecordedRequest request) {
        String path = request.getUrl().encodedPath();

        if (BuildConfig.DEBUG) Log.d(TAG, "Requested url: " + path);

        String[] segments = path.split("/");
        if (segments.length < 3) {
            Log.w(TAG, String.format(Locale.US, "Invalid number of URI segments: %d %s",
                    segments.length, Arrays.toString(segments)));
            return get404Error();
        }

        final String func = segments[1];
        final String param = segments[2];

        if (func.equalsIgnoreCase("status")) {
            try {
                int code = Integer.parseInt(param);
                return newResponse(code, MIME_HTML, "");
            } catch (NumberFormatException e) {
                e.printStackTrace();
                return getInternalError();
            }

        } else if (func.equalsIgnoreCase("redirect")) {
            try {
                int times = Integer.parseInt(param);
                if (times < 0) {
                    throw new NumberFormatException("times <= 0: " + times);
                }

                return getRedirectResponse(times - 1);
            } catch (NumberFormatException e) {
                e.printStackTrace();
                return getInternalError();
            }
        } else if (func.equalsIgnoreCase("delay")) {
            try {
                int sec = Integer.parseInt(param);
                if (sec <= 0) {
                    throw new NumberFormatException("sec <= 0: " + sec);
                }

                return getOKResponse().newBuilder().headersDelay(sec, TimeUnit.SECONDS).build();
            } catch (NumberFormatException e) {
                e.printStackTrace();
                return getInternalError();
            }
        } else if (func.equalsIgnoreCase("basic-auth")) {
            String authorization = request.getHeaders().get("Authorization");
            if (authorization == null) {
                Log.w(TAG, "No credentials provided");
                return getUnauthorizedResponse();
            }
            try {
                String credentials = new String(Base64.decode(authorization.split(" ")[1], 0), "UTF-8");
                String[] credentialParts = credentials.split(":");
                if (credentialParts.length != 2) {
                    Log.w(TAG, "Unable to split credentials: " + Arrays.toString(credentialParts));
                    return getInternalError();
                }
                if (credentialParts[0].equals(segments[2])
                        && credentialParts[1].equals(segments[3])) {
                    Log.i(TAG, "Credentials accepted");
                    return getOKResponse();
                } else {
                    Log.w(TAG, String.format("Invalid credentials. Expected %s, %s, but was %s, %s",
                            segments[2], segments[3], credentialParts[0], credentialParts[1]));
                    return getUnauthorizedResponse();
                }

            } catch (UnsupportedEncodingException e) {
                e.printStackTrace();
                return getInternalError();
            }
        } else if (func.equalsIgnoreCase("gzip")) {
            try {
                int size = Integer.parseInt(param);
                if (size <= 0) {
                    Log.w(TAG, "Invalid size for gzipped data: " + size);
                    throw new NumberFormatException();
                }

                return getGzippedResponse(size);
            } catch (NumberFormatException e) {
                e.printStackTrace();
                return getInternalError();
            } catch (IOException e) {
                e.printStackTrace();
                return getInternalError();
            }
        } else if (func.equalsIgnoreCase("files")) {
            try {
                int id = Integer.parseInt(param);
                if (id < 0) {
                    Log.w(TAG, "Invalid ID: " + id);
                    throw new NumberFormatException();
                }
                return getFileAccessResponse(id, request.getHeaders().get("Range"));

            } catch (NumberFormatException e) {
                e.printStackTrace();
                return getInternalError();
            }
        }

        return get404Error();
    }

    private synchronized MockResponse getFileAccessResponse(int id, String range) {
        File file = accessFile(id);
        if (file == null || !file.exists()) {
            Log.w(TAG, "File not found: " + id);
            return get404Error();
        }
        String contentRange = null;
        int status;
        try (InputStream inputStream = new FileInputStream(file)) {
            if (range != null) {
                // read range header field
                final String[] segments = range.split("=");
                if (segments.length != 2) {
                    Log.w(TAG, "Invalid segment length: " + Arrays.toString(segments));
                    return getInternalError();
                }
                final String type = StringUtils.substringBefore(range, "=");
                if (!type.equalsIgnoreCase("bytes")) {
                    Log.w(TAG, "Range is not specified in bytes: " + range);
                    return getInternalError();
                }
                try {
                    long start = Long.parseLong(StringUtils.substringBefore(segments[1], "-"));
                    if (start >= file.length()) {
                        return getRangeNotSatisfiable();
                    }

                    // skip 'start' bytes
                    IOUtils.skipFully(inputStream, start);
                    contentRange = "bytes " + start + (file.length() - 1) + "/" + file.length();

                } catch (NumberFormatException e) {
                    e.printStackTrace();
                    return getInternalError();
                }

                status = HttpURLConnection.HTTP_PARTIAL;

            } else {
                // request did not contain range header field
                status = HttpURLConnection.HTTP_OK;
            }

            MockResponse.Builder response = new MockResponse.Builder()
                    .code(status)
                    .body(new Buffer().readFrom(inputStream))
                    .addHeader("Accept-Ranges", "bytes");
            String mimeType = URLConnection.guessContentTypeFromName(file.getAbsolutePath());
            if (mimeType != null) {
                response.addHeader("Content-Type", mimeType);
            }
            if (contentRange != null) {
                response.addHeader("Content-Range", contentRange);
            }
            return response.build();
        } catch (IOException e) {
            e.printStackTrace();
            return getInternalError();
        }
    }

    private MockResponse getGzippedResponse(int size) throws IOException {
        try {
            Thread.sleep(200);
        } catch (InterruptedException e) {
            e.printStackTrace();
        }
        final byte[] buffer = new byte[size];
        Random random = new Random(System.currentTimeMillis());
        random.nextBytes(buffer);

        ByteArrayOutputStream compressed = new ByteArrayOutputStream(buffer.length);
        GZIPOutputStream gzipOutputStream = new GZIPOutputStream(compressed);
        gzipOutputStream.write(buffer);
        gzipOutputStream.close();

        return new MockResponse.Builder()
                .code(HttpURLConnection.HTTP_OK)
                .addHeader("Content-Type", MIME_PLAIN)
                .addHeader("Content-Encoding", "gzip")
                .body(new Buffer().write(compressed.toByteArray()))
                .build();
    }

    private MockResponse getRedirectResponse(int times) {
        if (times > 0) {
            return newResponse(HttpURLConnection.HTTP_MOVED_PERM, MIME_HTML, "This resource has been moved permanently")
                    .newBuilder().addHeader("Location", "/redirect/" + times).build();
        } else if (times == 0) {
            return getOKResponse();
        } else {
            return getInternalError();
        }
    }

    private MockResponse getUnauthorizedResponse() {
        return newResponse(HttpURLConnection.HTTP_UNAUTHORIZED, MIME_HTML, "")
                .newBuilder().addHeader("WWW-Authenticate", "Basic realm=\"Test Realm\"").build();
    }

    private MockResponse getOKResponse() {
        return newResponse(HttpURLConnection.HTTP_OK, MIME_HTML, "");
    }

    private MockResponse getInternalError() {
        return newResponse(HttpURLConnection.HTTP_INTERNAL_ERROR, MIME_HTML,
                "The server encountered an internal error");
    }

    private MockResponse getRangeNotSatisfiable() {
        return newResponse(416, MIME_PLAIN, "");
    }

    private MockResponse get404Error() {
        return newResponse(HttpURLConnection.HTTP_NOT_FOUND, MIME_HTML,
                "The requested URL was not found on this server");
    }

    private static MockResponse newResponse(int code, String mimeType, String body) {
        return new MockResponse.Builder().code(code).addHeader("Content-Type", mimeType).body(body).build();
    }
}
