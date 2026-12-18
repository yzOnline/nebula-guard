package com.nebula.guard.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.nebula.guard.BuildConfig;
import com.nebula.guard.CrashGuard;
import com.nebula.guard.GuardEngine;
import com.nebula.guard.ScanHistory;
import com.nebula.guard.ScanSettings;
import com.nebula.guard.TrustStore;
import com.nebula.guard.UpdateChecker;
import com.nebula.guard.UpdateStore;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 外壳：顶部状态条 + 内容区 + 底部导航，页面之间互不干扰。 */
public class MainActivity extends Activity implements Host {

    private static final String[] TAB_NAMES = {"首页", "应用", "隐私", "工具", "我的"};
    private static final String[] TAB_GLYPHS = {"◉", "▤", "⛨", "⛭", "☰"};

    private FrameLayout content;
    private final Page[] pages = new Page[5];
    private final LinearLayout[] navBoxes = new LinearLayout[5];
    private final TextView[] navLabels = new TextView[5];
    private final View[] navDots = new View[5];
    private int current = 0;

    private ExecutorService bg;
    private Handler ui;
    private GuardEngine engine;
    private GuardEngine.Report report;
    private volatile boolean scanning;
    private TextView headerState;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashGuard.install(this);
        bg = Executors.newFixedThreadPool(3);
        ui = new Handler(Looper.getMainLooper());
        engine = new GuardEngine(this);

