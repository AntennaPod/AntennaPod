package de.danoeh.antennapod.playback.service.internal;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.media3.common.ForwardingPlayer;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import de.danoeh.antennapod.event.playback.PlaybackPositionEvent;
import de.danoeh.antennapod.event.playback.SpeedChangedEvent;
import de.danoeh.antennapod.model.feed.Chapter;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import org.greenrobot.eventbus.EventBus;

import java.util.List;

@OptIn(markerClass = UnstableApi.class)
public class AntennaPodForwardingPlayer extends ForwardingPlayer {
    public AntennaPodForwardingPlayer(Player player) {
        super(player);
    }

    @Override
    @NonNull
    public Player.Commands getAvailableCommands() {
        return super.getAvailableCommands()
                .buildUpon()
                .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_TO_NEXT)
                .remove(Player.COMMAND_SET_REPEAT_MODE)
                .remove(Player.COMMAND_SET_SHUFFLE_MODE)
                .build();
    }

    @Override
    public void setRepeatMode(int repeatMode) {
        // Ignored, some car stereos set this via Bluetooth, which would make episodes loop forever
    }

    @Override
    public void setShuffleModeEnabled(boolean shuffleModeEnabled) {
        // Ignored, some car stereos set this via Bluetooth
    }

    @Override
    public void setPlaybackSpeed(float speed) {
        super.setPlaybackSpeed(speed);
        PlaybackPreferences.setCurrentlyPlayingTemporaryPlaybackSpeed(speed);
        EventBus.getDefault().post(new SpeedChangedEvent(speed));
    }

    public void setNextPlaybackSpeed() {
        List<Float> speeds = UserPreferences.getPlaybackSpeedArray();
        if (speeds.size() <= 1) {
            return;
        }
        // -1 if not found, so the first speed is next
        int position = speeds.indexOf(getPlaybackParameters().speed);
        setPlaybackSpeed(speeds.get((position + 1) % speeds.size()));
    }

    public boolean seekToNextChapter(@Nullable List<Chapter> chapters) {
        int nextChapter = Chapter.getAfterPosition(chapters, (int) getCurrentPosition()) + 1;
        if (chapters == null || nextChapter >= chapters.size()) {
            return false;
        }
        seekTo(chapters.get(nextChapter).getStart());
        return true;
    }

    @Override
    public void seekBack() {
        seekTo(Math.max(0, getCurrentPosition() - UserPreferences.getRewindSecs() * 1000L));
    }

    @Override
    public void seekTo(long positionMs) {
        super.seekTo(positionMs);
        EventBus.getDefault().post(new PlaybackPositionEvent((int) positionMs, (int) getDuration()));
    }
}
