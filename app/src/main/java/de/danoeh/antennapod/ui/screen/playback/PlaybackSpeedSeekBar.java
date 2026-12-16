package de.danoeh.antennapod.ui.screen.playback;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.math.MathUtils;
import androidx.core.util.Consumer;
import androidx.core.view.ViewCompat;
import com.google.android.material.slider.Slider;
import de.danoeh.antennapod.R;

public class PlaybackSpeedSeekBar extends FrameLayout {
    private static final int STEPS_PER_MULTIPLIER = 20;
    private Slider seekBar;
    private Consumer<Float> progressChangedListener;

    public PlaybackSpeedSeekBar(@NonNull Context context) {
        super(context);
        setup();
    }

    public PlaybackSpeedSeekBar(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setup();
    }

    public PlaybackSpeedSeekBar(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setup();
    }

    private void setup() {
        View.inflate(getContext(), R.layout.playback_speed_seek_bar, this);
        seekBar = findViewById(R.id.playback_speed);
        seekBar.setLabelFormatter(this::formatSpeed);
        ViewCompat.setStateDescription(seekBar, formatSpeed(seekBar.getValue()));
        findViewById(R.id.butDecSpeed).setOnClickListener(v -> changeSpeed(-1));
        findViewById(R.id.butIncSpeed).setOnClickListener(v -> changeSpeed(1));
        seekBar.addOnChangeListener((slider, value, fromUser) -> {
            ViewCompat.setStateDescription(slider, formatSpeed(value));
            if (fromUser && progressChangedListener != null) {
                progressChangedListener.accept(getCurrentSpeed());
            }
        });
    }

    private String formatSpeed(float value) {
        return getContext().getString(R.string.playback_speed_multiplier, value / STEPS_PER_MULTIPLIER);
    }

    private void changeSpeed(int step) {
        setProgress(seekBar.getValue() + step);
        if (progressChangedListener != null) {
            progressChangedListener.accept(getCurrentSpeed());
        }
    }

    private void setProgress(float value) {
        seekBar.setValue(MathUtils.clamp(value, seekBar.getValueFrom(), seekBar.getValueTo()));
    }

    public void updateSpeed(float speedMultiplier) {
        setProgress(Math.round(STEPS_PER_MULTIPLIER * speedMultiplier));
    }

    public void setProgressChangedListener(Consumer<Float> progressChangedListener) {
        this.progressChangedListener = progressChangedListener;
    }

    public float getCurrentSpeed() {
        return seekBar.getValue() / STEPS_PER_MULTIPLIER;
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        seekBar.setEnabled(enabled);
        findViewById(R.id.butDecSpeed).setEnabled(enabled);
        findViewById(R.id.butIncSpeed).setEnabled(enabled);
    }
}
