package com.nebula.guard;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** APK 结构引擎：只读取已安装 APK 的目录、清单、签名和组件，不执行样本。 */
public final class ApkScanEngine {

    public interface Progress { void onProgress(int percent, String stage); }

    public static final class AppFinding {
        public String label;
        public String pkg;
        public int score;
        public String reason;
        public String sha256;
        public String certSha;
        public String packer;
        public int targetSdk;
        public int exported;
        public boolean hashHit;
        public int baseScore;
        public String baseReason;
    }

    public static final class Result {
        public int appCount;
        public int suspicious;
        public int packers;
        public int hashMatches;
        public int exportedApps;
        public long totalSize;
        public List<AppFinding> findings = new ArrayList<>();
    }

    private static final String[][] PACKERS = {
            {"libjiagu", "360 加固"}, {"libjg", "360 加固"}, {"libshell", "腾讯乐固"},
            {"libmobisec", "阿里加固"}, {"libsecexe", "阿里加固"}, {"libsecmain", "阿里加固"},
            {"libnesec", "网易易盾"}, {"libdexhelper", "DexHelper"}, {"libprotect", "通用壳"},
            {"libbaiduprotect", "百度加固"}, {"libapkprotect", "APKProtect"}, {"libnqshield", "NQ Shield"},
            {"libqihoo", "360 加固"}, {"libtup", "腾讯加固"}, {"libmg", "Bangcle"},
            {"libkwscmm", "金山加固"}, {"libexec.so", "可疑加载器"}, {"libsgmain", "阿里安全"},
            {"libapp-protect", "AppProtect"}, {"libdexloader", "Dex 加载器"}, {"libddog", "DDog"},
            {"libfeifan", "加固壳"}
    };

    private ApkScanEngine() {}

    private static final Map<String, AppFinding> CACHE = new ConcurrentHashMap<>();

    public static Result scan(Context ctx, Set<String> hashLibrary, Progress cb) {
        return scan(ctx, hashLibrary, Collections.emptySet(), cb);
    }

