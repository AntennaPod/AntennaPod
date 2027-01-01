package de.danoeh.antennapod.ui.screen.playback.audio;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import com.google.android.material.slider.Slider;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.ui.common.ThemeUtils;

public class ChapterSeekBar extends Slider {
    private final Paint dividerPaint = new Paint();
    private final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int touchSlop;
    private float[] dividerPos;
    private float touchStart;
    private boolean tap;
    private boolean cancelled;
    private boolean isHighlighted;
    private final Runnable clearHighlight = () -> {
        isHighlighted = false;
        invalidate();
    };

    public ChapterSeekBar(Context context, AttributeSet attrs) {
        super(context, attrs);
        setThumbElevation(0); // Removes the thumb shadow
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        dividerPaint.setColor(ThemeUtils.getColorFromAttr(getContext(), R.attr.colorSurface));
        dividerPaint.setStrokeWidth(2 * getResources().getDisplayMetrics().density);
        highlightPaint.setColor(ThemeUtils.getColorFromAttr(getContext(), R.attr.colorPrimary));
        highlightPaint.setAlpha(48);
    }

    /**
     * Sets the relative positions of the chapter dividers.
     * @param dividerPos of the chapter dividers relative to the duration of the media.
     */
    public void setDividerPos(final float[] dividerPos) {
        this.dividerPos = dividerPos;
        invalidate();
    }

    public void highlightCurrentChapter() {
        isHighlighted = true;
        invalidate();
        removeCallbacks(clearHighlight);
        postDelayed(clearHighlight, 1000);
    }

    void setPlaybackPosition(int position, int duration) {
        setEnabled(duration > 0);
        float progress = duration > 0 ? position / (float) duration : 0;
        setValue(Math.max(0, Math.min(1, progress)) * getValueTo());
    }

    int getPosition(float value, int duration) {
        return Math.round(value / getValueTo() * duration);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        cancelled = event.getActionMasked() == MotionEvent.ACTION_CANCEL;
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            touchStart = event.getX();
            tap = true;
        } else if (Math.abs(event.getX() - touchStart) > touchSlop) {
            tap = false;
        }
        return super.onTouchEvent(event);
    }

    public boolean isTap() {
        return tap;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (dividerPos == null) {
            return;
        }

        float start = getTrackSidePadding();
        float end = start + getTrackWidth();
        float center = getHeight() / 2f;
        float halfHeight = getTrackHeight() / 2f;
        float thumb = start + getTrackWidth() * getValue() / getValueTo();
        float left = start;
        float right = end;
        for (float position : dividerPos) {
            float x = start + position * getTrackWidth();
            if (x <= start || x >= end) {
                continue;
            }
            if (Math.abs(x - thumb) > getThumbTrackGapSize()) {
                canvas.drawLine(x, center - halfHeight, x, center + halfHeight, dividerPaint);
            }
            if (x <= thumb) {
                left = x;
            } else {
                right = Math.min(right, x);
            }
        }
        if (isPressed() || isHighlighted) {
            float radius = halfHeight + dividerPaint.getStrokeWidth();
            canvas.drawRoundRect(left, center - radius, right, center + radius, radius, radius, highlightPaint);
        }
    }
}
