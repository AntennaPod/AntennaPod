package de.danoeh.antennapod.net.sync.serviceinterface;

import java.util.ArrayList;
import java.util.List;

public class SyncProviderStub implements SyncProvider {
    @Override
    public void login() {
    }

    @Override
    public SubscriptionChanges getSubscriptionChanges(long lastSync) {
        return new SubscriptionChanges(new ArrayList<>(), new ArrayList<>(), lastSync);
    }

    @Override
    public UploadChangesResponse uploadSubscriptionChanges(List<String> addedFeeds, List<String> removedFeeds) {
        return new UploadChangesResponse(0) { };
    }

    @Override
    public EpisodeActionChanges getEpisodeActionChanges(long lastSync) {
        return new EpisodeActionChanges(new ArrayList<>(), lastSync);
    }

    @Override
    public UploadChangesResponse uploadEpisodeActions(List<EpisodeAction> queuedEpisodeActions) {
        return new UploadChangesResponse(0) { };
    }

    @Override
    public void logout() {
    }
}
