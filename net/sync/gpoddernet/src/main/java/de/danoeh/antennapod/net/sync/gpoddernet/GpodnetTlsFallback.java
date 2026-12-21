package de.danoeh.antennapod.net.sync.gpoddernet;

import java.io.IOException;
import java.security.cert.CertPathValidatorException;
import java.security.cert.CertificateException;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLPeerUnverifiedException;
import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

final class GpodnetTlsFallback {
    private static final Logger LOG = Logger.getLogger(GpodnetTlsFallback.class.getName());

    interface FallbackClient {
        OkHttpClient create();
    }

    private GpodnetTlsFallback() {
    }

    static Response execute(OkHttpClient client, Request request, FallbackClient fallbackClient) throws IOException {
        AtomicBoolean requestSent = new AtomicBoolean();
        OkHttpClient trackedClient = client.newBuilder().addNetworkInterceptor(chain -> {
            requestSent.set(true);
            return chain.proceed(chain.request());
        }).build();
        Call call = trackedClient.newCall(request);
        try {
            return call.execute();
        } catch (SSLHandshakeException e) {
            if (requestSent.get() || call.isCanceled() || Thread.currentThread().isInterrupted()
                    || (request.body() != null && (request.body().isOneShot() || request.body().isDuplex()))
                    || !isNegotiationFailure(e)) {
                throw e;
            }
            OkHttpClient fallback = fallbackClient.create();
            if (fallback == null) {
                throw e;
            }
            LOG.warning("gPodder TLS negotiation failed; retrying with bundled Conscrypt");
            try {
                return fallback.newCall(request).execute();
            } catch (IOException fallbackError) {
                fallbackError.addSuppressed(e);
                throw fallbackError;
            }
        }
    }

    private static boolean isNegotiationFailure(SSLHandshakeException exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof CertificateException || cause instanceof CertPathValidatorException
                    || cause instanceof SSLPeerUnverifiedException) {
                return false;
            }
        }
        String message = exception.getMessage();
        if (message == null) {
            return false;
        }
        String normalized = message.toLowerCase(Locale.ROOT);
        return normalized.contains("sslv3_alert_handshake_failure")
                || normalized.contains("tlsv1_alert_protocol_version")
                || normalized.contains("received fatal alert: handshake_failure")
                || normalized.contains("received fatal alert: protocol_version");
    }
}
