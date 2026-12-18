package com.nebula.guard;

import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 高危权限审计：统计本机哪些应用实际持有敏感权限，
 * 找出"权限堆叠"的应用。全部在本机完成，不上传任何数据。
 */
public final class PermissionAudit {

    public static final class Item {
        public String label;      // 中文名
        public String perm;       // 权限名
        public String risk;       // 高 / 中
        public String note;       // 一句话说明
        public int count;         // 持有应用数（不含系统应用）
        public int systemCount;   // 系统应用数
        public int special;       // 0 普通权限 1 无障碍 2 悬浮窗 3 设备管理员 4 使用情况
        public final List<String> apps = new ArrayList<>();
    }

    public static final class Report {
        public int score = 100;
        public int holders;                 // 持有 3 项以上敏感权限的应用数
        public int totalGranted;            // 敏感权限授权条目总数
        public final List<Item> items = new ArrayList<>();
        public final List<String> stacked = new ArrayList<>(); // 权限堆叠应用名
        public boolean accessibilityAbnormal;
        public int accessibilityCount;
        public int adminCount;
        public static final Report EMPTY = new Report();
    }

    private static final class Def {
        final String perm, label, risk, note;
        final int special;

        Def(String perm, String label, String risk, String note, int special) {
            this.perm = perm;
            this.label = label;
            this.risk = risk;
            this.note = note;
            this.special = special;
        }
    }

    /** 只统计这三类最容易被滥用的权限，避免清单过长。 */
    private static final Def[] DEFS = {
            new Def("android.permission.READ_SMS", "读取短信", "高", "可读取验证码与银行通知", 0),
            new Def("android.permission.RECEIVE_SMS", "接收短信", "高", "可静默拦截短信", 0),
            new Def("android.permission.READ_CALL_LOG", "读取通话记录", "高", "可还原社交关系", 0),
            new Def("android.permission.CALL_PHONE", "直接拨号", "中", "可在后台拨出电话", 0),
            new Def("android.permission.READ_CONTACTS", "读取通讯录", "高", "可批量导出联系人", 0),
            new Def("android.permission.ACCESS_BACKGROUND_LOCATION", "后台定位", "高", "退到后台仍持续记录位置", 0),
            new Def("android.permission.ACCESS_FINE_LOCATION", "精确定位", "中", "可获得米级位置", 0),
            new Def("android.permission.RECORD_AUDIO", "麦克风", "高", "可后台录音", 0),
            new Def("android.permission.CAMERA", "相机", "中", "可后台拍照", 0),
            new Def("android.permission.READ_PHONE_STATE", "电话状态", "中", "可读取设备标识与通话状态", 0),
            new Def("android.permission.MANAGE_EXTERNAL_STORAGE", "所有文件访问", "高", "可读写全盘文件", 0),
            new Def("android.permission.SYSTEM_ALERT_WINDOW", "悬浮窗", "高", "可覆盖界面诱导点击", 2),
            new Def("android.permission.REQUEST_INSTALL_PACKAGES", "安装应用", "高", "可静默拉起安装包", 0),
            new Def("android.permission.PACKAGE_USAGE_STATS", "使用情况访问", "中", "可统计其他应用使用时长", 4),
            new Def("android.permission.BIND_ACCESSIBILITY_SERVICE", "无障碍服务", "高", "可读取屏幕内容并模拟点击", 1),
            new Def("android.permission.BIND_DEVICE_ADMIN", "设备管理员", "高", "可锁屏、抹除数据", 3),
    };

    private PermissionAudit() {}

