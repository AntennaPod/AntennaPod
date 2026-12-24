package de.danoeh.antennapod.ui.screen.playback.audio;

import android.content.Context;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import androidx.test.core.app.ApplicationProvider;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.model.feed.Chapter;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.ui.common.Converter;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.util.ReflectionHelpers;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class ChapterSeekBarTest {
    private ChapterSeekBar slider;
    private final FeedMedia media = new FeedMedia(new FeedItem(), null, 0, "audio/mpeg");

    @Before
    public void setUp() {
        media.setId(1);
        media.setDuration(120000);
        media.setChapters(Arrays.asList(new Chapter(0, "Intro", null, null),
                new Chapter(30000, "Middle", null, null), new Chapter(90000, "End", null, null)));
        Context context = new ContextThemeWrapper(ApplicationProvider.getApplicationContext(),
                R.style.Theme_AntennaPod_Light_NoTitle);
        View player = LayoutInflater.from(context).inflate(
                R.layout.audioplayer_fragment, new FrameLayout(context), false);
        slider = player.findViewById(R.id.sbPosition);
        slider.setDividerPos(new float[] {0, 0.25f, 0.75f});
        slider.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        slider.layout(0, 0, 1000, slider.getMeasuredHeight());
    }

    @Test
    public void tapCanSnapToChapter() {
        touch(MotionEvent.ACTION_DOWN, 500);
        touch(MotionEvent.ACTION_UP, 500);
        assertTrue(slider.isTap());
        assertFalse(slider.isCancelled());
        assertEquals(50, slider.getValue(), 0.01f);
        int position = slider.getPosition(slider.getValue(), media.getDuration());
        assertEquals(30000, AudioPlayerFragment.resolveSeekPosition(media, media, position, 0, slider.isTap()));
        assertEquals(60000, AudioPlayerFragment.resolveSeekPosition(media, media, position, 1, slider.isTap()));
    }

    @Test
    public void returningToStartOfDragDoesNotBecomeATap() {
        touch(MotionEvent.ACTION_DOWN, 500);
        touch(MotionEvent.ACTION_MOVE, 900);
        touch(MotionEvent.ACTION_UP, 500);
        assertFalse(slider.isTap());
        assertFalse(slider.isCancelled());
        assertEquals(50, slider.getValue(), 0.01f);
        int position = slider.getPosition(slider.getValue(), media.getDuration());
        assertEquals(60000, AudioPlayerFragment.resolveSeekPosition(media, media, position, 0, slider.isTap()));
    }

    @Test
    public void noChaptersAllowsExactSeeking() {
        media.setChapters(null);
        assertEquals(82500, AudioPlayerFragment.resolveSeekPosition(media, media, 82500, -1, true));
    }

    @Test
    public void episodeChangeCancelsOutstandingSeek() {
        FeedMedia next = new FeedMedia(new FeedItem(), null, 0, "audio/mpeg");
        next.setId(2);
        next.setDuration(90000);
        assertEquals(FeedMedia.INVALID_TIME, AudioPlayerFragment.resolveSeekPosition(next, media, 60000, 0, false));
    }

    @Test
    public void releasingTapAfterEpisodeChangeKeepsNewEpisodePosition() {
        AudioPlayerFragment fragment = new AudioPlayerFragment() {
            @Override
            public Context getContext() {
                return slider.getContext();
            }
        };
        ReflectionHelpers.setField(fragment, "sbPosition", slider);
        ReflectionHelpers.setField(fragment, "txtvSeek", slider.getRootView().findViewById(R.id.txtvSeek));
        ReflectionHelpers.setField(fragment, "cardViewSeek", slider.getRootView().findViewById(R.id.cardViewSeek));
        ReflectionHelpers.setField(fragment, "currentMedia", media);
        slider.addOnSliderTouchListener(fragment);
        touch(MotionEvent.ACTION_DOWN, 500);

        FeedMedia next = new FeedMedia(new FeedItem(), null, 0, "audio/mpeg");
        next.setId(2);
        next.setDuration(90000);
        next.setPosition(9000);
        ReflectionHelpers.setField(fragment, "currentMedia", next);
        touch(MotionEvent.ACTION_UP, 500);
        assertEquals(10, slider.getValue(), 0.01f);
    }

    @Test
    public void unknownDurationClearsProgressUntilPlaybackReportsDuration() {
        slider.setPlaybackPosition(30000, media.getDuration());
        assertEquals(25, slider.getValue(), 0.01f);
        slider.setPlaybackPosition(30000, 0);
        assertFalse(slider.isEnabled());
        assertEquals(0, slider.getValue(), 0.01f);
        slider.setPlaybackPosition(120010, media.getDuration());
        assertTrue(slider.isEnabled());
        assertEquals(100, slider.getValue(), 0.01f);
    }

    @Test
    public void previewOmitsMissingChapterTitles() {
        String time = Converter.getDurationStringLong(60000);
        assertEquals(time, AudioPlayerFragment.formatSeekText(null, 60000));
        assertEquals(time, AudioPlayerFragment.formatSeekText("", 60000));
        assertEquals("Middle\n" + time, AudioPlayerFragment.formatSeekText("Middle", 60000));
    }

    @Test
    public void cancelledDragRestoresPositionAndAllowsNextTap() {
        slider.setValue(20);
        touch(MotionEvent.ACTION_DOWN, 200);
        touch(MotionEvent.ACTION_MOVE, 600);
        touch(MotionEvent.ACTION_CANCEL, 600);
        assertTrue(slider.isCancelled());
        assertEquals(20, slider.getValue(), 0.01f);
        touch(MotionEvent.ACTION_DOWN, 500);
        touch(MotionEvent.ACTION_UP, 500);
        assertTrue(slider.isTap());
        assertFalse(slider.isCancelled());
    }

    private void touch(int action, float x) {
        MotionEvent event = MotionEvent.obtain(0, 0, action, x, slider.getHeight() / 2f, 0);
        slider.dispatchTouchEvent(event);
        event.recycle();
    }
}
