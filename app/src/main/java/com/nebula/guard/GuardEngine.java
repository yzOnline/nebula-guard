package com.nebula.guard;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.ProxyInfo;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.provider.Settings;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** 本地体检、行为查杀、Root 状态与网络信息。全部在本机完成，不上传数据。 */
public final class GuardEngine {

    public interface Progress { void onProgress(int percent, String stage); }

    public static final class RiskApp {
        public String label;
        public String pkg;
        public int points;
        public String reason;
        public boolean system;
        public int sensitive;
    }

    public static final class Report {
        public int score = 100;
        public String title = "设备状态良好";
        public String subtitle = "未发现需要立即处理的风险";
        public int appCount;
        public int riskCount;
        public int permissionApps;
        public int accessibilityApps;
        public int sideloadApps;
        public boolean root;
        public boolean magisk;
        public boolean vpn;
        public boolean proxy;
        public boolean adb;
        public boolean developer;
        public boolean outdatedPatch;
        public String rootDetail = "未检测到 Root";
        public String magiskVersion = "";
        public String networkType = "未知";
        public String dns = "未知";
        public String proxyText = "未设置";
        public long latency = -1;
        public long cacheBytes;
        public long totalBytes;
        public long freeBytes;
        public String patch = "未知";
        public int trustedCount;
        public int deepApps;
        public int deepFindings;
        public boolean deep;
        public int scanMode;
        public SelfCheck.Result selfCheck;
        public boolean selfChecked;
        public long durationMs;
        public List<String> modules = new ArrayList<>();
        public List<RiskApp> risks = new ArrayList<>();
    }

    private final Context ctx;

    public GuardEngine(Context ctx) { this.ctx = ctx.getApplicationContext(); }

    public Report scan(Progress cb) {
        return scan(cb, ScanSettings.MODE_NORMAL, Collections.emptySet());
    }

    public Report scan(Progress cb, boolean deep, Set<String> trusted) {
        return scan(cb, deep ? ScanSettings.MODE_FULL : ScanSettings.MODE_NORMAL, trusted);
    }

