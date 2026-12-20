package de.danoeh.antennapod.net.sync.serviceinterface;

public enum SyncProviderType {
    GPODDER_NET("GPODDER_NET"),
    NEXTCLOUD_GPODDER("NEXTCLOUD_GPODDER");

    public static SyncProviderType fromIdentifier(String provider) {
        for (SyncProviderType providerType : SyncProviderType.values()) {
            if (providerType.getIdentifier().equals(provider)) {
                return providerType;
            }
        }
        return null;
    }

    private final String identifier;

    SyncProviderType(String identifier) {
        this.identifier = identifier;
    }

    public String getIdentifier() {
        return identifier;
    }
}
