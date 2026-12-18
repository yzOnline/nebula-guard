package com.nebula.guard.ui;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 显示层格式化工具。 */
public final class Fmt {

    private Fmt() {}

    private static final SimpleDateFormat FULL = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);
    private static final SimpleDateFormat HMS = new SimpleDateFormat("HH:mm:ss", Locale.CHINA);

    public static String time(long ms) {
        if (ms <= 0) return "—";
        return FULL.format(new Date(ms));
    }

    public static String clock(long ms) {
        return HMS.format(new Date(ms));
    }

    public static String ago(long ms) {
        if (ms <= 0) return "还没体检过";
        long d = System.currentTimeMillis() - ms;
        if (d < 60_000) return "刚刚";
        if (d < 3_600_000) return (d / 60_000) + " 分钟前";
        if (d < 86_400_000L) return (d / 3_600_000) + " 小时前";
        return (d / 86_400_000L) + " 天前";
    }

    public static String bytes(long b) {
        if (b < 1024) return b + " B";
        double kb = b / 1024.0;
        if (kb < 1024) return String.format(Locale.CHINA, "%.0f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024) return String.format(Locale.CHINA, "%.1f MB", mb);
        return String.format(Locale.CHINA, "%.2f GB", mb / 1024.0);
    }

    public static String ms(long v) {
        return v < 0 ? "—" : v + " ms";
    }

    public static String pct(int part, int total) {
        if (total <= 0) return "0%";
        return Math.round(part * 100f / total) + "%";
    }
}
