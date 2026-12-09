package de.danoeh.antennapod.playback.service.internal;

import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class ExoPlayerUtilsTest {
    @Test
    public void buildAudioAttributesPauseForFocusLoss() {
        AudioAttributes attributes = ExoPlayerUtils.buildAudioAttributes(true);
        assertEquals(C.USAGE_MEDIA, attributes.usage);
        assertEquals(C.AUDIO_CONTENT_TYPE_SPEECH, attributes.contentType);
    }

    @Test
    public void buildAudioAttributesDuckOnFocusLoss() {
        AudioAttributes attributes = ExoPlayerUtils.buildAudioAttributes(false);
        assertEquals(C.USAGE_MEDIA, attributes.usage);
        assertEquals(C.AUDIO_CONTENT_TYPE_MUSIC, attributes.contentType);
    }
}
