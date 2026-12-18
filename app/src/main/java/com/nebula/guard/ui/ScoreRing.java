package com.nebula.guard.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/** 安全分圆环：底色轨道 + 进度弧 + 中心分值与说明。 */
public class ScoreRing extends View {

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint big = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint small = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private float shown = 0f;
    private int target = 0;
    private String caption = "安全分";
    private ValueAnimator animator;

    public ScoreRing(Context c) {
        super(c);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeCap(Paint.Cap.ROUND);
        track.setStrokeWidth(Theme.dp(c, 9));
        track.setColor(Theme.LINE);

        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeCap(Paint.Cap.ROUND);
        arc.setStrokeWidth(Theme.dp(c, 9));
        arc.setColor(Theme.PRIMARY);

        big.setColor(Theme.TEXT);
        big.setTextAlign(Paint.Align.CENTER);
        big.setTypeface(Typeface.DEFAULT_BOLD);

        small.setColor(Theme.TEXT_SUB);
        small.setTextAlign(Paint.Align.CENTER);
        small.setTextSize(Theme.dp(c, 11));
    }

    public void setScore(int score, boolean animate) {
        target = Math.max(0, Math.min(100, score));
        arc.setColor(Theme.scoreColor(target));
        big.setColor(Theme.scoreColor(target));
        if (animator != null) animator.cancel();
        if (!animate) {
            shown = target;
            invalidate();
            return;
        }
        animator = ValueAnimator.ofFloat(shown, target);
        animator.setDuration(620);
        animator.addUpdateListener(a -> {
            shown = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    /** 还没有数据：灰色待体检。 */
    public void setIdle() {
        if (animator != null) animator.cancel();
        shown = 0;
        arc.setColor(Theme.TEXT_FAINT);
        big.setColor(Theme.TEXT_FAINT);
        caption = "待体检";
        invalidate();
    }

    public void setCaption(String s) {
        caption = s;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        float pad = Theme.dp(getContext(), 8);
        float size = Math.min(w, h) - pad * 2;
        float left = (w - size) / 2f, top = (h - size) / 2f;
        rect.set(left, top, left + size, top + size);

        canvas.drawArc(rect, 135, 270, false, track);
        canvas.drawArc(rect, 135, 270 * (shown / 100f), false, arc);

        big.setTextSize(size * 0.30f);
        float cx = w / 2f;
        float cy = h / 2f;
        canvas.drawText(String.valueOf(Math.round(shown)), cx, cy + size * 0.06f, big);
        small.setTextSize(size * 0.098f);
        canvas.drawText(caption, cx, cy + size * 0.26f, small);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) animator.cancel();
        super.onDetachedFromWindow();
    }
}
