package com.nebula.guard;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 可信应用白名单。用户显式信任的应用不再参与启发式评分。 */
public final class TrustStore {

    public static final class Entry {
        public String pkg;
        public String label;
    }

    private static final String PREFS = "nebula_trust";
    private static final String KEY_SET = "packages";
    private static final String KEY_LABEL = "label:";

    private TrustStore() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static Set<String> packages(Context c) {
        return new HashSet<>(prefs(c).getStringSet(KEY_SET, Collections.emptySet()));
    }

    public static boolean isTrusted(Context c, String pkg) {
        return packages(c).contains(pkg);
    }

    public static void trust(Context c, String pkg, String label) {
        if (pkg == null || pkg.length() == 0) return;
        Set<String> set = packages(c);
        set.add(pkg);
        prefs(c).edit().putStringSet(KEY_SET, set)
                .putString(KEY_LABEL + pkg, label == null ? pkg : label).apply();
    }

    public static void untrust(Context c, String pkg) {
        Set<String> set = packages(c);
        set.remove(pkg);
        prefs(c).edit().putStringSet(KEY_SET, set).remove(KEY_LABEL + pkg).apply();
    }

    public static void clear(Context c) {
        prefs(c).edit().clear().apply();
    }

    public static List<Entry> entries(Context c) {
        List<Entry> list = new ArrayList<>();
        PackageManager pm = c.getPackageManager();
        for (String pkg : packages(c)) {
            Entry e = new Entry();
            e.pkg = pkg;
            String label = prefs(c).getString(KEY_LABEL + pkg, null);
            if (label == null) {
                try { label = String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0))); }
                catch (Throwable ignored) { label = pkg; }
            }
            e.label = label;
            list.add(e);
        }
        Collections.sort(list, (a, b) -> a.label.compareToIgnoreCase(b.label));
        return list;
    }
}
