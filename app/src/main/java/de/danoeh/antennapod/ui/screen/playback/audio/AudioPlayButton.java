package de.danoeh.antennapod.ui.screen.playback.audio;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.PathShape;
import android.util.AttributeSet;
import androidx.appcompat.widget.AppCompatImageButton;
import androidx.core.graphics.PathParser;
import androidx.core.graphics.PathParser.PathDataNode;
import androidx.graphics.shapes.Morph;
import androidx.graphics.shapes.Shapes_androidKt;
import com.google.android.material.animation.AnimationUtils;
import com.google.android.material.motion.MotionUtils;
import com.google.android.material.shape.MaterialShapes;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.ui.common.ThemeUtils;

public class AudioPlayButton extends AppCompatImageButton {
    private static final float PAUSE_SHAPE_PROGRESS = 0.7f;
    private static final PathDataNode[] PLAY = PathParser.createNodesFromPathData(
            "M8,6 L12,8.4 L12,15.6 L8,18 Z M12,8.4 L18,12 L18,12 L12,15.6 Z");
    private static final PathDataNode[] PAUSE = PathParser.createNodesFromPathData(
            "M7,6.5 L9.5,6.5 L9.5,17.5 L7,17.5 Z M14.5,6.5 L17,6.5 L17,17.5 L14.5,17.5 Z");
    private final ValueAnimator animation = ValueAnimator.ofFloat(0, 1);

    public AudioPlayButton(Context context, AttributeSet attrs) {
        super(context, attrs);
        Morph morph = new Morph(MaterialShapes.CIRCLE, MaterialShapes.COOKIE_12);
        Path path = Shapes_androidKt.toPath(morph, 0, new Path());
        ShapeDrawable shape = new ShapeDrawable(new PathShape(path, 1, 1));
        shape.getPaint().setColor(ThemeUtils.getColorFromAttr(context, R.attr.colorSurfaceContainerHigh));
        int ripple = ThemeUtils.getColorFromAttr(context, R.attr.colorControlHighlight);
        setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), shape, null));

        Path symbol = new Path();
        PathParser.nodesToPath(PLAY, symbol);
        ShapeDrawable icon = new ShapeDrawable(new PathShape(symbol, 24, 24));
        icon.setIntrinsicWidth(24);
        icon.setIntrinsicHeight(24);
        icon.getPaint().setColor(ThemeUtils.getColorFromAttr(context, R.attr.colorOnSurface));
        icon.getPaint().setStyle(Paint.Style.FILL_AND_STROKE);
        icon.getPaint().setStrokeJoin(Paint.Join.ROUND);
        icon.getPaint().setStrokeWidth(1f);
        setImageDrawable(icon);

        animation.setDuration(MotionUtils.resolveThemeDuration(context, R.attr.motionDurationMedium2, 300));
        animation.setInterpolator(MotionUtils.resolveThemeInterpolator(context,
                R.attr.motionEasingEmphasizedInterpolator, AnimationUtils.FAST_OUT_SLOW_IN_INTERPOLATOR));
        PathDataNode[] frame = PathParser.deepCopyNodes(PLAY);
        animation.addUpdateListener(animator -> {
            float progress = animator.getAnimatedFraction();
            Shapes_androidKt.toPath(morph, progress * PAUSE_SHAPE_PROGRESS, path);
            shape.invalidateSelf();
            PathParser.interpolatePathDataNodes(frame, progress, PLAY, PAUSE);
            symbol.rewind();
            PathParser.nodesToPath(frame, symbol);
            icon.invalidateSelf();
        });
    }

    public void setPlaying(boolean playing) {
        if (isActivated() == playing) {
            return;
        }
        setActivated(playing);
        setContentDescription(getContext().getString(playing ? R.string.pause_label : R.string.play_label));
        if (animation.isStarted() || !playing) {
            animation.reverse();
        } else {
            animation.start();
        }
        if (!isShown()) {
            animation.end();
        }
    }
}
