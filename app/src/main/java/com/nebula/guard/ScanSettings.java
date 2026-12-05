package com.nebula.guard;

import android.content.Context;
import android.content.SharedPreferences;

/** 扫描偏好：三档模式与启动自动体检。 */
public final class ScanSettings {

    public static final int MODE_EMERGENCY = 0;
    public static final int MODE_NORMAL = 1;
    public static final int MODE_FULL = 2;

    private static final String PREFS = "nebula_scan_settings";
    private static final String KEY_MODE = "mode";
    private static final String KEY_AUTO = "auto";

    private ScanSettings() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static int mode(Context c) {
        int mode = rawMode(c);
        return mode < MODE_EMERGENCY || mode > MODE_FULL ? MODE_NORMAL : mode;
    }

    /** 不做回退，供自检识别配置里残留的非法值。 */
    public static int rawMode(Context c) {
        return prefs(c).getInt(KEY_MODE, MODE_NORMAL);
    }

    public static void setMode(Context c, int mode) {
        if (mode < MODE_EMERGENCY || mode > MODE_FULL) mode = MODE_NORMAL;
        prefs(c).edit().putInt(KEY_MODE, mode).apply();
    }

    public static boolean deep(Context c) {
        return mode(c) == MODE_FULL;
    }

    public static void setDeep(Context c, boolean value) {
        setMode(c, value ? MODE_FULL : MODE_NORMAL);
    }

    public static boolean auto(Context c) {
        return prefs(c).getBoolean(KEY_AUTO, true);
    }

    public static void setAuto(Context c, boolean value) {
        prefs(c).edit().putBoolean(KEY_AUTO, value).apply();
    }
}