    public static Result scan(Context ctx, Set<String> hashLibrary, Set<String> trusted, Progress cb) {
        Result r = new Result();
        PackageManager pm = ctx.getPackageManager();
        List<ApplicationInfo> apps = pm.getInstalledApplications(PackageManager.GET_META_DATA);
        int total = Math.max(1, apps.size());
        for (int i = 0; i < apps.size(); i++) {
            ApplicationInfo ai = apps.get(i);
            if ((ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
            if (trusted != null && trusted.contains(ai.packageName)) continue;
            if (cb != null && i % 8 == 0) cb.onProgress(2 + (int) (88.0 * i / total), "APK 结构 " + (i + 1) + "/" + apps.size());
            AppFinding f = inspect(ctx, pm, ai, hashLibrary);
            if (f == null) continue;
            r.appCount++;
            r.totalSize += new File(ai.sourceDir).length();
            if (f.packer != null) r.packers++;
            if (f.hashHit) r.hashMatches++;
            if (f.exported >= 15) r.exportedApps++;
            if (f.score >= 8 || f.hashHit) r.findings.add(f);
        }
        r.suspicious = r.findings.size();
        Collections.sort(r.findings, (a, b) -> b.score - a.score);
        if (cb != null) cb.onProgress(100, "引擎完成");
        return r;
    }

    private static AppFinding inspect(Context ctx, PackageManager pm, ApplicationInfo ai, Set<String> hashes) {
        AppFinding f = new AppFinding();
        f.label = String.valueOf(pm.getApplicationLabel(ai));
        f.pkg = ai.packageName;
        f.targetSdk = ai.targetSdkVersion;
        int flags = PackageManager.GET_PERMISSIONS | PackageManager.GET_ACTIVITIES
                | PackageManager.GET_SERVICES | PackageManager.GET_RECEIVERS;
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            flags |= PackageManager.GET_SIGNING_CERTIFICATES;
        } else {
            flags |= PackageManager.GET_SIGNATURES;
        }
        PackageInfo pi;
        try { pi = pm.getPackageInfo(ai.packageName, flags); } catch (Throwable t) { return null; }

        String cacheKey = ai.packageName + ":" + pi.lastUpdateTime + ":" + pi.versionCode
                + ":" + new File(ai.sourceDir).length();
        AppFinding cached = CACHE.get(cacheKey);
        if (cached != null) {
            AppFinding cf = copy(cached);
            applyHash(cf, hashes);
            return cf;
        }

        List<String> reasons = new ArrayList<>();
        int score = 0;
        if ((ai.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) { score += 7; reasons.add("可调试"); }
        if ((ai.flags & ApplicationInfo.FLAG_TEST_ONLY) != 0) { score += 5; reasons.add("测试包"); }
        if (f.targetSdk > 0 && f.targetSdk < 24) { score += 4; reasons.add("目标 SDK 过旧"); }

        f.exported = countExported(pi);
        if (f.exported >= 30) { score += 5; reasons.add(f.exported + " 个导出组件"); }
        else if (f.exported >= 15) { score += 3; reasons.add(f.exported + " 个导出组件"); }

        if (pi.requestedPermissions != null) {
            for (String p : pi.requestedPermissions) {
                if (p.endsWith("BIND_ACCESSIBILITY_SERVICE")) { score += 8; reasons.add("无障碍服务"); }
                else if (p.endsWith("REQUEST_INSTALL_PACKAGES")) { score += 3; reasons.add("可安装应用"); }
                else if (p.endsWith("SYSTEM_ALERT_WINDOW")) { score += 3; reasons.add("悬浮窗"); }
                else if (p.endsWith("MANAGE_EXTERNAL_STORAGE")) { score += 3; reasons.add("全盘文件"); }
                else if (p.endsWith("READ_SMS") || p.endsWith("SEND_SMS") || p.endsWith("RECEIVE_SMS")) { score += 4; reasons.add("短信权限"); }
                else if (p.endsWith("DEVICE_ADMIN_ENABLED")) { score += 4; reasons.add("设备管理员"); }
            }
        }

        int dex = 0, libs = 0, assets = 0;
        String packer = null;
        try (ZipFile zf = new ZipFile(ai.sourceDir)) {
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                String n = e.getName().toLowerCase(Locale.ROOT);
                if (n.matches("classes[0-9]*\\.dex")) dex++;
                if (n.startsWith("lib/") && n.endsWith(".so")) libs++;
                if (n.startsWith("assets/")) assets++;
                if (packer == null) {
                    for (String[] p : PACKERS) if (n.contains(p[0])) { packer = p[1]; break; }
                }
            }
        } catch (Throwable ignored) {}
        f.packer = packer;
        if (packer != null) { score += 10; reasons.add(packer); }
        if (dex >= 3) { score += 2; reasons.add(dex + " 个 DEX"); }
        if (libs > 0 && dex <= 1) reasons.add("含 native 库");

        f.certSha = certSha(pi);
        if (f.certSha == null) { score += 4; reasons.add("未读取到签名"); }

        f.baseScore = score;
        f.baseReason = join(reasons);
        f.sha256 = sha256(new File(ai.sourceDir));
        if (f.sha256 != null && hashes != null && hashes.contains(f.sha256.toLowerCase(Locale.ROOT))) {
            score += 30;
            f.hashHit = true;
            reasons.add("命中本地哈希库");
        }

        f.score = score;
        f.reason = join(reasons);
        if (CACHE.size() > 3000) CACHE.clear();
        CACHE.put(cacheKey, copy(f));
        return f;
    }

    private static void applyHash(AppFinding f, Set<String> hashes) {
        boolean hit = f.sha256 != null && hashes != null
                && hashes.contains(f.sha256.toLowerCase(Locale.ROOT));
        f.hashHit = hit;
        String base = f.baseReason == null ? "" : f.baseReason;
        f.reason = hit ? (base.length() == 0 ? "命中本地哈希库" : base + " · 命中本地哈希库") : base;
        f.score = f.baseScore + (hit ? 30 : 0);
    }

    private static AppFinding copy(AppFinding s) {
        AppFinding f = new AppFinding();
        f.label = s.label;
        f.pkg = s.pkg;
        f.score = s.score;
        f.reason = s.reason;
        f.sha256 = s.sha256;
        f.certSha = s.certSha;
        f.packer = s.packer;
        f.targetSdk = s.targetSdk;
        f.exported = s.exported;
        f.hashHit = s.hashHit;
        f.baseScore = s.baseScore;
        f.baseReason = s.baseReason;
        return f;
    }

    private static int countExported(PackageInfo pi) {
        int n = 0;
        if (pi.activities != null) for (android.content.pm.ActivityInfo a : pi.activities) if (a.exported) n++;
        if (pi.services != null) for (android.content.pm.ServiceInfo s : pi.services) if (s.exported) n++;
        if (pi.receivers != null) for (android.content.pm.ActivityInfo a : pi.receivers) if (a.exported) n++;
        return n;
    }

    private static String certSha(PackageInfo pi) {
        try {
            Signature[] sigs = null;
            if (android.os.Build.VERSION.SDK_INT >= 28 && pi.signingInfo != null) {
                sigs = pi.signingInfo.getApkContentsSigners();
            } else {
                sigs = pi.signatures;
            }
            if (sigs == null || sigs.length == 0) return null;
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(sigs[0].toByteArray());
            return hex(d);
        } catch (Throwable t) { return null; }
    }

    private static String sha256(File f) {
        if (f == null || !f.exists()) return null;
        try (InputStream in = new BufferedInputStream(new FileInputStream(f))) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            return hex(md.digest());
        } catch (Throwable t) { return null; }
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    private static String join(List<String> list) {
        StringBuilder sb = new StringBuilder();
        for (String s : list) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(s);
        }
        return sb.toString();
    }
}
