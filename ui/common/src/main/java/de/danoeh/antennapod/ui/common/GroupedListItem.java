package de.danoeh.antennapod.ui.common;

import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;

public final class GroupedListItem {
    private GroupedListItem() {
    }

    public static void setCorners(View row, boolean first, boolean last) {
        InsetDrawable background = (InsetDrawable) row.getBackground().mutate();
        RippleDrawable ripple = (RippleDrawable) background.getDrawable();
        GradientDrawable shape = (GradientDrawable) ripple.findDrawableByLayerId(android.R.id.background);
        float density = row.getResources().getDisplayMetrics().density;
        float top = (first ? 20 : 4) * density;
        float bottom = (last ? 20 : 4) * density;
        shape.setCornerRadii(new float[]{top, top, top, top, bottom, bottom, bottom, bottom});
    }
}
