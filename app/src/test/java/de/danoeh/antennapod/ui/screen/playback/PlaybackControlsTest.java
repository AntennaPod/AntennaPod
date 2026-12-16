package de.danoeh.antennapod.ui.screen.playback;

import android.content.Context;
import android.view.ContextThemeWrapper;
import android.view.MotionEvent;
import android.view.View;
import androidx.core.view.ViewCompat;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.slider.Slider;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import de.danoeh.antennapod.ui.screen.playback.video.VideoPlayerControlsView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class PlaybackControlsTest {
    private final Context context = new ContextThemeWrapper(ApplicationProvider.getApplicationContext(),
            R.style.Theme_AntennaPod_Dark);

    @Test
    public void speedButtonsKeepFineStepsAndProgrammaticUpdatesStaySilent() {
        PlaybackSpeedSeekBar speed = new PlaybackSpeedSeekBar(context);
        List<Float> changes = new ArrayList<>();
        speed.setProgressChangedListener(changes::add);
        speed.updateSpeed(1.25f);
        assertTrue(changes.isEmpty());
        speed.findViewById(R.id.butDecSpeed).performClick();
        String formatted = String.format(Locale.getDefault(), "%.2f", 1.2f);
        assertEquals(context.getString(R.string.playback_speed_multiplier, formatted),
                ViewCompat.getStateDescription(speed.findViewById(R.id.playback_speed)));
        speed.findViewById(R.id.butIncSpeed).performClick();
        assertEquals(1.20f, changes.get(0), 0.001f);
        assertEquals(1.25f, changes.get(1), 0.001f);
        speed.updateSpeed(4f);
        speed.findViewById(R.id.butIncSpeed).performClick();
        assertEquals(4f, speed.getCurrentSpeed(), 0.001f);
        speed.updateSpeed(0.5f);
        speed.findViewById(R.id.butDecSpeed).performClick();
        assertEquals(0.5f, speed.getCurrentSpeed(), 0.001f);
        speed.setEnabled(false);
        assertFalse(speed.findViewById(R.id.playback_speed).isEnabled());
        assertFalse(speed.findViewById(R.id.butIncSpeed).isEnabled());
        assertFalse(speed.findViewById(R.id.butDecSpeed).isEnabled());
    }

    @Test
    public void videoSeekIgnoresPlaybackTicksAndCancellation() {
        UserPreferences.init(context);
        VideoPlayerControlsView controls = new VideoPlayerControlsView(context);
        List<Integer> positions = new ArrayList<>();
        controls.setListener(new VideoPlayerControlsView.ControlsListener() {
            @Override
            public void onPlayPause() {
            }

            @Override
            public void onRewind() {
            }

            @Override
            public void onFastForward() {
            }

            @Override
            public void onSeek(int positionMs) {
                positions.add(positionMs);
            }
        });
        Slider slider = controls.findViewById(R.id.sbPosition);
        slider.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        slider.layout(0, 0, 1000, slider.getMeasuredHeight());
        controls.updatePosition(0, 0, 1f);
        assertFalse(slider.isEnabled());
        controls.updatePosition(10000, 120000, 1.5f);
        touch(slider, MotionEvent.ACTION_DOWN, 300);
        touch(slider, MotionEvent.ACTION_MOVE, 700);
        touch(slider, MotionEvent.ACTION_CANCEL, 700);
        assertTrue(positions.isEmpty());
        touch(slider, MotionEvent.ACTION_DOWN, 500);
        controls.updatePosition(11000, 120000, 1.5f);
        assertEquals(50, slider.getValue(), 0.01f);
        assertTrue(positions.isEmpty());
        touch(slider, MotionEvent.ACTION_UP, 500);
        assertEquals(1, positions.size());
        assertEquals(60000, positions.get(0).intValue());
    }

    @Test
    public void seekPreviewDoesNotBlockPlayInCompactLandscape() {
        VideoPlayerControlsView controls = new VideoPlayerControlsView(context);
        controls.showControls();
        float density = context.getResources().getDisplayMetrics().density;
        int width = Math.round(600 * density);
        int height = Math.round(300 * density);
        controls.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        controls.layout(0, 0, width, height);
        View play = controls.findViewById(R.id.playButton);
        float y = height / 2f + play.getHeight() / 3f;
        touch(controls, MotionEvent.ACTION_DOWN, width / 2f, y);
        assertTrue(play.isPressed());
        touch(controls, MotionEvent.ACTION_CANCEL, width / 2f, y);
        controls.cancelAutoHide();
    }

    private void touch(Slider slider, int action, float x) {
        touch(slider, action, x, slider.getHeight() / 2f);
    }

    private void touch(View view, int action, float x, float y) {
        MotionEvent event = MotionEvent.obtain(0, 0, action, x, y, 0);
        view.dispatchTouchEvent(event);
        event.recycle();
    }
}
