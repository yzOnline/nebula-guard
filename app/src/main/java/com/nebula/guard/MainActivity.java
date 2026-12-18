package com.nebula.guard;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.Window;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity implements GuardView.Host {

    private static final int REQ_HASH = 41;
    private GuardEngine engine;
    private GuardView view;
    private ExecutorService bg;
    private Handler ui;
    private java.util.List<DeviceInspector.Section> deviceSections;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(0xFFF3F8F5);
        getWindow().setNavigationBarColor(0xFFFFFFFF);
        if (Build.VERSION.SDK_INT >= 23) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }

        engine = new GuardEngine(this);
        ui = new Handler(Looper.getMainLooper());
        bg = Executors.newFixedThreadPool(3);
        view = new GuardView(this, this);
        setContentView(view);

        view.scanMode = ScanSettings.mode(this);
        view.autoScan = ScanSettings.auto(this);
        view.trusted = TrustStore.entries(this);
        view.history = ScanHistory.list(this);
        view.hashCount = HashLibrary.count(this);
        refreshTools();
        if (view.autoScan) runScan(GuardView.HOME, GuardView.HOME, true);
        else {
            view.scanStage = "待体检";
            view.invalidate();
        }
    }

    @Override
    public void onBackPressed() {
        if (view.goBack()) return;
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        bg.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void startScan() {
        if (view.scanning) {
            view.screen = GuardView.SCAN;
            view.invalidate();
            return;
        }
        runScan(GuardView.SCAN, GuardView.SCAN, true);
    }

    private void runScan(int duringScreen, int afterScreen, boolean recordHistory) {
        if (view.scanning) return;
        final int mode = view.scanMode;
        final boolean full = mode == ScanSettings.MODE_FULL;
        final Set<String> trusted = TrustStore.packages(this);
        view.scanning = true;
        view.scanPct = 0;
        view.scanStage = mode == ScanSettings.MODE_EMERGENCY ? "准备紧急筛查" : (full ? "准备全方位自检" : "准备强力驱动扫描");
        view.screen = duringScreen;
        view.scroll = 0;
        view.invalidate();
        bg.execute(() -> {
            GuardEngine.Report r;
            try {
                r = engine.scan((percent, stage) -> ui.post(() -> {
                    view.scanPct = percent;
                    view.scanStage = stage;
                    if (view.screen == GuardView.SCAN) view.invalidate();
                }), mode, trusted);
            } catch (Throwable t) {
                ui.post(() -> {
                    view.scanning = false;
                    view.scanStage = "体检失败";
                    view.invalidate();
                    ToastHost.show(this, "体检失败：" + t.getMessage());
                });
                return;
            }
            final GuardEngine.Report scanned = r;
            ui.post(() -> {
                view.report = scanned;
                view.scanning = false;
                // 普通/紧急扫描不会产生自检结果，保留上一次全方位自检，避免设置页被清空。
                if (scanned.selfCheck != null) {
                    view.selfCheck = scanned.selfCheck;
                }
                if (recordHistory) {
                    ScanHistory.add(this, scanned, mode);
                    view.history = ScanHistory.list(this);
                }
                view.trusted = TrustStore.entries(this);
                if (view.screen == duringScreen) {
                    view.screen = afterScreen;
                    view.scroll = 0;
                }
                view.invalidate();
                if (full && scanned.selfCheck != null) {
                    ToastHost.show(this, "全方位自检：" + scanned.selfCheck.pass + " 通过，"
                            + scanned.selfCheck.warn + " 警告，" + scanned.selfCheck.fail + " 异常");
                }
            });
        });
    }

    @Override
    public void refreshTools() {
        bg.execute(() -> {
            List<ToolRegistry.Tool> list = ToolRegistry.discover(this);
            ui.post(() -> { view.tools = list; view.invalidate(); });
        });
    }

    @Override
    public void loadAllApps() {
        if (view.allApps != null) { view.screen = GuardView.PICKER; view.scroll = 0; view.invalidate(); return; }
        view.screen = GuardView.PICKER;
        view.scroll = 0;
        view.loadingApps = true;
        view.invalidate();
        bg.execute(() -> {
            List<ToolRegistry.Tool> list = ToolRegistry.allLaunchable(this);
            ui.post(() -> { view.allApps = list; view.loadingApps = false; view.invalidate(); });
        });
    }

    @Override
    public void launchTool(ToolRegistry.Tool tool) {
        ToolRegistry.launch(this, tool);
    }

    @Override
    public void openAppDetails(String pkg) {
        ToolRegistry.openDetails(this, pkg);
    }

    @Override
    public void cleanCache() {
        if (view.cleaning) return;
        view.cleaning = true;
        view.invalidate();
        bg.execute(() -> {
            long freed = engine.cleanSafeCache();
            ui.post(() -> {
                view.cleaning = false;
                view.lastFreed = freed;
                if (view.report != null) {
                    view.report.cacheBytes = Math.max(0, view.report.cacheBytes - freed);
                }
                ToastHost.show(this, freed > 0 ? "已清理 " + GuardEngine.bytes(freed) : "没有可清理的本应用缓存");
                view.invalidate();
            });
        });
    }

    @Override
    public void openRootManager() {
        String[] pkgs = {"com.topjohnwu.magisk", "me.weishu.kernelsu", "me.bmax.apatch", "com.omarea.vtools"};
        for (String pkg : pkgs) {
            if (ToolRegistry.installed(this, pkg)) {
                ToolRegistry.Tool t = new ToolRegistry.Tool(pkg, pkg, "Root", true, null);
                ToolRegistry.launch(this, t);
                return;
            }
        }
        ToolRegistry.Tool t = new ToolRegistry.Tool("Magisk", "com.topjohnwu.magisk", "Root", false, null);
        ToolRegistry.launch(this, t);
    }

    @Override
    public void openToolSearch(String kind) {
        String q = "抓包".equals(kind) ? "HttpCanary" : "Magisk";
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://search?q=" + android.net.Uri.encode(q)));
            startActivity(i);
        } catch (Throwable t) {
            ToastHost.show(this, "没有找到应用市场");
        }
    }

    @Override
    public void toast(String text) { ToastHost.show(this, text); }

    @Override
    public void refreshNetwork() { runScan(GuardView.SCAN, GuardView.NETWORK, false); }

    @Override
    public void openDeviceInfo() {
        view.screen = GuardView.DEVICE;
        view.scroll = 0;
        view.loadingDevice = true;
        view.invalidate();
        final GuardEngine.Report snapshot = view.report;
        bg.execute(() -> {
            java.util.List<DeviceInspector.Section> list = DeviceInspector.collect(this, snapshot);
            ui.post(() -> {
                deviceSections = list;
                view.deviceSections = list;
                view.loadingDevice = false;
                if (view.screen == GuardView.DEVICE) view.invalidate();
            });
        });
    }

    @Override
    public void copyDeviceInfo() {
        if (deviceSections == null) { ToastHost.show(this, "设备信息还在读取中"); return; }
        String text = DeviceInspector.toText(deviceSections, view.report);
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("星云安全设备详情", text));
            ToastHost.show(this, "设备详情已复制到剪贴板");
        } catch (Throwable t) {
            ToastHost.show(this, "复制失败");
        }
    }

    @Override
    public void runEngines() {
        if (view.enginesRunning) return;
        view.screen = GuardView.ENGINE;
        view.scroll = 0;
        view.enginesRunning = true;
        view.enginePct = 0;
        view.engineStage = "读取签名库";
        view.invalidate();

        bg.execute(() -> {
            try {
                Set<String> hashes = HashLibrary.load(this);
                ui.post(() -> view.hashCount = hashes.size());

                GuardEngine.Report base = view.report;
                if (base == null) {
                    base = engine.scan((p, s) -> ui.post(() -> {
                        view.enginePct = Math.min(30, 2 + p * 28 / 100);
                        view.engineStage = s;
                        if (view.screen == GuardView.ENGINE) view.invalidate();
                    }), false, TrustStore.packages(this));
                    final GuardEngine.Report scanned = base;
                    ui.post(() -> view.report = scanned);
                }

                ApkScanEngine.Result ar = ApkScanEngine.scan(this, hashes, TrustStore.packages(this), (p, s) -> ui.post(() -> {
                    view.enginePct = Math.min(99, 31 + p * 68 / 100);
                    view.engineStage = s;
                    if (view.screen == GuardView.ENGINE) view.invalidate();
                }));

                ui.post(() -> {
                    view.apkResult = ar;
                    view.hashCount = hashes.size();
                    view.enginesRunning = false;
                    view.enginePct = 100;
                    view.engineStage = "完成";
                    view.invalidate();
                    ToastHost.show(this, "引擎完成：扫描 " + ar.appCount + " 个应用，发现 "
                            + ar.suspicious + " 个结构可疑" + (ar.hashMatches > 0 ? "，" + ar.hashMatches + " 个命中哈希库" : ""));
                });
            } catch (Throwable t) {
                ui.post(() -> {
                    view.enginesRunning = false;
                    view.enginePct = 0;
                    view.engineStage = "失败";
                    view.invalidate();
                    ToastHost.show(this, "引擎运行失败：" + t.getMessage());
                });
            }
        });
    }

    @Override
    public void importHashLibrary() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("text/*");
            startActivityForResult(i, REQ_HASH);
        } catch (Throwable t) {
            ToastHost.show(this, "没有可用的文件选择器");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_HASH || resultCode != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) throw new java.io.IOException("empty");
            int added = HashLibrary.importStream(this, in);
            view.hashCount = HashLibrary.count(this);
            view.invalidate();
            ToastHost.show(this, added > 0 ? "已导入 " + added + " 条 SHA-256" : "没有找到合法的 SHA-256");
        } catch (Throwable t) {
            ToastHost.show(this, "导入失败：" + t.getMessage());
        }
    }

    @Override
    public void trustApp(String pkg, String label) {
        TrustStore.trust(this, pkg, label);
        view.trusted = TrustStore.entries(this);
        if (view.report != null) {
            for (int i = view.report.risks.size() - 1; i >= 0; i--) {
                if (pkg.equals(view.report.risks.get(i).pkg)) view.report.risks.remove(i);
            }
            view.report.riskCount = view.report.risks.size();
            view.report.trustedCount = view.trusted.size();
            view.report.score = Math.min(100, view.report.score + 3);
        }
        ToastHost.show(this, "已信任 " + label + "，后续扫描会跳过");
        view.invalidate();
    }

    @Override
    public void untrustApp(String pkg) {
        TrustStore.untrust(this, pkg);
        view.trusted = TrustStore.entries(this);
        if (view.report != null) view.report.trustedCount = view.trusted.size();
        ToastHost.show(this, "已取消信任，下次体检会重新检查");
        view.invalidate();
    }

    @Override
    public void clearHistory() {
        ScanHistory.clear(this);
        view.history = new java.util.ArrayList<>();
        ToastHost.show(this, "扫描历史已清空");
        view.invalidate();
    }

    @Override
    public void setScanMode(int mode) {
        if (mode < ScanSettings.MODE_EMERGENCY || mode > ScanSettings.MODE_FULL) return;
        view.scanMode = mode;
        ScanSettings.setMode(this, mode);
        ToastHost.show(this, "已切换：" + SelfCheck.modeName(mode) + "，下次体检生效");
        view.invalidate();
    }

    @Override
    public void runSelfCheck() {
        if (view.repairing) return;
        view.repairing = true;
        view.invalidate();
        bg.execute(() -> {
            try {
                SelfCheck.Result r = SelfCheck.run(this, view.report);
                ui.post(() -> {
                    view.selfCheck = r;
                    view.repairing = false;
                    view.invalidate();
                    ToastHost.show(this, "自检：" + r.pass + " 通过，" + r.warn + " 警告，" + r.fail + " 异常");
                });
            } catch (Throwable t) {
                ui.post(() -> {
                    view.repairing = false;
                    view.invalidate();
                    ToastHost.show(this, "自检失败：" + t.getMessage());
                });
            }
        });
    }

    @Override
    public void repairSelf() {
        if (view.repairing) return;
        view.repairing = true;
        view.invalidate();
        bg.execute(() -> {
            try {
                SelfCheck.RepairResult rr = SelfCheck.repair(this);
                SelfCheck.Result r = SelfCheck.run(this, view.report);
                ui.post(() -> {
                    view.selfCheck = r;
                    view.trusted = TrustStore.entries(this);
                    view.history = ScanHistory.list(this);
                    view.repairing = false;
                    view.invalidate();
                    ToastHost.show(this, "修复完成：清理 " + GuardEngine.bytes(rr.freedBytes)
                            + "，移除失效信任 " + rr.removedTrust + " 个，整理历史 " + rr.compactedHistory + " 条");
                });
            } catch (Throwable t) {
                ui.post(() -> {
                    view.repairing = false;
                    view.invalidate();
                    ToastHost.show(this, "修复失败：" + t.getMessage());
                });
            }
        });
    }

    @Override
    public void setAutoScan(boolean auto) {
        view.autoScan = auto;
        ScanSettings.setAuto(this, auto);
        ToastHost.show(this, auto ? "启动时将自动体检" : "已关闭启动自动体检");
        view.invalidate();
    }

    @Override
    public void setScreen(int screen) {
        view.screen = screen;
        view.scroll = 0;
        view.invalidate();
        if (screen == GuardView.PERMISSIONS && view.permissionReport == null && !view.loadingPermissions) {
            view.loadingPermissions = true;
            bg.execute(() -> {
                PermissionAudit.Report r;
                try { r = PermissionAudit.audit(this); }
                catch (Throwable t) { r = PermissionAudit.Report.EMPTY; }
                final PermissionAudit.Report rr = r;
                ui.post(() -> {
                    view.permissionReport = rr;
                    view.loadingPermissions = false;
                    view.invalidate();
                });
            });
        }
    }
}
