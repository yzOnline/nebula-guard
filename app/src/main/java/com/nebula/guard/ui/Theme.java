package com.nebula.guard.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.View;

/** 界面层设计常量：颜色、圆角、间距，全部集中在这里，改一处全站生效。 */
public final class Theme {

    private Theme() {}

    // 底色与卡片
    public static final int BG = 0xFFF3F8F5;
    public static final int CARD = 0xFFFFFFFF;
    public static final int CARD_SOFT = 0xFFF7FBF9;
    public static final int LINE = 0xFFE4EDE8;

    // 主色
    public static final int PRIMARY = 0xFF0FA97E;
    public static final int PRIMARY_DEEP = 0xFF0A7C5C;
    public static final int PRIMARY_SOFT = 0xFFE4F6EF;

    // 文字
    public static final int TEXT = 0xFF12211C;
    public static final int TEXT_SUB = 0xFF6B7C76;
    public static final int TEXT_FAINT = 0xFF9AAAA3;

    // 状态色
    public static final int RED = 0xFFDD5C5C;
    public static final int RED_SOFT = 0xFFFDECEC;
    public static final int ORANGE = 0xFFE8933A;
    public static final int ORANGE_SOFT = 0xFFFEF3E5;
    public static final int PURPLE = 0xFF8C6DF2;
    public static final int PURPLE_SOFT = 0xFFF0EBFE;
    public static final int BLUE = 0xFF3D8BFD;
    public static final int BLUE_SOFT = 0xFFEAF2FE;

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    public static GradientDrawable round(int color, float radiusDp, Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    public static GradientDrawable stroke(int fill, float radiusDp, int strokeColor, float strokeDp, Context c) {
        GradientDrawable d = round(fill, radiusDp, c);
        d.setStroke(Math.max(1, dp(c, strokeDp)), strokeColor);
        return d;
    }

    /** 点击水波纹，content 为常态背景。 */
    public static Drawable ripple(Drawable content, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, null);
    }

    public static int alpha(int color, float a) {
        int al = (int) (Color.alpha(color) * a);
        return (al << 24) | (color & 0x00FFFFFF);
    }

    /** 按分数取状态色。 */
    public static int scoreColor(int score) {
        if (score >= 90) return PRIMARY;
        if (score >= 75) return ORANGE;
        return RED;
    }

    /** 按下时轻微缩小，抬手回弹，保证点图标有“按动”的手感。 */
    public static void pressable(View v) {
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    view.animate().scaleX(0.96f).scaleY(0.96f).setDuration(70).start();
                    break;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(1f).scaleY(1f).setDuration(110).start();
                    break;
            }
            return false;
        });
    }
}
