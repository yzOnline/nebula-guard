package com.nebula.guard;

import android.content.Context;
import android.content.SharedPreferences;

/** 扫描偏好：深度模式与启动自动体检。 */
public final class ScanSettings {

    private static final String PREFS = "nebula_scan_settings";
    private static final String KEY_DEEP = "deep";
    private static final String KEY_AUTO = "auto";

    private ScanSettings() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean deep(Context c) {
        return prefs(c).getBoolean(KEY_DEEP, false);
    }

    public static void setDeep(Context c, boolean value) {
        prefs(c).edit().putBoolean(KEY_DEEP, value).apply();
    }

    public static boolean auto(Context c) {
        return prefs(c).getBoolean(KEY_AUTO, true);
    }

    public static void setAuto(Context c, boolean value) {
        prefs(c).edit().putBoolean(KEY_AUTO, value).apply();
    }
}