    /**
     * @param mode    紧急 / 强力驱动普通 / 全方位防护自检
     * @param trusted 用户明确信任的包名，扫描时跳过
     */
    public Report scan(Progress cb, int mode, Set<String> trusted) {
        boolean deep = mode == ScanSettings.MODE_FULL;
        boolean emergency = mode == ScanSettings.MODE_EMERGENCY;
        long started = System.currentTimeMillis();
        Report r = new Report();
        r.deep = deep;
        r.scanMode = mode;
        PackageManager pm = ctx.getPackageManager();
        List<ApplicationInfo> apps = pm.getInstalledApplications(PackageManager.GET_META_DATA);
        r.appCount = apps.size();
        if (cb != null) cb.onProgress(4, emergency ? "紧急读取高风险项" : "读取应用清单");

        Set<String> accessibility = accessibilityPackages(pm);
        int total = Math.max(1, apps.size());
        List<RiskApp> all = new ArrayList<>();
        int trustedCount = 0;
        for (int i = 0; i < apps.size(); i++) {
            ApplicationInfo ai = apps.get(i);
            boolean system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            if (system) continue;
            if (trusted != null && trusted.contains(ai.packageName)) {
                trustedCount++;
                continue;
            }
            RiskApp risk = assess(pm, ai, false, accessibility.contains(ai.packageName));
            if (risk.sensitive >= 2) r.permissionApps++;
            if (risk.points > 0 && (!emergency || risk.points >= 10)) {
                all.add(risk);
                if (risk.points >= 10) r.sideloadApps++;
            }
            if (cb != null && i % 12 == 0) cb.onProgress(5 + (int) (25.0 * i / total),
                    (emergency ? "紧急筛查 " : "行为查杀 ") + (i + 1) + "/" + apps.size());
        }
        r.accessibilityApps = accessibility.size();
        r.trustedCount = trustedCount;
        r.risks = all;
        r.riskCount = all.size();
        if (cb != null) cb.onProgress(32, "检查 Root 与系统状态");

        RootInfo root = rootInfo();
        r.root = root.ok;
        r.magisk = root.magisk;
        r.magiskVersion = root.version;
        r.rootDetail = root.detail;
        r.modules = root.modules;

        boolean adb = false, dev = false;
        try { adb = Settings.Global.getInt(ctx.getContentResolver(), Settings.Global.ADB_ENABLED, 0) == 1; } catch (Throwable ignored) {}
        try { dev = Settings.Global.getInt(ctx.getContentResolver(), Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1; } catch (Throwable ignored) {}
        r.adb = adb; r.developer = dev;

        r.patch = Build.VERSION.SECURITY_PATCH == null ? "未知" : Build.VERSION.SECURITY_PATCH;
        r.outdatedPatch = patchOld(r.patch);

        if (cb != null) cb.onProgress(55, "检查网络环境");
        networkInfo(r, emergency);

        if (cb != null) cb.onProgress(72, "计算存储占用");
        storageInfo(r);

        if (deep) {
            if (cb != null) cb.onProgress(76, "读取本地哈希库");
            Set<String> hashes = Collections.emptySet();
            try { hashes = HashLibrary.load(ctx); } catch (Throwable ignored) {}
            if (cb != null) cb.onProgress(78, "深度扫描 APK 结构");
            ApkScanEngine.Result ar = ApkScanEngine.scan(ctx, hashes, trusted, (p, s) -> {
                if (cb != null) cb.onProgress(78 + Math.min(17, p * 17 / 100), s);
            });
            r.deepApps = ar.appCount;
            Map<String, RiskApp> byPkg = new HashMap<>();
            for (RiskApp ra : all) byPkg.put(ra.pkg, ra);
            int added = 0;
            for (ApkScanEngine.AppFinding f : ar.findings) {
                if (trusted != null && trusted.contains(f.pkg)) continue;
                RiskApp old = byPkg.get(f.pkg);
                if (old != null) {
                    old.points = Math.max(old.points, Math.min(30, f.score));
                    if (f.reason != null && f.reason.length() > 0
                            && !old.reason.contains(f.reason)) {
                        old.reason = old.reason.length() == 0 ? "深度：" + f.reason
                                : old.reason + " · 深度：" + f.reason;
                    }
                } else {
                    RiskApp ra = new RiskApp();
                    ra.label = f.label;
                    ra.pkg = f.pkg;
                    ra.points = Math.min(30, Math.max(8, f.score));
                    ra.reason = "深度：" + (f.reason == null ? "APK 结构异常" : f.reason);
                    ra.system = false;
                    all.add(ra);
                    byPkg.put(ra.pkg, ra);
                    added++;
                }
            }
            r.deepFindings = added;
            r.trustedCount = trustedCount;
            r.riskCount = all.size();
            if (cb != null) cb.onProgress(96, "汇总深度结果");
        }

        if (deep) {
            if (cb != null) cb.onProgress(97, "检查星云安全自身");
            r.selfCheck = SelfCheck.run(ctx, r);
            r.selfChecked = true;
        }

        Collections.sort(all, (a, b) -> Integer.compare(b.points, a.points));
        r.risks = all;
        r.riskCount = all.size();

        if (r.root) r.score -= 6;
        if (r.adb) r.score -= 4;
        if (r.developer) r.score -= 2;
        if (r.outdatedPatch) r.score -= 5;
        r.score -= Math.min(30, r.risks.size() * 3);
        r.score -= Math.min(10, r.sideloadApps);
        r.score = Math.max(28, Math.min(100, r.score));

        if (emergency) {
            if (r.risks.isEmpty()) {
                r.title = "紧急模式未发现高风险";
                r.subtitle = "中低风险项已折叠，可切到普通模式查看完整清单";
            } else {
                r.subtitle = "紧急模式只显示高风险项，建议优先处理";
            }
        } else if (r.score >= 90) {
            r.title = "设备状态良好";
            r.subtitle = deep ? "全方位防护自检完成，未发现需要立即处理的项目"
                    : "本地防护已就绪，没有需要立即处理的项目";
        } else if (r.score >= 75) { r.title = "有少量风险"; r.subtitle = "建议查看权限与网络设置"; }
        else if (r.score >= 60) { r.title = "需要关注"; r.subtitle = "发现多项风险，建议逐项处理"; }
        else { r.title = "风险较高"; r.subtitle = "请优先检查高风险应用与 Root 权限"; }

        r.durationMs = System.currentTimeMillis() - started;
        if (cb != null) cb.onProgress(100, "体检完成");
        return r;
    }

    private RiskApp assess(PackageManager pm, ApplicationInfo ai, boolean system, boolean accessibility) {
        RiskApp r = new RiskApp();
        r.label = String.valueOf(pm.getApplicationLabel(ai));
        r.pkg = ai.packageName;
        r.system = system;
        List<String> reasons = new ArrayList<>();

        if (!system && (ai.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            r.points += 5; reasons.add("调试版应用");
        }
        if (!system && (ai.flags & ApplicationInfo.FLAG_TEST_ONLY) != 0) {
            r.points += 4; reasons.add("测试包");
        }
        if (accessibility) {
            r.points += 7; reasons.add("无障碍服务");
        }

        boolean unknownInstaller = false;
        try {
            String installer = null;
            if (Build.VERSION.SDK_INT >= 30) {
                installer = pm.getInstallSourceInfo(ai.packageName).getInstallingPackageName();
            } else {
                installer = pm.getInstallerPackageName(ai.packageName);
            }
            unknownInstaller = !system && installer == null;
        } catch (Throwable ignored) {}

        boolean installPkgs = false, overlay = false, sms = false, allFiles = false;
        int high = 0;
        try {
            PackageInfo pi = pm.getPackageInfo(ai.packageName, PackageManager.GET_PERMISSIONS);
            if (pi.requestedPermissions != null) {
                Set<String> dangerous = new HashSet<>(Arrays.asList(
                        "android.permission.READ_SMS", "android.permission.RECEIVE_SMS",
                        "android.permission.SEND_SMS", "android.permission.CALL_PHONE",
                        "android.permission.READ_CONTACTS", "android.permission.RECORD_AUDIO",
                        "android.permission.CAMERA", "android.permission.ACCESS_FINE_LOCATION",
                        "android.permission.READ_CALL_LOG", "android.permission.MANAGE_EXTERNAL_STORAGE",
                        "android.permission.REQUEST_INSTALL_PACKAGES",
                        "android.permission.SYSTEM_ALERT_WINDOW"));
                for (String perm : pi.requestedPermissions) {
                    if (dangerous.contains(perm)) high++;
                    if (perm.endsWith("REQUEST_INSTALL_PACKAGES")) installPkgs = true;
                    if (perm.endsWith("SYSTEM_ALERT_WINDOW")) overlay = true;
                    if (perm.endsWith("READ_SMS") || perm.endsWith("RECEIVE_SMS") || perm.endsWith("SEND_SMS")) sms = true;
                    if (perm.endsWith("MANAGE_EXTERNAL_STORAGE")) allFiles = true;
                }
                // 只有“权限多 + 具备高风险能力”才提示，避免把普通社交/相机应用误判为可疑
                if (high >= 4 && (installPkgs || overlay || sms || allFiles)) {
                    r.points += 5;
                    reasons.add(high + " 项敏感权限");
                }
            }
        } catch (Throwable ignored) {}
        r.sensitive = high;

        if (unknownInstaller && (installPkgs || overlay || sms)) {
            r.points += 4;
            reasons.add("来源未知 + 高风险权限");
        }

        r.reason = join(reasons);
        return r;
    }

    private static String join(List<String> list) {
        StringBuilder sb = new StringBuilder();
        for (String s : list) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(s);
        }
        return sb.toString();
    }

    private Set<String> accessibilityPackages(PackageManager pm) {
        Set<String> set = new HashSet<>();
        try {
            for (android.content.pm.ResolveInfo ri : pm.queryIntentServices(
                    new android.content.Intent("android.accessibilityservice.AccessibilityService"), 0)) {
                if (ri.serviceInfo != null) set.add(ri.serviceInfo.packageName);
            }
        } catch (Throwable ignored) {}
        return set;
    }

    private static final class RootInfo {
        boolean ok, magisk;
        String version = "";
        String detail = "";
        List<String> modules = new ArrayList<>();
    }

    private RootInfo rootInfo() {
        RootInfo r = new RootInfo();
        String which = exec(new String[]{"sh", "-c", "which su 2>/dev/null || command -v su 2>/dev/null"}, 4000);
        boolean hasSu = (which != null && which.trim().length() > 0)
                || new File("/system/bin/su").exists()
                || new File("/system/xbin/su").exists()
                || new File("/sbin/su").exists()
                || new File("/su/bin/su").exists()
                || new File("/debug_ramdisk/su").exists();
        if (!hasSu) { r.detail = "未检测到 su"; return r; }

        String id = exec(new String[]{"su", "-c", "id"}, 7000);
        if (id == null || !id.contains("uid=0")) {
            r.detail = "su 存在，但未获得授权";
            return r;
        }
        r.ok = true;
        r.detail = "Root 已授权";

        String ver = exec(new String[]{"su", "-c", "magisk -V"}, 6000);
        if (ver != null && ver.trim().length() > 0 && !ver.toLowerCase(Locale.ROOT).contains("not found")) {
            r.magisk = true;
            r.version = ver.trim();
        }
        String mods = exec(new String[]{"su", "-c", "ls /data/adb/modules 2>/dev/null"}, 6000);
        if (mods != null) {
            for (String line : mods.split("\\n")) {
                String s = line.trim();
                if (s.length() > 0 && !s.equals(".") && !s.equals("..")) r.modules.add(s);
            }
        }
        r.detail = r.magisk ? "Root 已授权 · Magisk " + r.version : "Root 已授权 · 非 Magisk 或未提供版本";
        return r;
    }

    private static String exec(String[] cmd, int timeoutMs) {
        Process p = null;
        final StringBuilder out = new StringBuilder();
        try {
            p = Runtime.getRuntime().exec(cmd);
            final Process fp = p;
            Thread reader = new Thread(() -> {
                try (BufferedReader br = new BufferedReader(new InputStreamReader(fp.getInputStream()))) {
                    String line;
                    while ((line = br.readLine()) != null) out.append(line).append('\n');
                } catch (Throwable ignored) {}
            });
            reader.setDaemon(true);
            reader.start();
            long deadline = System.currentTimeMillis() + timeoutMs;
            while (System.currentTimeMillis() < deadline) {
                try {
                    p.exitValue();
                    break;
                } catch (IllegalThreadStateException alive) {
                    try { Thread.sleep(50); } catch (InterruptedException ie) { break; }
                }
            }
            reader.join(1200);
            return out.toString();
        } catch (Throwable t) {
            return null;
        } finally {
            if (p != null) { try { p.destroy(); } catch (Throwable ignored) {} }
        }
    }

    private void networkInfo(Report r) { networkInfo(r, false); }

    private void networkInfo(Report r, boolean skipLatency) {
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n = cm == null ? null : cm.getActiveNetwork();
            if (n != null) {
                NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                LinkProperties lp = cm.getLinkProperties(n);
                if (nc != null) {
                    r.vpn = nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
                    if (nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) r.networkType = "Wi-Fi";
                    else if (nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) r.networkType = "移动数据";
                    else if (nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) r.networkType = "以太网";
                    else if (r.vpn) r.networkType = "VPN";
                }
                if (lp != null) {
                    ProxyInfo proxy = lp.getHttpProxy();
                    if (proxy != null) { r.proxy = true; r.proxyText = proxy.getHost() + ":" + proxy.getPort(); }
                    List<InetAddress> dns = lp.getDnsServers();
                    if (dns != null && !dns.isEmpty()) {
                        StringBuilder sb = new StringBuilder();
                        for (int i = 0; i < Math.min(2, dns.size()); i++) {
                            if (i > 0) sb.append("  ");
                            sb.append(dns.get(i).getHostAddress());
                        }
                        r.dns = sb.toString();
                    }
                }
            }
            if (r.dns.equals("未知")) r.dns = "系统默认";
        } catch (Throwable ignored) {}
        if (!skipLatency) r.latency = latency();
    }

