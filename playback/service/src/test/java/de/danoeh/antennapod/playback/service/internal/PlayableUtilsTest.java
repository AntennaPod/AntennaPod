package de.danoeh.antennapod.playback.service.internal;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.preference.PreferenceManager;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.model.feed.FeedPreferences;
import de.danoeh.antennapod.model.feed.VolumeAdaptionSetting;
import de.danoeh.antennapod.net.download.serviceinterface.AutoDownloadManager;
import de.danoeh.antennapod.net.download.serviceinterface.AutoDownloadManagerStub;
import de.danoeh.antennapod.net.sync.serviceinterface.SynchronizationQueue;
import de.danoeh.antennapod.net.sync.serviceinterface.SynchronizationQueueStub;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.database.PodDBAdapter;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.concurrent.Future;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class PlayableUtilsTest {
    private Context context;
    private SharedPreferences prefs;
    private FeedMedia media;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        UserPreferences.init(context);
        PlaybackPreferences.init(context);
        PodDBAdapter.init(context);
        PodDBAdapter.deleteDatabase();
        SynchronizationQueue.setInstance(new SynchronizationQueueStub());
        AutoDownloadManager.setInstance(new AutoDownloadManagerStub());

        Feed feed = new Feed("http://example.com/feed", null, "Feed");
        feed.setPreferences(new FeedPreferences(0, FeedPreferences.AutoDownloadSetting.DISABLED,
                FeedPreferences.AutoDeleteAction.GLOBAL, VolumeAdaptionSetting.OFF,
                FeedPreferences.NewEpisodesAction.NOTHING, null, null));
        FeedItem item = new FeedItem(0, "Episode", "id", "link", new Date(), FeedItem.UNPLAYED, feed);
        item.setMedia(new FeedMedia(0, item, 600000, 300000, 1, "audio/mpeg",
                "/episode.mp3", "http://example.com/episode", 1, null, 0, 0));
        feed.setItems(Collections.singletonList(item));
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.setCompleteFeed(feed);
        adapter.setQueue(feed.getItems());
        adapter.close();
        media = DBReader.getFeedMedia(item.getMedia().getId());
    }

    @After
    public void tearDown() {
        DBWriter.tearDownTests();
        PodDBAdapter.tearDownTests();
    }

    @Test
    public void testEnded() {
        PlayableUtils.updateDatabaseAfterPlayback(context, media, /* startPosition */ 0,
                /* ended */ true, /* skipped */ false, /* wasPlayed */ false);
        DBWriter.tearDownTests();

        FeedMedia mediaFromDb = DBReader.getFeedMedia(media.getId());
        assertTrue(mediaFromDb.getItem().isPlayed());
        assertEquals(0, mediaFromDb.getPosition());
        assertNotNull(mediaFromDb.getLastPlayedTimeHistory());
        assertTrue(DBReader.getQueue().isEmpty());
        assertTrue(mediaFromDb.localFileAvailable());
    }

    @Test
    public void testSwitchedToOtherEpisode() {
        PlayableUtils.updateDatabaseAfterPlayback(context, media, /* startPosition */ 0,
                /* ended */ false, /* skipped */ false, /* wasPlayed */ true);
        DBWriter.tearDownTests();

        FeedMedia mediaFromDb = DBReader.getFeedMedia(media.getId());
        assertFalse(mediaFromDb.getItem().isPlayed());
        assertEquals(300000, mediaFromDb.getPosition());
        assertNotNull(mediaFromDb.getLastPlayedTimeHistory());
        assertEquals(1, DBReader.getQueue().size());
    }

    @Test
    public void testSwitchedToOtherEpisodeWhenAlmostEnded() {
        media.setPosition(599000);
        PlayableUtils.updateDatabaseAfterPlayback(context, media, /* startPosition */ 0,
                /* ended */ false, /* skipped */ false, /* wasPlayed */ true);
        DBWriter.tearDownTests();

        FeedMedia mediaFromDb = DBReader.getFeedMedia(media.getId());
        assertTrue(mediaFromDb.getItem().isPlayed());
        assertEquals(0, mediaFromDb.getPosition());
        assertTrue(DBReader.getQueue().isEmpty());
    }

    @Test
    public void refillsAfterAutoDeleteWhenAlmostEnded() {
        prefs.edit().putBoolean(UserPreferences.PREF_AUTO_DELETE, true).commit();
        media.setPosition(599000);
        List<Boolean> filesAtRefill = new ArrayList<>();
        AutoDownloadManager.setInstance(new AutoDownloadManagerStub() {
            @Override
            public Future<?> autodownloadUndownloadedItems(Context context) {
                filesAtRefill.add(DBReader.getFeedMedia(media.getId()).localFileAvailable());
                return super.autodownloadUndownloadedItems(context);
            }
        });

        PlayableUtils.updateDatabaseAfterPlayback(context, media, 0, false, false, true);
        DBWriter.tearDownTests();

        assertEquals(List.of(false), filesAtRefill);
        assertTrue(DBReader.getQueue().isEmpty());
    }

    @Test
    public void testAutoDeleteFeedSetting() {
        FeedPreferences feedPreferences = DBReader.getFeedMedia(media.getId()).getItem().getFeed().getPreferences();

        prefs.edit().putBoolean(UserPreferences.PREF_AUTO_DELETE, true).commit();
        feedPreferences.setAutoDeleteAction(FeedPreferences.AutoDeleteAction.NEVER);
        DBWriter.setFeedPreferences(feedPreferences);
        DBWriter.tearDownTests();
        PlayableUtils.updateDatabaseAfterPlayback(context, media, /* startPosition */ 0,
                /* ended */ true, /* skipped */ false, /* wasPlayed */ true);
        DBWriter.tearDownTests();
        assertTrue(DBReader.getFeedMedia(media.getId()).localFileAvailable());

        prefs.edit().putBoolean(UserPreferences.PREF_AUTO_DELETE, false).commit();
        feedPreferences.setAutoDeleteAction(FeedPreferences.AutoDeleteAction.ALWAYS);
        DBWriter.setFeedPreferences(feedPreferences);
        DBWriter.tearDownTests();
        PlayableUtils.updateDatabaseAfterPlayback(context, media, /* startPosition */ 0,
                /* ended */ true, /* skipped */ false, /* wasPlayed */ true);
        DBWriter.tearDownTests();
        assertFalse(DBReader.getFeedMedia(media.getId()).localFileAvailable());
    }

    @Test
    public void testAutoDeleteFavorite() {
        media.getItem().addTag(FeedItem.TAG_FAVORITE);
        prefs.edit().putBoolean(UserPreferences.PREF_AUTO_DELETE, true).commit();

        prefs.edit().putBoolean(UserPreferences.PREF_FAVORITE_KEEPS_EPISODE, true).commit();
        PlayableUtils.updateDatabaseAfterPlayback(context, media, /* startPosition */ 0,
                /* ended */ true, /* skipped */ false, /* wasPlayed */ true);
        DBWriter.tearDownTests();
        assertTrue(DBReader.getFeedMedia(media.getId()).localFileAvailable());

        prefs.edit().putBoolean(UserPreferences.PREF_FAVORITE_KEEPS_EPISODE, false).commit();
        PlayableUtils.updateDatabaseAfterPlayback(context, media, /* startPosition */ 0,
                /* ended */ true, /* skipped */ false, /* wasPlayed */ true);
        DBWriter.tearDownTests();
        assertFalse(DBReader.getFeedMedia(media.getId()).localFileAvailable());
    }

    @Test
    public void testAutoDeleteLocalFeed() {
        media.getItem().getFeed().setDownloadUrl(Feed.PREFIX_LOCAL_FOLDER);
        prefs.edit().putBoolean(UserPreferences.PREF_AUTO_DELETE, true).commit();

        prefs.edit().putBoolean(UserPreferences.PREF_AUTO_DELETE_LOCAL, false).commit();
        PlayableUtils.updateDatabaseAfterPlayback(context, media, /* startPosition */ 0,
                /* ended */ true, /* skipped */ false, /* wasPlayed */ true);
        DBWriter.tearDownTests();
        assertTrue(DBReader.getFeedMedia(media.getId()).localFileAvailable());

        prefs.edit().putBoolean(UserPreferences.PREF_AUTO_DELETE_LOCAL, true).commit();
        PlayableUtils.updateDatabaseAfterPlayback(context, media, /* startPosition */ 0,
                /* ended */ true, /* skipped */ false, /* wasPlayed */ true);
        DBWriter.tearDownTests();
        assertFalse(DBReader.getFeedMedia(media.getId()).localFileAvailable());
    }
}
