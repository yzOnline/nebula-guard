package com.nebula.guard.ui;

import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import com.nebula.guard.GuardEngine;
import com.nebula.guard.ScanHistory;
import com.nebula.guard.ScanSettings;
import com.nebula.guard.TrustStore;

import java.util.List;
import java.util.Locale;

/** 首页：一次体检的全部入口与结果概览。 */
public class HomePage extends Page {

    private ScoreRing ring;
    private TextView stateTitle;
    private TextView stateSub;
    private TextView lastScan;
    private TextView scanBtn;
    private ProgressBar bar;
    private TextView stage;
    private LinearLayout statsRow1;
    private LinearLayout statsRow2;
    private LinearLayout statusChips;
    private LinearLayout riskBox;
    private TextView riskEmpty;
    private TextView riskCountChip;
    private final TextView[] modeChips = new TextView[3];
    private final int[] modeValues = {ScanSettings.MODE_EMERGENCY, ScanSettings.MODE_NORMAL, ScanSettings.MODE_FULL};
    private final String[] modeNames = {"紧急模式", "普通模式", "全方位自检"};
    private int mode;

    public HomePage(MainActivity host) {
        super(host);
        mode = ScanSettings.mode(c);
    }

    @Override
    protected View build() {
        ScrollView scroll = new ScrollView(c);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout col = Widgets.vertical(c);
        col.setPadding(Theme.dp(c, 16), Theme.dp(c, 12), Theme.dp(c, 16), Theme.dp(c, 28));
        scroll.addView(col, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        col.addView(buildHero(), Widgets.lpMatch(0, c));
        col.addView(buildModes(), Widgets.lpMatch(12, c));
        col.addView(buildScanCard(), Widgets.lpMatch(12, c));
        col.addView(Widgets.sectionLabel(c, "概览"), Widgets.lpMatch(4, c));
        col.addView(buildStats(), Widgets.lpMatch(0, c));
        col.addView(buildStatus(), Widgets.lpMatch(12, c));
        col.addView(Widgets.sectionLabel(c, "风险应用"), Widgets.lpMatch(4, c));
        col.addView(buildRisks(), Widgets.lpMatch(0, c));
        col.addView(Widgets.sectionLabel(c, "快捷入口"), Widgets.lpMatch(4, c));
        col.addView(buildShortcuts(), Widgets.lpMatch(0, c));

        GuardEngine.Report r = host.report();
        if (r != null) applyReport(r, false);
        else ring.setIdle();
        return scroll;
    }

    private View buildHero() {
        LinearLayout card = Widgets.card(c);
        LinearLayout row = Widgets.horizontal(c);

        ring = new ScoreRing(c);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(Theme.dp(c, 112), Theme.dp(c, 112));
        ring.setIdle();
        row.addView(ring, rlp);

        LinearLayout info = Widgets.vertical(c);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ilp.leftMargin = Theme.dp(c, 14);
        stateTitle = Widgets.text(c, "尚未体检", 17, Theme.TEXT, true);
        stateSub = Widgets.text(c, "点下面「立即体检」跑一次全机检查", 12.5f, Theme.TEXT_SUB, false);
        stateSub.setPadding(0, Theme.dp(c, 5), 0, 0);
        lastScan = Widgets.text(c, "", 11.5f, Theme.TEXT_FAINT, false);
        lastScan.setPadding(0, Theme.dp(c, 8), 0, 0);
        info.addView(stateTitle);
        info.addView(stateSub);
        info.addView(lastScan);
        row.addView(info, ilp);

        card.addView(row);
        refreshLastScan();
        return card;
    }

    private View buildModes() {
        LinearLayout card = Widgets.card(c);
        LinearLayout head = Widgets.horizontal(c);
        TextView t = Widgets.text(c, "扫描模式", 13.5f, Theme.TEXT, true);
        head.addView(t);
        head.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1f));
        head.addView(Widgets.text(c, "随时切换", 11.5f, Theme.TEXT_FAINT, false));
        card.addView(head);

