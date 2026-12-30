package de.danoeh.antennapod.playback.service.internal;

import android.media.audiofx.LoudnessEnhancer;
import android.util.Log;
import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.media3.common.C;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import de.danoeh.antennapod.model.feed.VolumeAdaptionSetting;

@OptIn(markerClass = UnstableApi.class)
public class VolumeController {
    private static final String TAG = "VolumeController";

    private final ExoPlayer exoPlayer;
    private final Player player;
    @Nullable
    private LoudnessEnhancer loudnessEnhancer = null;
    private float adaptionFactor = 1.0f;
    private float baseVolume = 1.0f;

    public VolumeController(ExoPlayer exoPlayer, Player player) {
        this.exoPlayer = exoPlayer;
        this.player = player;
        exoPlayer.addListener(new Player.Listener() {
            @Override
            public void onAudioSessionIdChanged(int audioSessionId) {
                release();
                updateBoost();
            }
        });
    }

    public void setAdaptionFactor(float adaptionFactor) {
        this.adaptionFactor = adaptionFactor;
        apply(1.0f);
    }

    public void apply(float baseVolume) {
        this.baseVolume = baseVolume;
        player.setVolume(Math.min(1.0f, baseVolume * adaptionFactor));
        updateBoost();
    }

    private void updateBoost() {
        float volume = baseVolume * adaptionFactor;
        if (volume <= 1) {
            release();
            return;
        }
        int audioSessionId = exoPlayer.getAudioSessionId();
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || !VolumeAdaptionSetting.isBoostSupported()) {
            return;
        }
        try {
            if (loudnessEnhancer == null) {
                loudnessEnhancer = new LoudnessEnhancer(audioSessionId);
            }
            loudnessEnhancer.setTargetGain((int) (1000 * (volume - 1)));
            loudnessEnhancer.setEnabled(true);
        } catch (Exception e) {
            Log.e(TAG, "Unable to boost volume", e);
            release();
        }
    }

    public void release() {
        if (loudnessEnhancer != null) {
            loudnessEnhancer.release();
            loudnessEnhancer = null;
        }
    }
}