    private long latency() {
        long t0 = System.nanoTime();
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("www.baidu.com", 443), 4000);
            return Math.max(1, (System.nanoTime() - t0) / 1000000L);
        } catch (Throwable t) {
            try { InetAddress.getByName("223.5.5.5"); return Math.max(1, (System.nanoTime() - t0) / 1000000L); }
            catch (Throwable ignored) { return -1; }
        }
    }

    private void storageInfo(Report r) {
        try {
            StatFs sf = new StatFs(Environment.getDataDirectory().getAbsolutePath());
            r.totalBytes = sf.getTotalBytes();
            r.freeBytes = sf.getAvailableBytes();
        } catch (Throwable ignored) {}
        r.cacheBytes = dirSize(ctx.getCacheDir()) + dirSize(ctx.getExternalCacheDir());
    }

    public long cleanSafeCache() {
        long before = dirSize(ctx.getCacheDir()) + dirSize(ctx.getExternalCacheDir());
        deleteChildren(ctx.getCacheDir());
        deleteChildren(ctx.getExternalCacheDir());
        long after = dirSize(ctx.getCacheDir()) + dirSize(ctx.getExternalCacheDir());
        return Math.max(0, before - after);
    }

    private static long dirSize(File f) {
        if (f == null || !f.exists()) return 0;
        if (f.isFile()) return f.length();
        long total = 0;
        File[] list = f.listFiles();
        if (list != null) for (File c : list) total += dirSize(c);
        return total;
    }

    private static void deleteChildren(File dir) {
        if (dir == null || !dir.exists()) return;
        File[] list = dir.listFiles();
        if (list == null) return;
        for (File f : list) {
            try {
                if (f.isDirectory()) deleteTree(f); else f.delete();
            } catch (Throwable ignored) {}
        }
    }

    private static void deleteTree(File f) {
        File[] list = f.listFiles();
        if (list != null) for (File c : list) deleteTree(c);
        f.delete();
    }

    private static boolean patchOld(String p) {
        try {
            Date d = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(p);
            return d != null && (System.currentTimeMillis() - d.getTime()) > 180L * 24 * 60 * 60 * 1000;
        } catch (Throwable ignored) { return false; }
    }

    public static String bytes(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024L * 1024) return String.format(Locale.CHINA, "%.1f KB", b / 1024f);
        if (b < 1024L * 1024 * 1024) return String.format(Locale.CHINA, "%.1f MB", b / 1024f / 1024f);
        return String.format(Locale.CHINA, "%.1f GB", b / 1024f / 1024f / 1024f);
    }
}
