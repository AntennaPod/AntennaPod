package de.danoeh.antennapod.net.ssl;

import android.content.Context;
import org.conscrypt.Conscrypt;

import java.security.Provider;
import java.security.Security;

public class SslProviderInstaller {
    public static void install(Context context) {
        Security.addProvider(Conscrypt.newProvider());
    }

    public static Provider getBundledProvider() {
        return Security.getProvider("Conscrypt");
    }
}