        Window w = getWindow();
        w.setStatusBarColor(Theme.BG);
        w.setNavigationBarColor(0xFFFFFFFF);
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Theme.BG);
        root.setFitsSystemWindows(true);

        root.addView(buildHeader());
        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(buildNav());
        setContentView(root);

        pages[0] = new HomePage(this);
        pages[1] = new AppsPage(this);
        pages[2] = new PrivacyPage(this);
        pages[3] = new ToolsPage(this);
        pages[4] = new MinePage(this);
        for (Page p : pages) content.addView(p.root());

        openPage(0);

        String crash = CrashGuard.lastCrash(this);
        if (crash != null) {
            ui.postDelayed(() -> toast("上次启动时崩溃过，记录在「我的 · 上次崩溃」"), 1500);
        }
        if (UpdateStore.shouldAutoCheck(this)) ui.postDelayed(() -> checkUpdate(false), 2200);
    }

    private View buildHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(Theme.BG);
        header.setPadding(Theme.dp(this, 20), Theme.dp(this, 14), Theme.dp(this, 20), Theme.dp(this, 10));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView title = Widgets.text(this, "星云安全", 20, Theme.TEXT, true);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        TextView sub = Widgets.text(this, "Nebula Guard · 本机安全控制台", 11.5f, Theme.TEXT_FAINT, false);
        sub.setPadding(0, Theme.dp(this, 2), 0, 0);
        col.addView(title);
        col.addView(sub);
        header.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        headerState = Widgets.chip(this, "未体检", Theme.CARD, Theme.TEXT_SUB);
        headerState.setBackground(Theme.stroke(Theme.CARD, 99, Theme.LINE, 1, this));
        headerState.setPadding(Theme.dp(this, 11), Theme.dp(this, 6), Theme.dp(this, 11), Theme.dp(this, 6));
        header.addView(headerState);
        return header;
    }

    private View buildNav() {
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(0xFFFFFFFF);
        nav.setPadding(Theme.dp(this, 8), Theme.dp(this, 6), Theme.dp(this, 8), Theme.dp(this, 8));
        nav.setElevation(Theme.dp(this, 8));

        for (int i = 0; i < 5; i++) {
            final int idx = i;
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER);
            box.setPadding(0, Theme.dp(this, 6), 0, Theme.dp(this, 6));
            box.setClickable(true);
            Theme.pressable(box);

            View dot = new View(this);
            dot.setBackground(Theme.round(Theme.PRIMARY, 99, this));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Theme.dp(this, 14), Theme.dp(this, 3));
            dlp.bottomMargin = Theme.dp(this, 5);
            box.addView(dot, dlp);
            navDots[i] = dot;

            TextView label = Widgets.text(this, TAB_NAMES[i], 11.5f, Theme.TEXT_FAINT, true);
            label.setGravity(Gravity.CENTER);
            box.addView(label);
            navLabels[i] = label;

            box.setOnClickListener(v -> openPage(idx));
            nav.addView(box, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            navBoxes[i] = box;
        }
        return nav;
    }

    @Override
    public void openPage(int index) {
        if (index < 0 || index >= pages.length) return;
        current = index;
        for (int i = 0; i < pages.length; i++) {
            pages[i].root().setVisibility(i == index ? View.VISIBLE : View.GONE);
            navLabels[i].setTextColor(i == index ? Theme.PRIMARY_DEEP : Theme.TEXT_FAINT);
            navDots[i].setVisibility(i == index ? View.VISIBLE : View.INVISIBLE);
        }
        pages[index].onShow();
    }

    @Override
    public void onBackPressed() {
        if (current != 0) {
            openPage(0);
            return;
        }
        super.onBackPressed();
    }

    @Override
    public void startScan(int mode) {
        if (scanning) { toast("正在体检，等这轮跑完"); return; }
        scanning = true;
        headerState.setText("扫描中");
        headerState.setTextColor(Theme.ORANGE);
        headerState.setBackground(Theme.round(Theme.ORANGE_SOFT, 99, this));
        final HomePage home = (HomePage) pages[0];
        home.onScanStart();
        final int m = mode;
        bg.execute(() -> {
            try {
                GuardEngine.Report r = engine.scan((p, s) -> ui.post(() -> home.onProgress(p, s)), m,
                        TrustStore.packages(this));
                ScanHistory.add(this, r, m);
                ui.post(() -> {
                    report = r;
                    scanning = false;
                    home.onReport(r);
                    markDirty();
                    toast("体检完成 · " + r.score + " 分");
                });
            } catch (Throwable t) {
                ui.post(() -> {
                    scanning = false;
                    home.onScanFailed("扫描出错：" + t.getClass().getSimpleName());
                    markDirty();
                });
            }
        });
    }

    @Override
    public boolean scanning() {
        return scanning;
    }

    @Override
    public GuardEngine.Report report() {
        return report;
    }

    @Override
    public void markDirty() {
        if (report == null) {
            headerState.setText("未体检");
            headerState.setTextColor(Theme.TEXT_SUB);
            headerState.setBackground(Theme.stroke(Theme.CARD, 99, Theme.LINE, 1, this));
            return;
        }
        headerState.setText(report.score + " 分");
        headerState.setTextColor(Theme.scoreColor(report.score));
        int bgColor = report.score >= 90 ? Theme.PRIMARY_SOFT : report.score >= 75 ? Theme.ORANGE_SOFT : Theme.RED_SOFT;
        headerState.setBackground(Theme.round(bgColor, 99, this));
    }

    @Override
    public void runBg(Runnable r) {
        bg.execute(r);
    }

    @Override
    public void runUi(Runnable r) {
        ui.post(r);
    }

    @Override
    public void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void showAppSheet(String pkg, String label) {
        final PackageManager pm = getPackageManager();
        ApplicationInfo ai;
        try { ai = pm.getApplicationInfo(pkg, 0); } catch (Throwable t) { toast("读不到这个应用的信息"); return; }
        String name = label != null ? label : String.valueOf(pm.getApplicationLabel(ai));

        ScrollView scroll = new ScrollView(this);
        LinearLayout box = Widgets.vertical(this);
        box.setPadding(Theme.dp(this, 18), Theme.dp(this, 6), Theme.dp(this, 18), Theme.dp(this, 6));

        box.addView(Widgets.text(this, name, 18, Theme.TEXT, true));
        TextView p = Widgets.text(this, pkg, 11.5f, Theme.TEXT_FAINT, false);
        p.setPadding(0, Theme.dp(this, 3), 0, Theme.dp(this, 6));
        box.addView(p);

        try {
            PackageInfo pi = pm.getPackageInfo(pkg, 0);
            long code = android.os.Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
            box.addView(Widgets.kv(this, "版本", pi.versionName + "（" + code + "）"));
            box.addView(Widgets.kv(this, "targetSdk", String.valueOf(pi.applicationInfo.targetSdkVersion)));
            box.addView(Widgets.kv(this, "安装时间", Fmt.time(pi.firstInstallTime)));
            box.addView(Widgets.kv(this, "更新时间", Fmt.time(pi.lastUpdateTime)));
            box.addView(Widgets.kv(this, "安装包", Fmt.bytes(new java.io.File(pi.applicationInfo.sourceDir).length())));
            box.addView(Widgets.kv(this, "声明权限", String.valueOf(pi.requestedPermissions == null ? 0 : pi.requestedPermissions.length)));
            boolean system = (pi.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            box.addView(Widgets.kv(this, "类型", system ? "系统应用" : "第三方应用"));
        } catch (Throwable ignored) {}

        java.util.List<String> held = com.nebula.guard.PermissionAudit.heldBy(this, pkg);
        if (!held.isEmpty()) {
            LinearLayout heldBox = Widgets.vertical(this);
            heldBox.setBackground(Theme.round(Theme.PURPLE_SOFT, 12, this));
            heldBox.setPadding(Theme.dp(this, 12), Theme.dp(this, 10), Theme.dp(this, 12), Theme.dp(this, 10));
            heldBox.addView(Widgets.text(this, "已持有的敏感权限 · " + held.size() + " 项", 12.5f, Theme.PURPLE, true));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < held.size(); i++) {
                if (i > 0) sb.append(" · ");
                sb.append(held.get(i));
            }
            TextView hv = Widgets.text(this, sb.toString(), 11.5f, Theme.TEXT_SUB, false);
            hv.setPadding(0, Theme.dp(this, 4), 0, 0);
            heldBox.addView(hv);
            box.addView(heldBox, Widgets.lpMatch(10, this));
        }

        GuardEngine.RiskApp risk = null;
        if (report != null) {
            for (GuardEngine.RiskApp ra : report.risks) if (pkg.equals(ra.pkg)) { risk = ra; break; }
        }
        if (risk != null) {
            LinearLayout risky = Widgets.vertical(this);
            risky.setBackground(Theme.round(risk.points >= 20 ? Theme.RED_SOFT : Theme.ORANGE_SOFT, 12, this));
            risky.setPadding(Theme.dp(this, 12), Theme.dp(this, 10), Theme.dp(this, 12), Theme.dp(this, 10));
            risky.addView(Widgets.text(this, "风险分 " + risk.points, 12.5f, risk.points >= 20 ? Theme.RED : Theme.ORANGE, true));
            TextView why = Widgets.text(this, risk.reason == null ? "" : risk.reason, 11.5f,
                    risk.points >= 20 ? Theme.RED : Theme.ORANGE, false);
            why.setPadding(0, Theme.dp(this, 3), 0, 0);
            risky.addView(why);
            box.addView(risky, Widgets.lpMatch(10, this));
        }

        boolean trusted = TrustStore.isTrusted(this, pkg);
        LinearLayout actions = Widgets.horizontal(this);
        actions.setPadding(0, Theme.dp(this, 14), 0, 0);

        TextView trust = Widgets.smallButton(this, trusted ? "取消信任" : "标记信任", trusted ? Theme.RED : Theme.PRIMARY_DEEP);
        trust.setOnClickListener(v -> {
            if (TrustStore.isTrusted(this, pkg)) TrustStore.untrust(this, pkg);
            else TrustStore.trust(this, pkg, name);
            toast(TrustStore.isTrusted(this, pkg) ? "已加入信任，扫描时跳过" : "已移出信任");
            dismissDialog();
            ((AppsPage) pages[1]).onShow();
        });

        TextView settings = Widgets.smallButton(this, "系统设置", Theme.TEXT_SUB);
        settings.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Throwable t) { toast("打不开系统设置"); }
            dismissDialog();
        });

        TextView open = Widgets.smallButton(this, "打开", Theme.TEXT_SUB);
        open.setOnClickListener(v -> {
            Intent i = pm.getLaunchIntentForPackage(pkg);
            if (i == null) { toast("这个应用没有可启动的界面"); return; }
            try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Throwable t) { toast("启动失败"); }
            dismissDialog();
        });

        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.rightMargin = Theme.dp(this, 8);
        actions.addView(trust, alp);
        actions.addView(settings, alp);
        actions.addView(open);
        box.addView(actions);

        scroll.addView(box);
        dialog = new AlertDialog.Builder(this).setView(scroll).setNegativeButton("关闭", null).create();
        dialog.show();
    }

    private AlertDialog dialog;

    private void dismissDialog() {
        if (dialog != null && dialog.isShowing()) dialog.dismiss();
    }

    /** 检查更新：manual=true 时无论结果都回一句，自动检查只在有新版本时弹窗。 */
    public void checkUpdate(boolean manual) {
        if (manual) toast("正在检查更新…");
        bg.execute(() -> {
            UpdateChecker.Release release = null;
            String error = null;
            try { release = UpdateChecker.latest(); }
            catch (Throwable t) { error = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage(); }
            final UpdateChecker.Release r = release;
            final String err = error;
            ui.post(() -> {
                UpdateStore.markChecked(this);
                if (r == null) {
                    if (manual) toast("检查失败：" + err);
                    return;
                }
                UpdateStore.setLastSeen(this, r.tag);
                if (!UpdateChecker.isNewer(r.version(), BuildConfig.VERSION_NAME)) {
                    if (manual) toast("已是最新版本 " + BuildConfig.VERSION_NAME);
                    return;
                }
                if (!manual && r.tag.equals(UpdateStore.skipped(this))) return;
                showUpdateDialog(r);
            });
        });
    }

    private void showUpdateDialog(UpdateChecker.Release r) {
        String notes = r.notes == null ? "" : r.notes.trim();
        if (notes.length() > 900) notes = notes.substring(0, 900) + "…";
        String message = "当前版本：" + BuildConfig.VERSION_NAME
                + "\n新版本：" + r.version()
                + (notes.isEmpty() ? "" : "\n\n" + notes);
        new AlertDialog.Builder(this)
                .setTitle("发现新版本 " + r.version())
                .setMessage(message)
                .setPositiveButton("去下载", (d, w) -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(r.url.isEmpty()
                                ? "https://github.com/yzOnline/nebula-guard/releases/latest" : r.url))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    } catch (Throwable t) { toast("没有可用的浏览器"); }
                })
                .setNegativeButton("以后再说", null)
                .setNeutralButton("跳过此版本", (d, w) -> {
                    UpdateStore.skip(this, r.tag);
                    toast("已跳过 " + r.tag + "，下次手动检查仍会提示");
                })
                .show();
    }

    public String lastCrash() {
        return CrashGuard.lastCrash(this);
    }

    public void clearCrash() {
        CrashGuard.clear(this);
    }

    @Override
    protected void onDestroy() {
        bg.shutdownNow();
        super.onDestroy();
    }
}
