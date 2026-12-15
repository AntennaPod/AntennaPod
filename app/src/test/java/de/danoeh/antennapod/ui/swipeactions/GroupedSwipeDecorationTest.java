package de.danoeh.antennapod.ui.swipeactions;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.ContextThemeWrapper;
import android.view.View;
import androidx.test.core.app.ApplicationProvider;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.ui.common.ThemeUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.GraphicsMode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class GroupedSwipeDecorationTest {
    @Test
    public void swipePanelFollowsRowInsetsAndCentersIconInEitherDirection() {
        Context context = new ContextThemeWrapper(ApplicationProvider.getApplicationContext(),
                R.style.Theme_AntennaPod_Light_NoTitle);
        View row = new View(context);
        row.layout(10, 20, 230, 120);
        row.setPadding(8, 1, 8, 1);
        GroupedSwipeDecoration decoration = new GroupedSwipeDecoration();
        decoration.setCornerRadii(new float[] {20, 20, 20, 20, 4, 4, 4, 4});
        SwipeAction action = new MarkFavoriteSwipeAction();
        Bitmap bitmap = Bitmap.createBitmap(240, 140, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);

        for (int direction : new int[] {-1, 1}) {
            bitmap.eraseColor(Color.TRANSPARENT);
            int left = direction > 0 ? 18 : 162;
            decoration.draw(canvas, row, direction * 62, action, false);
            int panel = bitmap.getPixel(left, 70);
            assertEquals(255, Color.alpha(panel));
            assertEquals(Color.TRANSPARENT, bitmap.getPixel(left - 1, 70));
            assertEquals(Color.TRANSPARENT, bitmap.getPixel(left + 60, 70));
            assertEquals(Color.TRANSPARENT, bitmap.getPixel(left + 30, 20));
            assertEquals(Color.TRANSPARENT, bitmap.getPixel(left + 30, 119));
            assertEquals(Color.TRANSPARENT, bitmap.getPixel(left + 3, 24));
            assertEquals(panel, bitmap.getPixel(left + 3, 115));
            assertNotEquals(panel, bitmap.getPixel(left + 30, 70));

            decoration.draw(canvas, row, direction * 62, action, true);
            assertNotEquals(panel, bitmap.getPixel(left, 70));
        }
    }

    @Test
    public void changingActionRestoresThemeColorsAndClosingClearsPanel() {
        Context context = new ContextThemeWrapper(ApplicationProvider.getApplicationContext(),
                R.style.Theme_AntennaPod_Dark_NoTitle);
        View row = new View(context);
        row.layout(0, 0, 200, 80);
        row.setPadding(8, 1, 8, 1);
        Bitmap bitmap = Bitmap.createBitmap(200, 80, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        GroupedSwipeDecoration decoration = new GroupedSwipeDecoration();
        SwipeAction settings = new ShowFirstSwipeDialogAction();
        decoration.draw(canvas, row, 80, new MarkFavoriteSwipeAction(), true);
        decoration.draw(canvas, row, -80, settings, false);
        assertEquals(ThemeUtils.getColorFromAttr(context, R.attr.colorSecondaryContainer), bitmap.getPixel(180, 40));

        bitmap.eraseColor(Color.TRANSPARENT);
        decoration.draw(canvas, row, 2, settings, false);
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(8, 40));
    }
}
