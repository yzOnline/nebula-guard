package com.nebula.guard;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/** 最近 8 次体检记录，用于查看安全分变化。 */
public final class ScanHistory {

    public static final class Entry {
        public long time;
        public int score;
        public int riskCount;
        public int appCount;
        /** 0 紧急 / 1 普通 / 2 全方位。旧记录没有该字段时按快速/深度回退。 */
        public int mode = ScanSettings.MODE_NORMAL;
        public long durationMs;
    }

    private static final String PREFS = "nebula_scan_history";
    private static final String KEY = "items";
    private static final String SCHEMA = "2";
    private static final int MAX = 8;

    private ScanHistory() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static List<Entry> list(Context c) {
        List<Entry> out = new ArrayList<>();
        String raw = prefs(c).getString(KEY, "");
        if (raw == null || raw.length() == 0) return out;
        for (String line : raw.split("\n")) {
            String[] v = line.split("\\|", -1);
            if (v.length < 6) continue;
            try {
                Entry e = new Entry();
                e.time = Long.parseLong(v[0]);
                e.score = Integer.parseInt(v[1]);
                e.riskCount = Integer.parseInt(v[2]);
                e.appCount = Integer.parseInt(v[3]);
                // 1.5.0 及更早的记录只有 deep 布尔（0 快速 / 1 深度）。
                e.mode = "1".equals(v[4]) ? ScanSettings.MODE_FULL : ScanSettings.MODE_NORMAL;
                if (v.length >= 7 && SCHEMA.equals(v[6])) {
                    e.mode = Integer.parseInt(v[4]);
                    if (e.mode < ScanSettings.MODE_EMERGENCY || e.mode > ScanSettings.MODE_FULL) {
                        e.mode = ScanSettings.MODE_NORMAL;
                    }
                }
                e.durationMs = Long.parseLong(v[5]);
                out.add(e);
            } catch (Throwable ignored) {}
        }
        return out;
    }

    public static void add(Context c, GuardEngine.Report report, int mode) {
        if (report == null) return;
        if (mode < ScanSettings.MODE_EMERGENCY || mode > ScanSettings.MODE_FULL) {
            mode = ScanSettings.MODE_NORMAL;
        }
        List<Entry> old = list(c);
        StringBuilder sb = new StringBuilder();
        append(sb, System.currentTimeMillis(), report.score, report.riskCount,
                report.appCount, mode, report.durationMs);
        for (int i = 0; i < Math.min(MAX - 1, old.size()); i++) {
            Entry e = old.get(i);
            append(sb, e.time, e.score, e.riskCount, e.appCount, e.mode, e.durationMs);
        }
        prefs(c).edit().putString(KEY, sb.toString()).apply();
    }

    /** 兼容旧调用：只区分普通/全方位。 */
    public static void add(Context c, GuardEngine.Report report, boolean deep) {
        add(c, report, deep ? ScanSettings.MODE_FULL : ScanSettings.MODE_NORMAL);
    }

    private static void append(StringBuilder sb, long time, int score, int riskCount,
                               int appCount, int mode, long durationMs) {
        sb.append(time).append('|').append(score).append('|')
                .append(riskCount).append('|').append(appCount).append('|')
                .append(mode).append('|').append(durationMs).append('|')
                .append(SCHEMA).append('\n');
    }

    public static void clear(Context c) {
        prefs(c).edit().remove(KEY).apply();
    }

    public static String modeLabel(int mode) {
        if (mode == ScanSettings.MODE_EMERGENCY) return "紧急模式";
        if (mode == ScanSettings.MODE_FULL) return "全方位自检";
        return "强力驱动普通";
    }

    public static String shortModeLabel(int mode) {
        if (mode == ScanSettings.MODE_EMERGENCY) return "紧急";
        if (mode == ScanSettings.MODE_FULL) return "全方位";
        return "普通";
    }

    /** 去掉格式损坏的行，并返回被移除的数量。 */
    public static int prune(Context c) {
        String raw = prefs(c).getString(KEY, "");
        if (raw == null || raw.length() == 0) return 0;
        int rawLines = 0;
        for (String line : raw.split("\n")) if (line.trim().length() > 0) rawLines++;
        List<Entry> valid = list(c);
        StringBuilder sb = new StringBuilder();
        for (Entry e : valid) {
            append(sb, e.time, e.score, e.riskCount, e.appCount, e.mode, e.durationMs);
        }
        prefs(c).edit().putString(KEY, sb.toString()).apply();
        return Math.max(0, rawLines - valid.size());
    }
}
