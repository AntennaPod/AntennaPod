package de.danoeh.antennapod.ui.screen.feed;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.ContextThemeWrapper;
import android.view.View;
import androidx.test.core.app.ApplicationProvider;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.ui.common.ThemeUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
public class FeedItemlistFragmentTest {
    @Test
    public void episodeCornersFollowPositionAfterFilteringAndRecycling() {
        Context context = new ContextThemeWrapper(ApplicationProvider.getApplicationContext(),
                R.style.Theme_AntennaPod_Light_NoTitle);
        float outer = context.getResources().getDimension(R.dimen.feed_episode_outer_radius);
        float inner = context.getResources().getDimension(R.dimen.feed_episode_inner_radius);
        View first = new View(context);
        View recycled = new View(context);
        FeedItemlistFragment.setEpisodeBackground(first, 0, 3);
        FeedItemlistFragment.setEpisodeBackground(recycled, 2, 3);
        assertCorners(first, outer, inner);
        assertCorners(recycled, inner, outer);

        FeedItemlistFragment.setEpisodeBackground(recycled, 1, 4);
        assertCorners(recycled, inner, inner);
        FeedItemlistFragment.setEpisodeBackground(recycled, 0, 1);
        assertCorners(recycled, outer, outer);
        assertCorners(first, outer, inner);
    }

    @Test
    public void selectionAndPlaybackHighlightTheGroupedRow() {
        Context context = new ContextThemeWrapper(ApplicationProvider.getApplicationContext(),
                R.style.Theme_AntennaPod_Light_NoTitle);
        View row = new View(context);
        FeedItemlistFragment.setEpisodeBackground(row, 1, 3);
        int highlight = ThemeUtils.getColorFromAttr(context, R.attr.colorSecondaryContainer);
        row.setSelected(true);
        assertEquals(highlight, rowColor(row));
        row.setSelected(false);
        row.setActivated(true);
        assertEquals(highlight, rowColor(row));
        row.setActivated(false);
        assertEquals(ThemeUtils.getColorFromAttr(context, R.attr.colorSurfaceContainer), rowColor(row));
    }

    private static void assertCorners(View row, float top, float bottom) {
        assertArrayEquals(new float[] {top, top, top, top, bottom, bottom, bottom, bottom},
                shape(row).getCornerRadii(), 0f);
    }

    private static int rowColor(View row) {
        return shape(row).getColor().getColorForState(row.getDrawableState(), 0);
    }

    private static GradientDrawable shape(View row) {
        InsetDrawable background = (InsetDrawable) row.getBackground();
        RippleDrawable ripple = (RippleDrawable) background.getDrawable();
        return (GradientDrawable) ripple.findDrawableByLayerId(android.R.id.background);
    }
}
