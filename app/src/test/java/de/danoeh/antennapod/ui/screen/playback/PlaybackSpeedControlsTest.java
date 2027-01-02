package de.danoeh.antennapod.ui.screen.playback;

import android.content.Context;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import androidx.annotation.IdRes;
import androidx.annotation.LayoutRes;
import androidx.core.view.ViewCompat;
import androidx.core.widget.NestedScrollView;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.slider.LabelFormatter;
import com.google.android.material.slider.Slider;
import de.danoeh.antennapod.R;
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
public class PlaybackSpeedControlsTest {
    private final Context context = new ContextThemeWrapper(ApplicationProvider.getApplicationContext(),
            R.style.Theme_AntennaPod_Dark);

    @Test
    public void speedButtonsKeepFineStepsAndProgrammaticUpdatesStaySilent() {
        PlaybackSpeedSeekBar speed = new PlaybackSpeedSeekBar(context);
        Slider slider = speed.findViewById(R.id.playback_speed);
        assertEquals(LabelFormatter.LABEL_GONE, slider.getLabelBehavior());
        List<Float> changes = new ArrayList<>();
        speed.setProgressChangedListener(changes::add);
        speed.updateSpeed(1.25f);
        assertTrue(changes.isEmpty());
        speed.findViewById(R.id.butDecSpeed).performClick();
        assertEquals(String.format(Locale.getDefault(), "%.2fx", 1.20f), ViewCompat.getStateDescription(slider));
        speed.findViewById(R.id.butIncSpeed).performClick();
        assertEquals(2, changes.size());
        assertEquals(1.20f, changes.get(0), 0.001f);
        assertEquals(1.25f, changes.get(1), 0.001f);
        speed.updateSpeed(4f);
        speed.findViewById(R.id.butIncSpeed).performClick();
        assertEquals(4f, speed.getCurrentSpeed(), 0.001f);
        speed.updateSpeed(0.5f);
        speed.findViewById(R.id.butDecSpeed).performClick();
        assertEquals(0.5f, speed.getCurrentSpeed(), 0.001f);
        speed.setEnabled(false);
        assertFalse(slider.isEnabled());
        assertFalse(speed.findViewById(R.id.butIncSpeed).isEnabled());
        assertFalse(speed.findViewById(R.id.butDecSpeed).isEnabled());
    }

    @Test
    public void skipSilenceRemainsReachableWhenHeightShrinks() {
        assertSkipSilenceReachable(R.layout.speed_select_dialog, R.id.skipSilence);
    }

    @Test
    public void feedSettingsAndMultiSelectRemainScrollableWhenHeightShrinks() {
        assertSkipSilenceReachable(R.layout.playback_speed_feed_setting_dialog, R.id.skipSilenceFeed);
    }

    private void assertSkipSilenceReachable(@LayoutRes int layout, @IdRes int skipSilenceId) {
        NestedScrollView sheet = (NestedScrollView) LayoutInflater.from(context).inflate(
                layout, new FrameLayout(context), false);
        final View skipSilence = sheet.findViewById(skipSilenceId);
        resize(sheet, 360, 640);
        assertEquals(0, sheet.getScrollY());
        resize(sheet, 640, 160);
        assertTrue(sheet.canScrollVertically(1));
        sheet.scrollTo(0, sheet.getChildAt(0).getHeight());
        assertTrue(skipSilence.getTop() >= sheet.getScrollY());
        assertTrue(skipSilence.getBottom() <= sheet.getScrollY() + sheet.getHeight());
    }

    private void resize(View sheet, int widthDp, int heightDp) {
        float density = context.getResources().getDisplayMetrics().density;
        sheet.measure(View.MeasureSpec.makeMeasureSpec(Math.round(widthDp * density), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(Math.round(heightDp * density), View.MeasureSpec.AT_MOST));
        sheet.layout(0, 0, sheet.getMeasuredWidth(), sheet.getMeasuredHeight());
    }
}
