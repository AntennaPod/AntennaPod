package de.danoeh.antennapod.net.sync.gpoddernet;

import org.junit.Test;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertificateException;
import java.util.concurrent.atomic.AtomicInteger;
import javax.net.ssl.SSLHandshakeException;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.BufferedSink;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;

public class GpodnetTlsFallbackTest {
    private static final String HANDSHAKE_FAILURE = "SSLV3_ALERT_HANDSHAKE_FAILURE";
    private static final Request REQUEST = new Request.Builder().url("https://example.com/").build();

    @Test
    public void retriesNegotiationFailureWithFallback() throws IOException {
        AtomicInteger retries = new AtomicInteger();
        SSLHandshakeException failure = new SSLHandshakeException(HANDSHAKE_FAILURE);
        OkHttpClient initial = failingClient(failure);
        OkHttpClient fallback = successfulClient(retries);

        try (Response response = GpodnetTlsFallback.execute(initial, REQUEST, () -> fallback)) {
            assertEquals(200, response.code());
        }
        assertEquals(1, retries.get());
    }

    @Test
    public void doesNotRetryCertificateOrUnrecognizedFailures() {
        SSLHandshakeException certificateFailure = new SSLHandshakeException(HANDSHAKE_FAILURE);
        certificateFailure.initCause(new CertificateException("Untrusted certificate"));
        SSLHandshakeException otherFailure = new SSLHandshakeException("certificate_verify_failed");
        AtomicInteger retries = new AtomicInteger();

        for (SSLHandshakeException failure : new SSLHandshakeException[] {certificateFailure, otherFailure}) {
            IOException thrown = assertThrows(IOException.class, () -> GpodnetTlsFallback.execute(
                    failingClient(failure), REQUEST, () -> successfulClient(retries)));
            assertSame(failure, thrown);
        }
        assertEquals(0, retries.get());
    }

    @Test
    public void preservesFailureWhenBundledProviderIsUnavailable() {
        SSLHandshakeException failure = new SSLHandshakeException(HANDSHAKE_FAILURE);

        IOException thrown = assertThrows(IOException.class, () -> GpodnetTlsFallback.execute(
                failingClient(failure), REQUEST, () -> null));
        assertSame(failure, thrown);
    }

    @Test
    public void doesNotRetryOneShotBody() {
        RequestBody body = new RequestBody() {
            @Override
            public MediaType contentType() {
                return null;
            }

            @Override
            public void writeTo(BufferedSink sink) {
            }

            @Override
            public boolean isOneShot() {
                return true;
            }
        };
        Request request = REQUEST.newBuilder().post(body).build();
        SSLHandshakeException failure = new SSLHandshakeException(HANDSHAKE_FAILURE);
        AtomicInteger retries = new AtomicInteger();

        IOException thrown = assertThrows(IOException.class, () -> GpodnetTlsFallback.execute(
                failingClient(failure), request, () -> successfulClient(retries)));
        assertSame(failure, thrown);
        assertEquals(0, retries.get());
    }

    @Test
    public void doesNotRetryAfterNetworkRequest() throws Exception {
        SSLHandshakeException failure = new SSLHandshakeException(HANDSHAKE_FAILURE);
        AtomicInteger retries = new AtomicInteger();
        try (ServerSocket server = new ServerSocket(0)) {
            server.setSoTimeout(5000);
            Thread responder = new Thread(() -> {
                try (Socket socket = server.accept()) {
                    socket.getOutputStream().write(
                            "HTTP/1.1 200 OK\r\nContent-Length: 0\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                } catch (IOException e) {
                    throw new AssertionError(e);
                }
            });
            responder.start();
            Request request = new Request.Builder().url("http://127.0.0.1:" + server.getLocalPort()).build();
            OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
                Response response = chain.proceed(chain.request());
                response.close();
                throw failure;
            }).build();

            IOException thrown = assertThrows(IOException.class, () -> GpodnetTlsFallback.execute(
                    client, request, () -> successfulClient(retries)));
            responder.join(5000);
            assertSame(failure, thrown);
            assertEquals(0, retries.get());
        }
    }

    @Test
    public void retainsOriginalFailureIfFallbackFails() {
        SSLHandshakeException original = new SSLHandshakeException(HANDSHAKE_FAILURE);
        SSLHandshakeException fallback = new SSLHandshakeException("fallback failed");

        IOException thrown = assertThrows(IOException.class, () -> GpodnetTlsFallback.execute(
                failingClient(original), REQUEST, () -> failingClient(fallback)));
        assertSame(fallback, thrown);
        assertSame(original, thrown.getSuppressed()[0]);
    }

    private static OkHttpClient failingClient(SSLHandshakeException failure) {
        return new OkHttpClient.Builder().addInterceptor(chain -> {
            throw failure;
        }).build();
    }

    private static OkHttpClient successfulClient(AtomicInteger retries) {
        return new OkHttpClient.Builder().addInterceptor(chain -> {
            retries.incrementAndGet();
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").body(ResponseBody.create(new byte[0], null)).build();
        }).build();
    }
}
