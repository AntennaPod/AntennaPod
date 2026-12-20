package de.danoeh.antennapod.ui.episodes;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.Shape;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import androidx.annotation.IdRes;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.ui.common.ThemeUtils;

public final class FavoriteAnimation {
    private FavoriteAnimation() {
    }

    public static void animateIfNewlyFavorite(View container, @IdRes int starId, FeedItem item) {
        if (item == null) {
            return;
        }
        boolean isFavorite = item.isTagged(FeedItem.TAG_FAVORITE);
        View star = container.findViewById(starId);
        if (isFavorite && star != null && Long.valueOf(item.getId()).equals(container.getTag(starId))) {
            star.setScaleX(0);
            star.setScaleY(0);
            star.animate().scaleX(1).scaleY(1).setDuration(600).setInterpolator(new OvershootInterpolator(6)).start();
            star.post(() -> showBurst(star));
        }
        container.setTag(starId, isFavorite ? null : item.getId());
    }

    private static void showBurst(View star) {
        if (!star.isShown()) {
            return;
        }
        int[] location = new int[2];
        ((View) star.getParent()).getLocationInWindow(location);
        float centerX = location[0] + star.getLeft() + star.getWidth() / 2f;
        float centerY = location[1] + star.getTop() + star.getHeight() / 2f;
        float size = Math.min(star.getHeight(), 24 * star.getResources().getDisplayMetrics().density);
        int[] colors = {ThemeUtils.getColorFromAttr(star.getContext(), R.attr.icon_yellow),
                ThemeUtils.getColorFromAttr(star.getContext(), R.attr.icon_red)};
        ValueAnimator animator = ValueAnimator.ofFloat(0, 1).setDuration(500);
        ShapeDrawable burst = new ShapeDrawable(new Shape() {
            @Override
            public void draw(Canvas canvas, Paint paint) {
                float progress = animator.getAnimatedFraction();
                for (int i = 0; i < 10; i++) {
                    paint.setColor(colors[i % 2]);
                    paint.setAlpha((int) (255 * (1 - progress)));
                    canvas.drawLine(centerX, centerY - size * (0.6f + 1.2f * progress),
                            centerX, centerY - size * (1.1f + 0.7f * progress), paint);
                    canvas.rotate(36, centerX, centerY);
                }
            }
        });
        burst.getPaint().setStrokeWidth(size / 8);
        burst.getPaint().setStrokeCap(Paint.Cap.ROUND);
        View root = star.getRootView();
        burst.setBounds(0, 0, root.getWidth(), root.getHeight());
        root.getOverlay().add(burst);
        animator.addUpdateListener(a -> burst.invalidateSelf());
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                root.getOverlay().remove(burst);
            }
        });
        animator.start();
    }
}
