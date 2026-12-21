package de.danoeh.antennapod.net.ssl;

import android.content.Context;
import org.conscrypt.Conscrypt;

import java.security.Security;

public class SslProviderInstaller {
    public static void install(Context context) {
        // Bundled Conscrypt provides X25519MLKEM768 and must take priority over the OS provider.
        Security.insertProviderAt(Conscrypt.newProvider(), 1);
    }
}
