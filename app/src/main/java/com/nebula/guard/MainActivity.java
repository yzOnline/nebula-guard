package com.nebula.guard;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.Window;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity implements GuardView.Host {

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

        refreshTools();
        runScan(GuardView.HOME, GuardView.HOME);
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
        runScan(GuardView.SCAN, GuardView.SCAN);
    }

    private void runScan(int duringScreen, int afterScreen) {
        if (view.scanning) return;
        view.scanning = true;
        view.scanPct = 0;
        view.scanStage = "准备体检";
        view.screen = duringScreen;
        view.scroll = 0;
        view.invalidate();
        bg.execute(() -> {
            GuardEngine.Report r = engine.scan((percent, stage) -> ui.post(() -> {
                view.scanPct = percent;
                view.scanStage = stage;
                if (view.screen == GuardView.SCAN) view.invalidate();
            }));
            ui.post(() -> {
                view.report = r;
                view.scanning = false;
                if (view.screen == duringScreen) {
                    view.screen = afterScreen;
                    view.scroll = 0;
                }
                view.invalidate();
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
    public void refreshNetwork() { runScan(GuardView.SCAN, GuardView.NETWORK); }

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
    public void setScreen(int screen) { view.screen = screen; view.scroll = 0; view.invalidate(); }
}
