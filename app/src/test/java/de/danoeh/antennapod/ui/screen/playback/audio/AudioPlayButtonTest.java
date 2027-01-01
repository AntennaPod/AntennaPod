package de.danoeh.antennapod.ui.screen.playback.audio;

import android.content.Context;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import androidx.test.core.app.ApplicationProvider;
import de.danoeh.antennapod.R;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class AudioPlayButtonTest {
    @Test
    public void actionLabelFollowsPlaybackEvenWhenThePlayerIsHidden() {
        Context context = new ContextThemeWrapper(ApplicationProvider.getApplicationContext(),
                R.style.Theme_AntennaPod_Light_NoTitle);
        View player = LayoutInflater.from(context).inflate(
                R.layout.audioplayer_fragment, new FrameLayout(context), false);
        AudioPlayButton button = player.findViewById(R.id.butPlay);
        assertEquals(context.getString(R.string.play_label), button.getContentDescription());

        button.setPlaying(true);
        button.setPlaying(true);
        assertTrue(button.isActivated());
        assertEquals(context.getString(R.string.pause_label), button.getContentDescription());

        button.setPlaying(false);
        assertFalse(button.isActivated());
        assertEquals(context.getString(R.string.play_label), button.getContentDescription());
    }
}
