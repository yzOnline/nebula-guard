package com.nebula.guard;

import android.content.Context;
import android.content.SharedPreferences;

/** 更新检查的本地状态：上次检查时间、用户主动跳过的版本。 */
public final class UpdateStore {

    private static final String P = "ng_update";
    private static final String K_LAST = "last_check";
    private static final String K_SKIP = "skip_tag";
    private static final String K_LAST_SEEN = "last_seen";

    private UpdateStore() {}

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(P, Context.MODE_PRIVATE);
    }

    public static long lastCheck(Context c) {
        return sp(c).getLong(K_LAST, 0);
    }

    public static void markChecked(Context c) {
        sp(c).edit().putLong(K_LAST, System.currentTimeMillis()).apply();
    }

    public static String skipped(Context c) {
        return sp(c).getString(K_SKIP, "");
    }

    public static void skip(Context c, String tag) {
        sp(c).edit().putString(K_SKIP, tag == null ? "" : tag).apply();
    }

    public static void clearSkip(Context c) {
        sp(c).edit().remove(K_SKIP).apply();
    }

    public static String lastSeen(Context c) {
        return sp(c).getString(K_LAST_SEEN, "");
    }

    public static void setLastSeen(Context c, String tag) {
        sp(c).edit().putString(K_LAST_SEEN, tag == null ? "" : tag).apply();
    }

    /** 两天内自动检查过就不再打扰。 */
    public static boolean shouldAutoCheck(Context c) {
        return System.currentTimeMillis() - lastCheck(c) > 2L * 24 * 3600 * 1000;
    }
}