    public static Report audit(Context ctx) {
        Report r = new Report();
        PackageManager pm = ctx.getPackageManager();
        List<ApplicationInfo> installed;
        try { installed = pm.getInstalledApplications(PackageManager.GET_META_DATA); }
        catch (Throwable t) { return r; }

        List<String> accPkgs = accessibilityPackages(ctx);
        List<String> adminPkgs = adminPackages(ctx);

        List<String[]> stackCounter = new ArrayList<>();

        for (Def d : DEFS) {
            Item it = new Item();
            it.label = d.label;
            it.perm = d.perm;
            it.risk = d.risk;
            it.note = d.note;
            it.special = d.special;

            if (d.special == 1) {
                it.count = accPkgs.size();
                for (String p : accPkgs) if (it.apps.size() < 6) it.apps.add(labelOf(pm, p));
                r.accessibilityCount = accPkgs.size();
                if (accPkgs.size() > 0) r.accessibilityAbnormal = true;
            } else if (d.special == 3) {
                it.count = adminPkgs.size();
                for (String p : adminPkgs) if (it.apps.size() < 6) it.apps.add(labelOf(pm, p));
                r.adminCount = adminPkgs.size();
            } else {
                for (ApplicationInfo ai : installed) {
                    boolean system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                    int st;
                    try { st = pm.checkPermission(d.perm, ai.packageName); }
                    catch (Throwable t) { st = PackageManager.PERMISSION_DENIED; }
                    if (st != PackageManager.PERMISSION_GRANTED) continue;
                    if (system) {
                        it.systemCount++;
                        continue;
                    }
                    it.count++;
                    if (it.apps.size() < 6) it.apps.add(String.valueOf(ai.loadLabel(pm)));
                    if (d.special == 0 || d.special == 2 || d.special == 4) {
                        stackCounter.add(new String[]{ai.packageName, String.valueOf(ai.loadLabel(pm))});
                    }
                }
            }
            if (it.count > 0) r.items.add(it);
            r.totalGranted += it.count;
        }

        // 统计权限堆叠：同一个应用命中 3 项以上
        java.util.HashMap<String, int[]> per = new java.util.HashMap<>();
        java.util.HashMap<String, String> names = new java.util.HashMap<>();
        for (String[] s : stackCounter) {
            int[] c = per.get(s[0]);
            if (c == null) { c = new int[]{0}; per.put(s[0], c); names.put(s[0], s[1]); }
            c[0]++;
        }
        List<int[]> ignored = new ArrayList<>();
        for (java.util.Map.Entry<String, int[]> e : per.entrySet()) {            if (e.getValue()[0] >= 3) {
                r.holders++;
                if (r.stacked.size() < 8) r.stacked.add(names.get(e.getKey()) + " · " + e.getValue()[0] + " 项");
            }
        }
        Collections.sort(r.stacked);

        Collections.sort(r.items, new Comparator<Item>() {
            @Override public int compare(Item a, Item b) {
                boolean ha = "高".equals(a.risk), hb = "高".equals(b.risk);
                if (ha != hb) return ha ? -1 : 1;
                return b.count - a.count;
            }
        });

        int penalty = 0;
        for (Item it : r.items) {
            int w = "高".equals(it.risk) ? 8 : 4;
            penalty += Math.min(w, 2 + it.count / 2 * 2);
        }
        penalty += r.holders * 3;
        if (r.accessibilityAbnormal) penalty += 6;
        if (r.adminCount > 1) penalty += 4;
        r.score = Math.max(35, 100 - Math.min(60, penalty));
        return r;
    }

    /** 单个应用实际持有哪几项敏感权限，用于应用详情面板。 */
    public static List<String> heldBy(Context ctx, String pkg) {
        List<String> out = new ArrayList<>();
        PackageManager pm = ctx.getPackageManager();
        List<String> acc = accessibilityPackages(ctx);
        List<String> adm = adminPackages(ctx);
        for (Def d : DEFS) {
            if (d.special == 1) {
                if (acc.contains(pkg)) out.add(d.label);
                continue;
            }
            if (d.special == 3) {
                if (adm.contains(pkg)) out.add(d.label);
                continue;
            }
            try {
                if (pm.checkPermission(d.perm, pkg) == PackageManager.PERMISSION_GRANTED) out.add(d.label);
            } catch (Throwable ignored) {}
        }
        return out;
    }

    public static List<String> accessibilityPackages(Context ctx) {
        List<String> out = new ArrayList<>();
        try {
            String enabled = Settings.Secure.getString(ctx.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (TextUtils.isEmpty(enabled)) return out;
            for (String s : enabled.split(":")) {
                if (TextUtils.isEmpty(s) || !s.contains("/")) continue;
                String pkg = s.substring(0, s.indexOf('/'));
                if (!out.contains(pkg)) out.add(pkg);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    public static List<String> adminPackages(Context ctx) {
        List<String> out = new ArrayList<>();
        try {
            DevicePolicyManager dpm = (DevicePolicyManager) ctx.getSystemService(Context.DEVICE_POLICY_SERVICE);
            if (dpm == null) return out;
            for (ComponentName cn : dpm.getActiveAdmins()) {
                if (cn == null) continue;
                if (!out.contains(cn.getPackageName())) out.add(cn.getPackageName());
            }
        } catch (Throwable ignored) {}
        return out;
    }

    private static String labelOf(PackageManager pm, String pkg) {
        try { return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0))); }
        catch (Throwable t) { return pkg; }
    }

    /** 点击某一项时跳转到对应的系统设置页。 */
    public static void openSettings(Context ctx, Item it) {
        String action = Settings.ACTION_APPLICATION_SETTINGS;
        if (it != null) {
            if (it.special == 1) action = Settings.ACTION_ACCESSIBILITY_SETTINGS;
            else if (it.special == 3) action = Settings.ACTION_SECURITY_SETTINGS;
            else if (it.special == 4) action = Settings.ACTION_USAGE_ACCESS_SETTINGS;
            else if ("android.permission.SYSTEM_ALERT_WINDOW".equals(it.perm)) action = Settings.ACTION_MANAGE_OVERLAY_PERMISSION;
            else if ("android.permission.MANAGE_EXTERNAL_STORAGE".equals(it.perm)) action = Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION;
        }
        try {
            android.content.Intent i = new android.content.Intent(action);
            i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Throwable t) {
            ToastHost.show(ctx, "这台设备没有打开该设置页");
        }
    }

    public static String summary(Report r) {
        if (r == null || r.items.isEmpty()) return "未发现持有敏感权限的第三方应用";
        return String.format(Locale.CHINA, "%d 项权限 · %d 次授权 · %d 个堆叠应用",
                r.items.size(), r.totalGranted, r.holders);
    }
}
