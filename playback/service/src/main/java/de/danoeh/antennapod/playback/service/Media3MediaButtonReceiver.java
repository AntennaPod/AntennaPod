package de.danoeh.antennapod.playback.service;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.KeyEvent;
import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.session.MediaButtonReceiver;
import androidx.media3.session.MediaController;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.common.util.concurrent.MoreExecutors;
import de.danoeh.antennapod.event.playback.PlaybackPositionEvent;
import de.danoeh.antennapod.playback.base.PlayerStatus;
import de.danoeh.antennapod.playback.service.internal.MediaLibrarySessionCallback;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import de.danoeh.antennapod.ui.appstartintent.MediaButtonStarter;
import de.danoeh.antennapod.ui.episodes.PlaybackSpeedUtils;
import de.danoeh.antennapod.ui.widget.WidgetUpdater;
import io.reactivex.rxjava3.core.Maybe;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import org.greenrobot.eventbus.EventBus;

@OptIn(markerClass = UnstableApi.class)
public class Media3MediaButtonReceiver extends MediaButtonReceiver {
    private static final String TAG = "Media3MediaButtonRecv";

    @Override
    public void onReceive(Context context, @Nullable Intent intent) {
        KeyEvent keyEvent = intent != null ? intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT) : null;
        if (keyEvent == null || !Intent.ACTION_MEDIA_BUTTON.equals(intent.getAction())
                || keyEvent.getAction() != KeyEvent.ACTION_DOWN || keyEvent.getRepeatCount() != 0) {
            super.onReceive(context, intent);
            return;
        }
        Log.d(TAG, "onReceive: " + KeyEvent.keyCodeToString(keyEvent.getKeyCode())
                + ", isPlaying=" + PlaybackServiceInterface.isPlaying);

        if (MediaButtonStarter.MEDIA_BUTTON_SOURCE_WIDGET.equals(
                intent.getStringExtra(MediaButtonStarter.EXTRA_MEDIA_BUTTON_SOURCE))) {
            if (keyEvent.getKeyCode() == KeyEvent.KEYCODE_MEDIA_NEXT) {
                skipFromWidget(context);
            } else {
                seekFromWidget(context, keyEvent.getKeyCode() == KeyEvent.KEYCODE_MEDIA_REWIND);
            }
            return;
        }

        if (PlaybackServiceInterface.isPlaying) {
            Intent serviceIntent = new Intent(intent);
            serviceIntent.setComponent(new ComponentName(context, Media3PlaybackService.class));
            try {
                context.startService(serviceIntent);
            } catch (IllegalStateException e) {
                Log.e(TAG, "Unable to start service", e);
            }
            return;
        }

        if (!isPlayKey(keyEvent.getKeyCode())
                || PlaybackPreferences.getCurrentlyPlayingFeedMediaId() != PlaybackPreferences.NO_MEDIA_PLAYING) {
            super.onReceive(context, intent);
            return;
        }

        PendingResult pendingResult = goAsync();
        Single.fromCallable(() -> DBReader.getPausedQueue(1))
                .subscribeOn(Schedulers.io())
                .doFinally(pendingResult::finish)
                .subscribe(resumable -> {
                    Log.d(TAG, "Resumable: " + resumable.size());
                    if (!resumable.isEmpty()) {
                        handleIntentAndMaybeStartTheService(context, intent);
                    }
                }, error -> Log.e(TAG, "Unable to load media for resumption", error));
    }

    private void skipFromWidget(Context context) {
        PendingResult pendingResult = goAsync();
        finishOnFailure(PlaybackController.bindToMedia3Service(context.getApplicationContext(), controller ->
                controller.sendCustomCommand(MediaLibrarySessionCallback.SESSION_COMMAND_SKIP_EPISODE, Bundle.EMPTY)
                        .addListener(pendingResult::finish, MoreExecutors.directExecutor())), pendingResult);
    }

    private void seekFromWidget(Context context, boolean rewind) {
        PendingResult pendingResult = goAsync();
        finishOnFailure(PlaybackController.bindToMedia3Service(context.getApplicationContext(), controller -> {
            if (controller.getCurrentMediaItem() == null) {
                seekWithoutPlaybackService(context, rewind, pendingResult);
                return;
            }
            if (rewind) {
                controller.seekBack();
            } else {
                controller.seekForward();
            }
            pendingResult.finish();
        }), pendingResult);
    }

    private static void finishOnFailure(ListenableFuture<MediaController> controllerFuture,
                                        PendingResult pendingResult) {
        Futures.catching(controllerFuture, Throwable.class, error -> {
            pendingResult.finish();
            return null;
        }, MoreExecutors.directExecutor());
    }

    private void seekWithoutPlaybackService(Context context, boolean rewind, PendingResult pendingResult) {
        Maybe.fromCallable(() -> DBReader.getFeedMedia(PlaybackPreferences.getCurrentlyPlayingFeedMediaId()))
                .subscribeOn(Schedulers.io())
                .doFinally(pendingResult::finish)
                .subscribe(media -> {
                    media.setPosition(rewind
                            ? Math.max(0, media.getPosition() - UserPreferences.getRewindSecs() * 1000)
                            : Math.max(media.getPosition(), Math.min(media.getDuration(),
                                    media.getPosition() + UserPreferences.getFastForwardSecs() * 1000)));
                    DBWriter.setFeedMediaPlaybackInformation(media).get();
                    EventBus.getDefault().post(new PlaybackPositionEvent(media.getPosition(), media.getDuration()));
                    WidgetUpdater.updateWidget(context, new WidgetUpdater.WidgetState(media, PlayerStatus.PAUSED,
                            media.getPosition(), media.getDuration(),
                            PlaybackSpeedUtils.getCurrentPlaybackSpeed(media)));
                }, error -> Log.e(TAG, "Unable to seek without playback service", error));
    }

    private static boolean isPlayKey(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_MEDIA_PLAY
                || keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                || keyCode == KeyEvent.KEYCODE_HEADSETHOOK;
    }
}
