package de.danoeh.antennapod.net.ssl;

import okhttp3.ConnectionSpec;
import okhttp3.OkHttpClient;

import javax.net.ssl.X509TrustManager;
import java.security.Provider;
import java.util.Arrays;

public class SslClientSetup {
    public static void installCertificates(OkHttpClient.Builder builder) {
        X509TrustManager trustManager = BackportTrustManager.create();
        builder.sslSocketFactory(new AntennaPodSslSocketFactory(trustManager), trustManager);
        builder.connectionSpecs(Arrays.asList(ConnectionSpec.MODERN_TLS, ConnectionSpec.CLEARTEXT));
    }

    public static OkHttpClient createBundledProviderClient(OkHttpClient client) {
        Provider provider = SslProviderInstaller.getBundledProvider();
        X509TrustManager trustManager = client.x509TrustManager();
        if (provider == null || trustManager == null) {
            return null;
        }
        return client.newBuilder()
                .sslSocketFactory(new AntennaPodSslSocketFactory(trustManager, provider), trustManager)
                .build();
    }
}