        LinearLayout row = Widgets.horizontal(c);
        LinearLayout.LayoutParams rlp = Widgets.lpMatch(10, c);
        row.setLayoutParams(rlp);
        String[] hint = {"只看高危", "日常使用", "含自身完整性"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            LinearLayout box = Widgets.vertical(c);
            box.setGravity(Gravity.CENTER);
            box.setPadding(Theme.dp(c, 6), Theme.dp(c, 10), Theme.dp(c, 6), Theme.dp(c, 10));
            TextView name = Widgets.text(c, modeNames[i], 12.5f, Theme.TEXT, true);
            name.setGravity(Gravity.CENTER);
            TextView sub = Widgets.text(c, hint[i], 10.5f, Theme.TEXT_SUB, false);
            sub.setGravity(Gravity.CENTER);
            sub.setPadding(0, Theme.dp(c, 3), 0, 0);
            box.addView(name);
            box.addView(sub);
            box.setClickable(true);
            Theme.pressable(box);
            box.setOnClickListener(v -> selectMode(modeValues[idx]));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) blp.leftMargin = Theme.dp(c, 8);
            row.addView(box, blp);
            modeChips[i] = name;
            box.setTag(name);
        }
        card.addView(row);
        paintModes();
        return card;
    }

    private void selectMode(int value) {
        mode = value;
        ScanSettings.setMode(c, value);
        paintModes();
    }

    private void paintModes() {
        for (int i = 0; i < modeChips.length; i++) {
            boolean on = modeValues[i] == mode;
            View parent = (View) modeChips[i].getParent();
            parent.setBackground(Theme.ripple(on
                    ? Theme.stroke(Theme.PRIMARY_SOFT, 13, Theme.PRIMARY, 1.2f, c)
                    : Theme.stroke(Theme.CARD_SOFT, 13, Theme.LINE, 1, c), 0x220FA97E));
            modeChips[i].setTextColor(on ? Theme.PRIMARY_DEEP : Theme.TEXT);
        }
    }

    private View buildScanCard() {
        LinearLayout card = Widgets.card(c);
        scanBtn = Widgets.button(c, "立即体检", true);
        scanBtn.setOnClickListener(v -> {
            if (host.scanning()) {
                host.toast("正在体检，等这轮跑完");
                return;
            }
            host.startScan(mode);
        });
        card.addView(scanBtn);

        LinearLayout progWrap = Widgets.vertical(c);
        progWrap.setPadding(0, Theme.dp(c, 10), 0, 0);
        bar = Widgets.progressBar(c, Theme.PRIMARY);
        stage = Widgets.text(c, "", 11.5f, Theme.TEXT_SUB, false);
        stage.setPadding(0, Theme.dp(c, 7), 0, 0);
        progWrap.addView(bar);
        progWrap.addView(stage);
        progWrap.setVisibility(View.GONE);
        progWrap.setTag("prog");
        card.addView(progWrap);
        return card;
    }

    private View buildStats() {
        LinearLayout wrap = Widgets.vertical(c);
        statsRow1 = Widgets.horizontal(c);
        statsRow2 = Widgets.horizontal(c);
        wrap.addView(statsRow1);
        LinearLayout.LayoutParams lp = Widgets.lpMatch(8, c);
        statsRow2.setLayoutParams(lp);
        wrap.addView(statsRow2);
        rebuildStats(null);
        return wrap;
    }

    private void rebuildStats(GuardEngine.Report r) {
        statsRow1.removeAllViews();
        statsRow2.removeAllViews();
        String[] labels = {"风险应用", "敏感权限应用", "无障碍服务", "已信任应用"};
        String[] values = r == null
                ? new String[]{"—", "—", "—", "—"}
                : new String[]{String.valueOf(r.riskCount), String.valueOf(r.permissionApps),
                String.valueOf(r.accessibilityApps), String.valueOf(r.trustedCount)};
        int[] colors = {Theme.RED, Theme.ORANGE, Theme.PURPLE, Theme.PRIMARY};
        for (int i = 0; i < 4; i++) {
            LinearLayout tile = Widgets.vertical(c);
            tile.setBackground(Theme.round(Theme.CARD, 16, c));
            tile.setPadding(Theme.dp(c, 14), Theme.dp(c, 13), Theme.dp(c, 14), Theme.dp(c, 13));
            tile.setElevation(Theme.dp(c, 1));
            TextView v = Widgets.text(c, values[i], 20, colors[i], true);
            TextView l = Widgets.text(c, labels[i], 11.5f, Theme.TEXT_SUB, false);
            l.setPadding(0, Theme.dp(c, 4), 0, 0);
            tile.addView(v);
            tile.addView(l);
            LinearLayout row = i < 2 ? statsRow1 : statsRow2;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i % 2 == 1) lp.leftMargin = Theme.dp(c, 8);
            row.addView(tile, lp);
        }
    }

    private View buildStatus() {
        LinearLayout card = Widgets.card(c);
        card.addView(Widgets.text(c, "系统状态", 13.5f, Theme.TEXT, true));
        statusChips = Widgets.vertical(c);
        statusChips.setPadding(0, Theme.dp(c, 6), 0, 0);
        card.addView(statusChips);
        rebuildStatus(null);
        return card;
    }

    private void rebuildStatus(GuardEngine.Report r) {
        statusChips.removeAllViews();
        String[][] rows;
        if (r == null) {
            rows = new String[][]{{"Root", "未检测"}, {"VPN", "未检测"}, {"ADB", "未检测"}, {"补丁", "未检测"}};
            for (String[] pair : rows) statusChips.addView(statusLine(pair[0], pair[1], Theme.TEXT_FAINT, Theme.CARD_SOFT));
            return;
        }
        statusChips.addView(statusLine("Root", r.root ? (r.magisk ? "已 Root · " + (r.magiskVersion.isEmpty() ? "Magisk" : r.magiskVersion) : "已 Root") : "未 Root",
                r.root ? Theme.RED : Theme.PRIMARY, r.root ? Theme.RED_SOFT : Theme.PRIMARY_SOFT));
        statusChips.addView(statusLine("SELinux / ADB", r.adb ? "ADB 已开启" : "ADB 关闭",
                r.adb ? Theme.ORANGE : Theme.PRIMARY, r.adb ? Theme.ORANGE_SOFT : Theme.PRIMARY_SOFT));
        statusChips.addView(statusLine("VPN / 代理", r.vpn ? "VPN 已连接" : (r.proxy ? "代理 " + r.proxyText : "干净"),
                (r.vpn || r.proxy) ? Theme.ORANGE : Theme.PRIMARY, (r.vpn || r.proxy) ? Theme.ORANGE_SOFT : Theme.PRIMARY_SOFT));
        statusChips.addView(statusLine("安全补丁", r.patch, r.outdatedPatch ? Theme.RED : Theme.PRIMARY,
                r.outdatedPatch ? Theme.RED_SOFT : Theme.PRIMARY_SOFT));
        statusChips.addView(statusLine("网络", r.networkType + " · DNS " + r.dns + " · " + Fmt.ms(r.latency),
                Theme.TEXT_SUB, Theme.CARD_SOFT));
        statusChips.addView(statusLine("存储", "可用 " + Fmt.bytes(r.freeBytes) + " / 共 " + Fmt.bytes(r.totalBytes),
                Theme.TEXT_SUB, Theme.CARD_SOFT));
    }

    private View statusLine(String key, String value, int fg, int bg) {
        LinearLayout row = Widgets.horizontal(c);
        row.setBackground(Theme.round(bg, 10, c));
        row.setPadding(Theme.dp(c, 11), Theme.dp(c, 8), Theme.dp(c, 11), Theme.dp(c, 8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Theme.dp(c, 6);
        row.setLayoutParams(lp);
        TextView k = Widgets.text(c, key, 12, Theme.TEXT_SUB, false);
        TextView v = Widgets.text(c, value, 12, fg, true);
        v.setGravity(Gravity.END);
        row.addView(k);
        row.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    private View buildRisks() {
        LinearLayout card = Widgets.card(c);
        LinearLayout head = Widgets.horizontal(c);
        head.addView(Widgets.text(c, "需要留意的应用", 13.5f, Theme.TEXT, true));
        head.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1f));
        riskCountChip = Widgets.chip(c, "0", Theme.RED_SOFT, Theme.RED);
        head.addView(riskCountChip);
        card.addView(head);

        riskBox = Widgets.vertical(c);
        riskBox.setPadding(0, Theme.dp(c, 6), 0, 0);
        card.addView(riskBox);
        riskEmpty = Widgets.text(c, "还没有数据，先跑一次体检", 12.5f, Theme.TEXT_FAINT, false);
        riskEmpty.setPadding(0, Theme.dp(c, 10), 0, Theme.dp(c, 2));
        card.addView(riskEmpty);
        return card;
    }

    private void rebuildRisks(GuardEngine.Report r) {
        riskBox.removeAllViews();
        if (r == null || r.risks.isEmpty()) {
            riskEmpty.setVisibility(View.VISIBLE);
            riskCountChip.setText("0");
            return;
        }
        riskEmpty.setVisibility(View.GONE);
        riskCountChip.setText(String.valueOf(r.risks.size()));
        List<GuardEngine.RiskApp> list = r.risks;
        int shown = Math.min(6, list.size());
        for (int i = 0; i < shown; i++) {
            GuardEngine.RiskApp app = list.get(i);
            riskBox.addView(riskRow(app));
        }
        if (list.size() > shown) {
            TextView more = Widgets.text(c, "还有 " + (list.size() - shown) + " 个，去「应用」看全部", 12, Theme.PRIMARY_DEEP, true);
            more.setPadding(0, Theme.dp(c, 10), 0, 0);
            more.setOnClickListener(v -> host.openPage(1));
            riskBox.addView(more);
        }
    }

    private View riskRow(GuardEngine.RiskApp app) {
        LinearLayout row = Widgets.horizontal(c);
        row.setPadding(0, Theme.dp(c, 9), 0, Theme.dp(c, 9));
        row.setClickable(true);
        Theme.pressable(row);

        LinearLayout left = Widgets.vertical(c);
        TextView name = Widgets.text(c, app.label == null ? app.pkg : app.label, 13.5f, Theme.TEXT, true);
        TextView reason = Widgets.text(c, app.reason == null ? app.pkg : app.reason, 11.5f, Theme.TEXT_SUB, false);
        reason.setPadding(0, Theme.dp(c, 3), 0, 0);
        left.addView(name);
        left.addView(reason);
        row.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView score = Widgets.chip(c, app.points >= 20 ? "高 " + app.points : String.valueOf(app.points),
                app.points >= 20 ? Theme.RED_SOFT : Theme.ORANGE_SOFT,
                app.points >= 20 ? Theme.RED : Theme.ORANGE);
        row.addView(score);
        row.setOnClickListener(v -> host.showAppSheet(app.pkg, app.label));
        return row;
    }

    private View buildShortcuts() {
        LinearLayout card = Widgets.card(c, 6);
        card.addView(shortcut("权限审计", "16 类敏感权限逐项列出", 2));
        card.addView(shortcut("抓包与网络", "流量、代理、抓包工具", 3));
        card.addView(shortcut("自检与修复", "检查自己并清理失效数据", 4));
        card.addView(shortcut("扫描历史", "看分数变化", 4));
        return card;
    }

    private View shortcut(String title, String sub, int page) {
        LinearLayout row = Widgets.horizontal(c);
        row.setPadding(Theme.dp(c, 10), Theme.dp(c, 11), Theme.dp(c, 10), Theme.dp(c, 11));
        row.setBackground(Theme.ripple(Theme.round(Theme.CARD, 12, c), 0x140FA97E));
        row.setClickable(true);
        Theme.pressable(row);
        LinearLayout col = Widgets.vertical(c);
        col.addView(Widgets.text(c, title, 13.5f, Theme.TEXT, true));
        TextView s = Widgets.text(c, sub, 11.5f, Theme.TEXT_SUB, false);
        s.setPadding(0, Theme.dp(c, 2), 0, 0);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(Widgets.text(c, "›", 20, Theme.TEXT_FAINT, false));
        row.setOnClickListener(v -> host.openPage(page));
        return row;
    }

    // ---- 外壳回调 ----

    public void onScanStart() {
        View prog = ((View) bar.getParent());
        prog.setVisibility(View.VISIBLE);
        bar.setProgress(0);
        stage.setText("准备中");
        scanBtn.setText("正在体检…");
        stateTitle.setText("体检进行中");
        stateSub.setText("正在读取应用与系统状态");
    }

    public void onProgress(int percent, String text) {
        bar.setProgress(percent);
        stage.setText(percent + "% · " + text);
    }

    public void onReport(GuardEngine.Report r) {
        View prog = (View) bar.getParent();
        prog.setVisibility(View.GONE);
        scanBtn.setText("立即体检");
        applyReport(r, true);
        refreshLastScan();
    }

    public void onScanFailed(String msg) {
        View prog = (View) bar.getParent();
        prog.setVisibility(View.GONE);
        scanBtn.setText("立即体检");
        stateTitle.setText("体检中断");
        stateSub.setText(msg);
    }

    private void applyReport(GuardEngine.Report r, boolean animate) {
        ring.setScore(r.score, animate);
        stateTitle.setText(r.title);
        stateSub.setText(r.subtitle);
        rebuildStats(r);
        rebuildStatus(r);
        rebuildRisks(r);
        lastScan.setText("扫描 " + r.appCount + " 个应用 · 用时 " + (r.durationMs / 1000.0) + " 秒 · " + Fmt.time(System.currentTimeMillis()));
    }

    private void refreshLastScan() {
        List<ScanHistory.Entry> list = ScanHistory.list(c);
        if (list.isEmpty()) {
            lastScan.setText("还没有历史记录");
            return;
        }
        ScanHistory.Entry e = list.get(0);
        lastScan.setText(String.format(Locale.CHINA, "上次 %s · %d 分 · %s", Fmt.ago(e.time), e.score, ScanHistory.shortModeLabel(e.mode)));
    }

    @Override
    public void onShow() {
        refreshLastScan();
    }
}
