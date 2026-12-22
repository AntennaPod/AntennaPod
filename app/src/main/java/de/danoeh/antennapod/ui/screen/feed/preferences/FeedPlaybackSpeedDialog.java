package de.danoeh.antennapod.ui.screen.feed.preferences;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.databinding.PlaybackSpeedFeedSettingDialogBinding;
import de.danoeh.antennapod.event.MessageEvent;
import de.danoeh.antennapod.event.settings.SpeedPresetChangedEvent;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedPreferences;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.schedulers.Schedulers;
import org.greenrobot.eventbus.EventBus;

import java.util.Locale;

public class FeedPlaybackSpeedDialog extends BottomSheetDialogFragment {
    public static final String TAG = "FeedPlaybackSpeedDialog";
    private static final String ARG_FEED_IDS = "feedIds";
    private static final String ARG_SPEED = "speed";
    private static final String ARG_SKIP_SILENCE = "skipSilence";

    private PlaybackSpeedFeedSettingDialogBinding viewBinding;

    public static FeedPlaybackSpeedDialog newInstance(long[] feedIds, float speed,
                                                      FeedPreferences.SkipSilence skipSilence) {
        Bundle args = new Bundle();
        args.putLongArray(ARG_FEED_IDS, feedIds);
        args.putFloat(ARG_SPEED, speed);
        args.putInt(ARG_SKIP_SILENCE, skipSilence.code);
        FeedPlaybackSpeedDialog dialog = new FeedPlaybackSpeedDialog();
        dialog.setArguments(args);
        return dialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        viewBinding = PlaybackSpeedFeedSettingDialogBinding.inflate(inflater, container, false);
        viewBinding.seekBar.setProgressChangedListener(this::updateSpeedLabel);
        viewBinding.useGlobalCheckbox.setOnCheckedChangeListener((buttonView, isChecked) -> {
            viewBinding.seekBar.setEnabled(!isChecked);
            viewBinding.seekBar.setAlpha(isChecked ? 0.4f : 1f);
            viewBinding.currentSpeedLabel.setAlpha(isChecked ? 0.4f : 1f);

            viewBinding.skipSilenceFeed.setEnabled(!isChecked);
            viewBinding.skipSilenceFeed.setAlpha(isChecked ? 0.4f : 1f);
        });
        float speed = requireArguments().getFloat(ARG_SPEED);
        boolean isGlobal = speed == FeedPreferences.SPEED_USE_GLOBAL;
        viewBinding.useGlobalCheckbox.setChecked(isGlobal);
        viewBinding.seekBar.updateSpeed(isGlobal ? 1 : speed);
        FeedPreferences.SkipSilence skipSilence =
                FeedPreferences.SkipSilence.fromCode(requireArguments().getInt(ARG_SKIP_SILENCE));
        viewBinding.skipSilenceFeed.setChecked(!isGlobal && skipSilence == FeedPreferences.SkipSilence.AGGRESSIVE);
        viewBinding.cancelButton.setOnClickListener(v -> dismiss());
        viewBinding.confirmButton.setOnClickListener(v -> {
            save();
            dismiss();
        });
        return viewBinding.getRoot();
    }

    @Override
    public void onViewStateRestored(@Nullable Bundle savedInstanceState) {
        super.onViewStateRestored(savedInstanceState);
        updateSpeedLabel(viewBinding.seekBar.getCurrentSpeed());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        viewBinding = null;
    }

    private void updateSpeedLabel(float speed) {
        viewBinding.currentSpeedLabel.setText(String.format(Locale.getDefault(), "%.2fx", speed));
    }

    private void save() {
        boolean useGlobal = viewBinding.useGlobalCheckbox.isChecked();
        float newSpeed = useGlobal ? FeedPreferences.SPEED_USE_GLOBAL : viewBinding.seekBar.getCurrentSpeed();
        FeedPreferences.SkipSilence newSkipSilence;
        if (useGlobal) {
            newSkipSilence = FeedPreferences.SkipSilence.GLOBAL;
        } else if (viewBinding.skipSilenceFeed.isChecked()) {
            newSkipSilence = FeedPreferences.SkipSilence.AGGRESSIVE;
        } else {
            newSkipSilence = FeedPreferences.SkipSilence.OFF;
        }
        long[] feedIds = requireArguments().getLongArray(ARG_FEED_IDS);
        String message = feedIds.length > 1 ? getResources().getQuantityString(
                R.plurals.updated_feeds_batch_label, feedIds.length, feedIds.length) : null;
        Completable.fromAction(() -> {
            for (long feedId : feedIds) {
                Feed feed = DBReader.getFeed(feedId, false, 0, 0);
                if (feed == null) {
                    continue;
                }
                FeedPreferences preferences = feed.getPreferences();
                preferences.setFeedPlaybackSpeed(newSpeed);
                preferences.setFeedSkipSilence(newSkipSilence);
                DBWriter.setFeedPreferences(preferences).get();
            }
        })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(() -> {
                    for (long feedId : feedIds) {
                        EventBus.getDefault().post(new SpeedPresetChangedEvent(newSpeed, feedId, newSkipSilence));
                    }
                    if (message != null) {
                        EventBus.getDefault().post(new MessageEvent(message));
                    }
                }, error -> Log.e(TAG, Log.getStackTraceString(error)));
    }
}
