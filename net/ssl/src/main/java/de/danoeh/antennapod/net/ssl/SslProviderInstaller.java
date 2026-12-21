package de.danoeh.antennapod.net.ssl;

import android.content.Context;
import org.conscrypt.Conscrypt;

import java.security.Security;

public class SslProviderInstaller {
    public static void install(Context context) {
        // Use the bundled provider before the platform provider for both app variants.
        Security.insertProviderAt(Conscrypt.newProvider(), 1);
    }
}
