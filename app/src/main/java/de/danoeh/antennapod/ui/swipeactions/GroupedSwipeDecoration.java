package de.danoeh.antennapod.ui.swipeactions;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import androidx.appcompat.content.res.AppCompatResources;
import com.google.android.material.color.ColorRoles;
import com.google.android.material.color.MaterialColors;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.ui.common.ThemeUtils;

public class GroupedSwipeDecoration {
    private final GradientDrawable background = new GradientDrawable();
    private String actionId;
    private Drawable icon;
    private int containerColor;
    private int iconColor;
    private int readyContainerColor;
    private int readyIconColor;

    public void setCornerRadii(float[] corners) {
        background.setCornerRadii(corners);
    }

    void draw(Canvas canvas, View row, float dx, SwipeAction action, boolean ready) {
        int gap = row.getPaddingTop() + row.getPaddingBottom();
        int start = row.getLeft() + row.getPaddingLeft();
        int end = row.getRight() - row.getPaddingRight();
        int width = Math.min(end - start, Math.round(Math.abs(dx)) - gap);
        if (width <= 0) {
            return;
        }
        if (!action.getId().equals(actionId)) {
            setAction(row.getContext(), action);
        }

        int left = dx > 0 ? start : end - width;
        background.setBounds(left, row.getTop() + row.getPaddingTop(), left + width,
                row.getBottom() - row.getPaddingBottom());
        background.setColor(ready ? readyContainerColor : containerColor);
        background.draw(canvas);

        Rect bounds = background.getBounds();
        int size = Math.min(icon.getIntrinsicWidth(), width * 2 / 3);
        int x = bounds.centerX() - size / 2;
        int y = bounds.centerY() - size / 2;
        icon.setBounds(x, y, x + size, y + size);
        icon.setTint(ready ? readyIconColor : iconColor);
        icon.draw(canvas);
    }

    private void setAction(Context context, SwipeAction action) {
        actionId = action.getId();
        icon = AppCompatResources.getDrawable(context, action.getActionIcon()).mutate();
        if (action.getActionColor() == R.attr.icon_gray) {
            containerColor = ThemeUtils.getColorFromAttr(context, R.attr.colorSecondaryContainer);
            iconColor = ThemeUtils.getColorFromAttr(context, R.attr.colorOnSecondaryContainer);
            readyContainerColor = ThemeUtils.getColorFromAttr(context, R.attr.colorSecondary);
            readyIconColor = ThemeUtils.getColorFromAttr(context, R.attr.colorOnSecondary);
        } else {
            int accent = ThemeUtils.getColorFromAttr(context, action.getActionColor());
            ColorRoles colors = MaterialColors.getColorRoles(context, accent);
            containerColor = colors.getAccentContainer();
            iconColor = colors.getOnAccentContainer();
            readyContainerColor = colors.getAccent();
            readyIconColor = colors.getOnAccent();
        }
    }
}
