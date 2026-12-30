package de.danoeh.antennapod.playback.service.internal;

import android.content.Context;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import de.danoeh.antennapod.model.feed.Chapter;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@RunWith(RobolectricTestRunner.class)
public class AntennaPodForwardingPlayerTest {
    private Player wrappedPlayer;
    private AntennaPodForwardingPlayer player;

    @Before
    public void setUp() {
        Context context = RuntimeEnvironment.getApplication();
        UserPreferences.init(context);
        PlaybackPreferences.init(context);
        wrappedPlayer = mock(Player.class);
        player = new AntennaPodForwardingPlayer(wrappedPlayer);
    }

    @Test
    public void testSetNextPlaybackSpeed() {
        UserPreferences.setPlaybackSpeedArray(Arrays.asList(1.0f, 1.5f, 2.0f));

        when(wrappedPlayer.getPlaybackParameters()).thenReturn(new PlaybackParameters(1.0f));
        player.setNextPlaybackSpeed();
        verify(wrappedPlayer).setPlaybackSpeed(1.5f);

        when(wrappedPlayer.getPlaybackParameters()).thenReturn(new PlaybackParameters(2.0f));
        player.setNextPlaybackSpeed();
        verify(wrappedPlayer).setPlaybackSpeed(1.0f);
    }

    @Test
    public void testSeekToNextChapter() {
        List<Chapter> chapters = Arrays.asList(new Chapter(0, "First", null, null),
                new Chapter(200000, "Second", null, null));

        when(wrappedPlayer.getCurrentPosition()).thenReturn(100000L);
        assertTrue(player.seekToNextChapter(chapters));
        verify(wrappedPlayer).seekTo(200000);

        when(wrappedPlayer.getCurrentPosition()).thenReturn(300000L);
        assertFalse(player.seekToNextChapter(chapters));
        assertFalse(player.seekToNextChapter(null));
    }
}
