package de.danoeh.antennapod.ui.screen.playback;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.util.Consumer;
import androidx.core.view.ViewCompat;
import com.google.android.material.slider.Slider;
import de.danoeh.antennapod.R;

import java.util.Locale;

public class PlaybackSpeedSeekBar extends FrameLayout {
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
        String speed = String.format(Locale.getDefault(), "%1$.2f", (value + 10) / 20f);
        return getContext().getString(R.string.playback_speed_multiplier, speed);
    }

    private void changeSpeed(int step) {
        setProgress(seekBar.getValue() + step);
        if (progressChangedListener != null) {
            progressChangedListener.accept(getCurrentSpeed());
        }
    }

    private void setProgress(float value) {
        seekBar.setValue(Math.max(seekBar.getValueFrom(), Math.min(seekBar.getValueTo(), value)));
    }

    public void updateSpeed(float speedMultiplier) {
        setProgress(Math.round((20 * speedMultiplier) - 10));
    }

    public void setProgressChangedListener(Consumer<Float> progressChangedListener) {
        this.progressChangedListener = progressChangedListener;
    }

    public float getCurrentSpeed() {
        return (seekBar.getValue() + 10) / 20.0f;
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        seekBar.setEnabled(enabled);
        findViewById(R.id.butDecSpeed).setEnabled(enabled);
        findViewById(R.id.butIncSpeed).setEnabled(enabled);
    }
}
