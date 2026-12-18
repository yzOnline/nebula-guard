package com.nebula.guard.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/** 界面层零件工厂：卡片、标题、行、胶囊标签、按钮。所有页面都用这些拼。 */
public final class Widgets {

    private Widgets() {}

    public static LinearLayout card(Context c) {
        return card(c, 16);
    }

    public static LinearLayout card(Context c, int padDp) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Theme.round(Theme.CARD, 18, c));
        box.setPadding(Theme.dp(c, padDp), Theme.dp(c, padDp), Theme.dp(c, padDp), Theme.dp(c, padDp));
        box.setElevation(Theme.dp(c, 1));
        return box;
    }

    /** 可点击卡片：水波纹 + 按压缩放。 */
    public static LinearLayout pressCard(Context c) {
        LinearLayout box = card(c);
        box.setBackground(Theme.ripple(Theme.round(Theme.CARD, 18, c), 0x1A0FA97E));
        box.setClickable(true);
        box.setFocusable(true);
        Theme.pressable(box);
        return box;
    }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(Theme.dp(c, 3), 1f);
        return t;
    }

    public static TextView title(Context c, String s) {
        return text(c, s, 17, Theme.TEXT, true);
    }

    public static TextView body(Context c, String s) {
        return text(c, s, 13, Theme.TEXT_SUB, false);
    }

    public static TextView sectionLabel(Context c, String s) {
        TextView t = text(c, s, 12.5f, Theme.TEXT_FAINT, true);
        t.setPadding(Theme.dp(c, 4), Theme.dp(c, 14), 0, Theme.dp(c, 8));
        t.setLetterSpacing(0.04f);
        return t;
    }

    public static TextView chip(Context c, String s, int bg, int fg) {
        TextView t = text(c, s, 11.5f, fg, true);
        t.setBackground(Theme.round(bg, 99, c));
        int px = Theme.dp(c, 9), py = Theme.dp(c, 4);
        t.setPadding(px, py, px, py);
        return t;
    }

    public static TextView button(Context c, String s, boolean primary) {
        TextView t = text(c, s, 15, primary ? 0xFFFFFFFF : Theme.PRIMARY_DEEP, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Theme.dp(c, 14), Theme.dp(c, 13), Theme.dp(c, 14), Theme.dp(c, 13));
        if (primary) {
            t.setBackground(Theme.ripple(Theme.round(Theme.PRIMARY, 14, c), 0x33FFFFFF));
        } else {
            t.setBackground(Theme.ripple(Theme.stroke(Theme.PRIMARY_SOFT, 14, Theme.PRIMARY_SOFT, 1, c), 0x220FA97E));
        }
        t.setClickable(true);
        t.setFocusable(true);
        Theme.pressable(t);
        return t;
    }

    public static TextView smallButton(Context c, String s, int color) {
        TextView t = text(c, s, 12.5f, color, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Theme.dp(c, 11), Theme.dp(c, 7), Theme.dp(c, 11), Theme.dp(c, 7));
        t.setBackground(Theme.ripple(Theme.stroke(Theme.CARD, 10, Theme.LINE, 1, c), 0x22000000));
        t.setClickable(true);
        Theme.pressable(t);
        return t;
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(Theme.LINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Theme.dp(c, 0.8f)));
        lp.topMargin = Theme.dp(c, 10);
        lp.bottomMargin = Theme.dp(c, 10);
        v.setLayoutParams(lp);
        return v;
    }

    public static View space(Context c, float dp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, Theme.dp(c, dp)));
        return v;
    }

    public static View hspace(Context c, float dp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(Theme.dp(c, dp), 1));
        return v;
    }

    /** 左标签右数值的一行。 */
    public static LinearLayout kv(Context c, String label, String value) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Theme.dp(c, 7), 0, Theme.dp(c, 7));

        TextView k = text(c, label, 13, Theme.TEXT_SUB, false);
        TextView v = text(c, value == null ? "—" : value, 13, Theme.TEXT, false);
        v.setGravity(Gravity.END);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(k);
        row.addView(v, vlp);
        return row;
    }

    public static LinearLayout horizontal(Context c) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    public static LinearLayout vertical(Context c) {
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        return col;
    }

    public static ProgressBar progressBar(Context c, int color) {
        ProgressBar p = new ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
        p.setMax(100);
        p.setProgressTintList(android.content.res.ColorStateList.valueOf(color));
        p.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Theme.LINE));
        p.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(c, 6)));
        return p;
    }

    /** 细横条比例图，用于权限分布。 */
    public static View fractionBar(Context c, int held, int total, int color) {
        LinearLayout wrap = new LinearLayout(c);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setBackground(Theme.round(Theme.LINE, 99, c));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(c, 6));
        lp.topMargin = Theme.dp(c, 6);
        wrap.setLayoutParams(lp);
        View fill = new View(c);
        float ratio = total <= 0 ? 0 : Math.min(1f, held / (float) total);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, Math.max(0.02f, ratio));
        View rest = new View(c);
        wrap.addView(fill, flp);
        wrap.addView(rest, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, Math.max(0.0001f, 1 - ratio)));
        fill.setBackground(Theme.round(color, 99, c));
        return wrap;
    }

    public static void margins(View v, float l, float t, float r, float b, Context c) {
        ViewGroup.LayoutParams raw = v.getLayoutParams();
        if (raw instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) raw;
            lp.setMargins(Theme.dp(c, l), Theme.dp(c, t), Theme.dp(c, r), Theme.dp(c, b));
            v.setLayoutParams(lp);
        }
    }

    public static LinearLayout.LayoutParams lpMatch(float topDp, Context c) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Theme.dp(c, topDp);
        return lp;
    }
}
