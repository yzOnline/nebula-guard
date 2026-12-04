package com.nebula.guard;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.net.Uri;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** 已安装工具发现与外部应用拉起。只做显式启动，不注入、不读取对方数据。 */
public final class ToolRegistry {

    public static final class Tool {
        public String label;
        public String pkg;
        public String kind;
        public boolean installed;
        public boolean system;
        public Drawable icon;

        public Tool(String label, String pkg, String kind, boolean installed, Drawable icon) {
            this.label = label;
            this.pkg = pkg;
            this.kind = kind;
            this.installed = installed;
            this.icon = icon;
        }
    }

    private static final String[][] KNOWN = {
            {"HttpCanary 小黄鸟", "com.guoshi.httpcanary", "抓包"},
            {"HttpCanary 高级版", "com.guoshi.httpcanary.premium", "抓包"},
            {"ProxyPin", "com.penguinteam.proxypin", "抓包"},
            {"Reqable", "com.reqable.android", "抓包"},
            {"PCAPdroid", "com.emanuelef.remote_capture", "抓包"},
            {"NetKeeper", "com.minhui.networkcapture", "抓包"},
            {"Shizuku", "moe.shizuku.privileged.api", "ADB"},
            {"Scene", "com.omarea.vtools", "Root"},
            {"Magisk", "com.topjohnwu.magisk", "Root"},
            {"KernelSU", "me.weishu.kernelsu", "Root"},
            {"APatch", "me.bmax.apatch", "Root"},
            {"LSPosed", "org.lsposed.manager", "Root"},
            {"MT 管理器", "bin.mt.plus", "Root"}
    };

    private ToolRegistry() {}

    public static List<Tool> discover(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        List<Tool> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        for (String[] k : KNOWN) {
            Drawable icon = null;
            try { icon = pm.getApplicationIcon(k[1]); } catch (Throwable ignored) {}
            boolean installed = icon != null;
            Tool t = new Tool(k[0], k[1], k[2], installed, icon);
            result.add(t);
            seen.add(k[1]);
        }

        List<ApplicationInfo> apps = pm.getInstalledApplications(PackageManager.GET_META_DATA);
        for (ApplicationInfo ai : apps) {
            if (seen.contains(ai.packageName)) continue;
            if (pm.getLaunchIntentForPackage(ai.packageName) == null) continue;
            String label = String.valueOf(ai.loadLabel(pm));
            String low = label.toLowerCase(Locale.ROOT);
            String pkg = ai.packageName.toLowerCase(Locale.ROOT);
            String kind = classify(label, low, pkg);
            if (kind == null) continue;
            Drawable icon = null;
            try { icon = ai.loadIcon(pm); } catch (Throwable ignored) {}
            Tool t = new Tool(label, ai.packageName, kind, true, icon);
            t.system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            result.add(t);
            seen.add(ai.packageName);
        }

        Collections.sort(result, new Comparator<Tool>() {
            @Override public int compare(Tool a, Tool b) {
                if (a.installed != b.installed) return a.installed ? -1 : 1;
                if (!a.kind.equals(b.kind)) return a.kind.compareTo(b.kind);
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        return result;
    }

    private static String classify(String label, String low, String pkg) {
        if (containsAny(low, pkg, "抓包", "网络调试", "弱网", "canary", "reqable", "proxypin", "proxy", "netkeeper", "qnet", "蓝猫", "bluecat", "http", "sniffer", "packet")) return "抓包";
        if (containsAny(low, pkg, "root", "magisk", "kernelsu", "kernel", "scene", "lsposed", "apatch", "模块", "adb", "shizuku", "mt管理器", "mt 管理器")) return "Root";
        return null;
    }

    private static boolean containsAny(String label, String pkg, String... words) {
        for (String w : words) if (label.contains(w) || pkg.contains(w)) return true;
        return false;
    }

    /** 所有可启动应用，用于手动绑定用户记得但名字不确定的工具。 */
    public static List<Tool> allLaunchable(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        List<Tool> list = new ArrayList<>();
        for (ApplicationInfo ai : pm.getInstalledApplications(PackageManager.GET_META_DATA)) {
            if (pm.getLaunchIntentForPackage(ai.packageName) == null) continue;
            Tool t = new Tool(String.valueOf(ai.loadLabel(pm)), ai.packageName, "应用", true, null);
            t.system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            try { t.icon = ai.loadIcon(pm); } catch (Throwable ignored) {}
            list.add(t);
        }
        Collections.sort(list, new Comparator<Tool>() {
            @Override public int compare(Tool a, Tool b) { return a.label.compareToIgnoreCase(b.label); }
        });
        return list;
    }

    public static boolean installed(Context ctx, String pkg) {
        try { return ctx.getPackageManager().getPackageInfo(pkg, 0) != null; }
        catch (Throwable t) { return false; }
    }

    public static void launch(Context ctx, Tool t) {
        Intent i = ctx.getPackageManager().getLaunchIntentForPackage(t.pkg);
        if (i != null) {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            return;
        }
        try {
            Intent market = new Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Uri.encode(t.label)));
            market.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(market);
        } catch (Throwable ignored) {
            ToastHost.show(ctx, "未安装 " + t.label + "，也没有找到应用市场");
        }
    }

    public static void openDetails(Context ctx, String pkg) {
        try {
            Intent i = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + pkg));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Throwable t) { ToastHost.show(ctx, "无法打开应用详情"); }
    }
}
