package com.nebula.guard;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;

import java.io.File;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 星云安全自身完整性自检与小范围修复。只处理本应用状态，不碰其他应用数据。 */
public final class SelfCheck {

    public static final int PASS = 0;
    public static final int WARN = 1;
    public static final int FAIL = 2;

    /** Release 证书 SHA-256，与 keystore/nebula-release.jks 对应。 */
    private static final String EXPECTED_CERT =
            "e413e4c2039ba5bfef41b26caaa5f96807f5b2b7c48327f1030cea5285a237d5";

    public static final class Item {
        public String title;
        public String detail;
        public int state;
    }

    public static final class Result {
        public List<Item> items = new ArrayList<>();
        public int pass;
        public int warn;
        public int fail;
        public long cacheBytes;
        public int orphanTrust;
        public String certSha = "未知";
        public long checkedAt;
    }

    public static final class RepairResult {
        public long freedBytes;
        public int removedTrust;
        public int compactedHistory;
    }

    private SelfCheck() {}

    public static Result run(Context c, GuardEngine.Report report) {
        Result r = new Result();
        PackageManager pm = c.getPackageManager();
        String pkg = c.getPackageName();

        String cert = certSha(pm, pkg);
        r.certSha = cert == null ? "未知" : cert;
        if (EXPECTED_CERT.equalsIgnoreCase(cert)) {
            add(r, "自身签名", "证书 SHA-256 与 Release 证书一致", PASS);
        } else {
            add(r, "自身签名", "证书与 Release 不一致，可能不是正式包", FAIL);
        }

        String source = c.getApplicationInfo().sourceDir;
        File apk = source == null ? null : new File(source);
        if (apk != null && apk.isFile() && apk.length() > 0) {
            add(r, "APK 文件", "可读取 · " + GuardEngine.bytes(apk.length()), PASS);
        } else {
            add(r, "APK 文件", "安装包路径不可读，建议重新安装", FAIL);
        }

        String version = "";
        long code = 0;
        try {
            PackageInfo pi = pm.getPackageInfo(pkg, 0);
            version = pi.versionName;
            code = android.os.Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        } catch (Throwable ignored) {}
        boolean versionOk = version != null && version.equals(BuildConfig.VERSION_NAME)
                && code == BuildConfig.VERSION_CODE;
        if (versionOk) {
            add(r, "版本一致性", "清单 " + version + " / 构建 " + BuildConfig.VERSION_NAME, PASS);
        } else {
            add(r, "版本一致性", "清单 " + (version == null ? "未知" : version)
                    + " / 构建 " + BuildConfig.VERSION_NAME + "，版本不匹配", FAIL);
        }

        int hashes = HashLibrary.count(c);
        if (hashes > 0) add(r, "本地哈希库", hashes + " 条 SHA-256", PASS);
        else add(r, "本地哈希库", "未导入哈希，深度扫描只能做结构判断", WARN);

        int orphan = 0;
        for (TrustStore.Entry e : TrustStore.entries(c)) {
            try { pm.getApplicationInfo(e.pkg, 0); }
            catch (Throwable ignored) { orphan++; }
        }
        r.orphanTrust = orphan;
        if (orphan == 0) add(r, "可信引用", "可信应用均仍安装", PASS);
        else add(r, "可信引用", orphan + " 个可信应用已卸载，可一键清理", WARN);

        int mode = ScanSettings.rawMode(c);
        if (mode >= ScanSettings.MODE_EMERGENCY && mode <= ScanSettings.MODE_FULL) {
            add(r, "扫描配置", "模式 " + modeName(mode) + " · 自动体检 " + (ScanSettings.auto(c) ? "开" : "关"), PASS);
        } else {
            add(r, "扫描配置", "模式值 " + mode + " 异常，可一键修复为普通模式", FAIL);
        }

        r.cacheBytes = size(c.getCacheDir());
        add(r, "本应用缓存", r.cacheBytes == 0 ? "无需清理" : GuardEngine.bytes(r.cacheBytes) + "，可一键清理",
                r.cacheBytes > 20L * 1024 * 1024 ? WARN : PASS);

        if (report == null || !report.root) {
            add(r, "Root 暴露面", "未检测到 Root，普通应用无法静默读取其他应用数据", PASS);
        } else {
            add(r, "Root 暴露面", "已 Root，模块与全局权限会扩大攻击面", WARN);
        }

        r.checkedAt = System.currentTimeMillis();
        return r;
    }

    public static RepairResult repair(Context c) {
        RepairResult rr = new RepairResult();
        rr.freedBytes = new GuardEngine(c).cleanSafeCache();

        PackageManager pm = c.getPackageManager();
        for (TrustStore.Entry e : TrustStore.entries(c)) {
            try { pm.getApplicationInfo(e.pkg, 0); }
            catch (Throwable ignored) {
                TrustStore.untrust(c, e.pkg);
                rr.removedTrust++;
            }
        }

        rr.compactedHistory = ScanHistory.prune(c);
        int mode = ScanSettings.rawMode(c);
        if (mode < ScanSettings.MODE_EMERGENCY || mode > ScanSettings.MODE_FULL) {
            ScanSettings.setMode(c, ScanSettings.MODE_NORMAL);
        }
        return rr;
    }

    public static String modeName(int mode) {
        if (mode == ScanSettings.MODE_EMERGENCY) return "紧急模式";
        if (mode == ScanSettings.MODE_FULL) return "全方位防护自检";
        return "强力驱动普通模式";
    }

    private static void add(Result r, String title, String detail, int state) {
        Item it = new Item();
        it.title = title;
        it.detail = detail;
        it.state = state;
        r.items.add(it);
        if (state == PASS) r.pass++;
        else if (state == WARN) r.warn++;
        else r.fail++;
    }

    private static String certSha(PackageManager pm, String pkg) {
        try {
            PackageInfo pi;
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                pi = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES);
                Signature[] sigs = pi.signingInfo == null ? null : pi.signingInfo.getApkContentsSigners();
                if (sigs != null && sigs.length > 0) return sha(sigs[0].toByteArray());
            } else {
                pi = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES);
                if (pi.signatures != null && pi.signatures.length > 0) return sha(pi.signatures[0].toByteArray());
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static String sha(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(data);
            StringBuilder sb = new StringBuilder(d.length * 2);
            for (byte b : d) sb.append(String.format(Locale.ROOT, "%02x", b));
            return sb.toString();
        } catch (Throwable t) { return null; }
    }

    private static long size(File f) {
        if (f == null || !f.exists()) return 0;
        if (f.isFile()) return f.length();
        long total = 0;
        File[] list = f.listFiles();
        if (list != null) for (File child : list) total += size(child);
        return total;
    }
}
