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
        public boolean deep;
        public long durationMs;
    }

    private static final String PREFS = "nebula_scan_history";
    private static final String KEY = "items";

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
                e.deep = "1".equals(v[4]);
                e.durationMs = Long.parseLong(v[5]);
                out.add(e);
            } catch (Throwable ignored) {}
        }
        return out;
    }

    public static void add(Context c, GuardEngine.Report report, boolean deep) {
        if (report == null) return;
        List<Entry> old = list(c);
        StringBuilder sb = new StringBuilder();
        sb.append(System.currentTimeMillis()).append('|')
                .append(report.score).append('|')
                .append(report.riskCount).append('|')
                .append(report.appCount).append('|')
                .append(deep ? '1' : '0').append('|')
                .append(report.durationMs).append('\n');
        for (int i = 0; i < Math.min(7, old.size()); i++) {
            Entry e = old.get(i);
            sb.append(e.time).append('|').append(e.score).append('|')
                    .append(e.riskCount).append('|').append(e.appCount).append('|')
                    .append(e.deep ? '1' : '0').append('|').append(e.durationMs).append('\n');
        }
        prefs(c).edit().putString(KEY, sb.toString()).apply();
    }

    public static void clear(Context c) {
        prefs(c).edit().remove(KEY).apply();
    }
}
