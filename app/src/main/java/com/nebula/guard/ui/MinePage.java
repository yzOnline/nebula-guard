package com.nebula.guard.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.nebula.guard.BuildConfig;
import com.nebula.guard.DeviceInspector;
import com.nebula.guard.GuardEngine;
import com.nebula.guard.ScanHistory;
import com.nebula.guard.SelfCheck;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 我的页：设备详情、自检与修复、扫描历史、关于。 */
public class MinePage extends Page {

    private LinearLayout body;
    private List<DeviceInspector.Section> sections = new ArrayList<>();
    private boolean loadingDevice;
    private SelfCheck.Result selfResult;
    private boolean selfRunning;
    private boolean expandDevice = true;

    public MinePage(MainActivity host) {
        super(host);
    }

    @Override
    protected View build() {
        ScrollView scroll = new ScrollView(c);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        body = Widgets.vertical(c);
        body.setPadding(Theme.dp(c, 16), Theme.dp(c, 12), Theme.dp(c, 16), Theme.dp(c, 28));
        scroll.addView(body, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        render();
        return scroll;
    }

    private void render() {
        if (body == null) return;
        body.removeAllViews();

        body.addView(deviceCard(), Widgets.lpMatch(0, c));
        body.addView(Widgets.sectionLabel(c, "自检与修复"), Widgets.lpMatch(4, c));
        body.addView(selfCheckCard(), Widgets.lpMatch(0, c));
        body.addView(Widgets.sectionLabel(c, "扫描历史"), Widgets.lpMatch(4, c));
        body.addView(historyCard(), Widgets.lpMatch(0, c));
        body.addView(Widgets.sectionLabel(c, "关于"), Widgets.lpMatch(4, c));
        body.addView(aboutCard(), Widgets.lpMatch(0, c));
    }

    private View deviceCard() {
        LinearLayout card = Widgets.card(c);
        LinearLayout head = Widgets.horizontal(c);
        head.addView(Widgets.text(c, "设备详情", 14, Theme.TEXT, true));
        head.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView toggle = Widgets.smallButton(c, expandDevice ? "收起" : "展开", Theme.PRIMARY_DEEP);
        toggle.setOnClickListener(v -> {
            expandDevice = !expandDevice;
            render();
        });
        head.addView(toggle);
        card.addView(head);

        GuardEngine.Report r = host.report();
        if (sections.isEmpty()) {
            if (!loadingDevice) {
                loadingDevice = true;
                host.runBg(() -> {
                    List<DeviceInspector.Section> out;
                    try { out = DeviceInspector.collect(c, host.report()); } catch (Throwable t) { out = new ArrayList<>(); }
                    final List<DeviceInspector.Section> fin = out;
                    host.runUi(() -> {
                        sections = fin;
                        loadingDevice = false;
                        if (expandDevice) render();
                    });
                });
            }
            card.addView(Widgets.text(c, "正在读取本机信息…", 12, Theme.TEXT_FAINT, false), Widgets.lpMatch(8, c));
            return card;
        }

        int total = 0;
        for (DeviceInspector.Section s : sections) total += s.rows.size();
        card.addView(Widgets.text(c, sections.size() + " 组 · " + total + " 项", 11.5f, Theme.TEXT_FAINT, false),
                Widgets.lpMatch(3, c));

        if (!expandDevice) return card;

        for (DeviceInspector.Section s : sections) {
            LinearLayout sec = Widgets.vertical(c);
            TextView t = Widgets.text(c, s.title, 12.5f, Theme.PRIMARY_DEEP, true);
            t.setPadding(0, Theme.dp(c, 12), 0, Theme.dp(c, 4));
            sec.addView(t);
            if (s.note != null && !s.note.isEmpty()) {
                sec.addView(Widgets.text(c, s.note, 11, Theme.TEXT_FAINT, false));
            }
            for (DeviceInspector.Row row : s.rows) {
                sec.addView(Widgets.kv(c, row.label, row.value));
            }
            card.addView(sec);
        }

        LinearLayout actions = Widgets.horizontal(c);
        TextView copy = Widgets.smallButton(c, "复制全部", Theme.TEXT_SUB);
        copy.setOnClickListener(v -> {
            String text = DeviceInspector.toText(sections, host.report());
            ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("设备详情", text));
                host.toast("已复制 " + text.length() + " 字");
            }
        });
        TextView refresh = Widgets.smallButton(c, "重新读取", Theme.TEXT_SUB);
        refresh.setOnClickListener(v -> {
            sections = new ArrayList<>();
            render();
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.rightMargin = Theme.dp(c, 8);
        actions.addView(copy, clp);
        actions.addView(refresh);
        LinearLayout.LayoutParams alp = Widgets.lpMatch(12, c);
        actions.setLayoutParams(alp);
        card.addView(actions);
        return card;
    }

    private View selfCheckCard() {
        LinearLayout card = Widgets.card(c);
        LinearLayout head = Widgets.horizontal(c);
        head.addView(Widgets.text(c, "检查自己", 14, Theme.TEXT, true));
        head.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView run = Widgets.smallButton(c, selfRunning ? "检查中…" : "开始自检", Theme.PRIMARY_DEEP);
        run.setOnClickListener(v -> {
            if (selfRunning) return;
            selfRunning = true;
            render();
            host.runBg(() -> {
                SelfCheck.Result r;
                try { r = SelfCheck.run(c, host.report()); } catch (Throwable t) { r = null; }
                final SelfCheck.Result rr = r;
                host.runUi(() -> {
                    selfResult = rr;
                    selfRunning = false;
                    render();
                });
            });
        });
        head.addView(run);
        card.addView(head);

        if (selfResult == null) {
            card.addView(Widgets.text(c, "检查签名、APK 完整性、版本一致性、扫描配置、哈希库、缓存与失效信任。",
                    11.5f, Theme.TEXT_FAINT, false), Widgets.lpMatch(4, c));
            return card;
        }

        LinearLayout sum = Widgets.horizontal(c);
        sum.setPadding(0, Theme.dp(c, 8), 0, Theme.dp(c, 2));
        sum.addView(Widgets.chip(c, "通过 " + selfResult.pass, Theme.PRIMARY_SOFT, Theme.PRIMARY_DEEP));
        TextView warn = Widgets.chip(c, "提醒 " + selfResult.warn, Theme.ORANGE_SOFT, Theme.ORANGE);
        TextView fail = Widgets.chip(c, "异常 " + selfResult.fail, Theme.RED_SOFT, Theme.RED);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp1.leftMargin = Theme.dp(c, 6);
        sum.addView(warn, lp1);
        sum.addView(fail, lp1);
        card.addView(sum);

        for (SelfCheck.Item it : selfResult.items) {
            LinearLayout row = Widgets.horizontal(c);
            row.setPadding(0, Theme.dp(c, 6), 0, Theme.dp(c, 6));
            View dot = new View(c);
            dot.setBackground(Theme.round(it.state == SelfCheck.PASS ? Theme.PRIMARY
                    : it.state == SelfCheck.WARN ? Theme.ORANGE : Theme.RED, 99, c));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Theme.dp(c, 7), Theme.dp(c, 7));
            dlp.rightMargin = Theme.dp(c, 8);
            row.addView(dot, dlp);
            LinearLayout col = Widgets.vertical(c);
            col.addView(Widgets.text(c, it.title, 12.5f, Theme.TEXT, true));
            TextView d = Widgets.text(c, it.detail, 11, Theme.TEXT_SUB, false);
            d.setPadding(0, Theme.dp(c, 2), 0, 0);
            col.addView(d);
            row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            card.addView(row);
        }

        TextView repair = Widgets.button(c, "一键修复", false);
        repair.setOnClickListener(v -> {
            host.runBg(() -> {
                SelfCheck.RepairResult rr;
                try { rr = SelfCheck.repair(c); } catch (Throwable t) { rr = null; }
                final SelfCheck.RepairResult out = rr;
                host.runUi(() -> {
                    if (out == null) { host.toast("修复失败，可能没有写入权限"); return; }
                    host.toast(String.format(Locale.CHINA, "清理 %s 缓存 · 移除 %d 条失效信任 · 压缩 %d 条历史",
                            Fmt.bytes(out.freedBytes), out.removedTrust, out.compactedHistory));
                    selfResult = null;
                    render();
                });
            });
        });
        card.addView(repair, Widgets.lpMatch(12, c));
        return card;
    }

    private View historyCard() {
        LinearLayout card = Widgets.card(c, 10);
        List<ScanHistory.Entry> list = ScanHistory.list(c);
        if (list.isEmpty()) {
            card.addView(Widgets.text(c, "还没有扫描记录", 12, Theme.TEXT_FAINT, false));
            return card;
        }
        int shown = Math.min(8, list.size());
        for (int i = 0; i < shown; i++) {
            ScanHistory.Entry e = list.get(i);
            LinearLayout row = Widgets.horizontal(c);
            row.setPadding(Theme.dp(c, 8), Theme.dp(c, 9), Theme.dp(c, 8), Theme.dp(c, 9));
            LinearLayout col = Widgets.vertical(c);
            col.addView(Widgets.text(c, Fmt.time(e.time), 12.5f, Theme.TEXT, true));
            String meta = ScanHistory.shortModeLabel(e.mode) + " · " + e.appCount + " 个应用 · 风险 " + e.riskCount
                    + (e.durationMs > 0 ? " · " + (e.durationMs / 1000.0) + "s" : "");
            TextView m = Widgets.text(c, meta, 11, Theme.TEXT_FAINT, false);
            m.setPadding(0, Theme.dp(c, 2), 0, 0);
            col.addView(m);
            row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView score = Widgets.text(c, String.valueOf(e.score), 16, Theme.scoreColor(e.score), true);
            score.setGravity(Gravity.END);
            row.addView(score);
            card.addView(row);
        }
        LinearLayout act = Widgets.horizontal(c);
        TextView export = Widgets.smallButton(c, "导出本次摘要", Theme.PRIMARY_DEEP);
        export.setOnClickListener(v -> {
            GuardEngine.Report rep = host.report();
            StringBuilder sb = new StringBuilder("星云安全 体检摘要\n");
            if (rep == null) {
                sb.append("还没有体检结果\n");
            } else {
                sb.append("时间：").append(Fmt.time(System.currentTimeMillis())).append('\n')
                        .append("安全分：").append(rep.score).append('\n')
                        .append("应用数：").append(rep.appCount).append('\n')
                        .append("风险应用：").append(rep.riskCount).append('\n')
                        .append("Root：").append(rep.root ? "有" : "无").append('\n')
                        .append("VPN/代理：").append(rep.vpn ? "VPN" : (rep.proxy ? "代理" : "无")).append('\n')
                        .append("网络：").append(rep.networkType).append('\n');
            }
            android.content.Intent send = new android.content.Intent(android.content.Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(android.content.Intent.EXTRA_TEXT, sb.toString());
            try {
                c.startActivity(android.content.Intent.createChooser(send, "导出体检摘要")
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Throwable t) { host.toast("没有可用的分享目标"); }
        });
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.rightMargin = Theme.dp(c, 8);
        act.addView(export, elp);
        TextView clear = Widgets.smallButton(c, "清空历史", Theme.RED);
        clear.setOnClickListener(v -> {
            ScanHistory.clear(c);
            host.toast("历史已清空");
            render();
        });
        act.addView(clear);
        card.addView(act, Widgets.lpMatch(10, c));
        return card;
    }

    private View aboutCard() {
        LinearLayout card = Widgets.card(c);
        card.addView(Widgets.text(c, "星云安全 · Nebula Guard", 14, Theme.TEXT, true));
        card.addView(Widgets.text(c, "版本 " + BuildConfig.VERSION_NAME + "（" + BuildConfig.VERSION_CODE + "）· MIT 开源",
                11.5f, Theme.TEXT_FAINT, false), Widgets.lpMatch(3, c));
        card.addView(Widgets.kv(c, "包名", c.getPackageName()));
        card.addView(Widgets.kv(c, "签名", selfResult == null ? "自检后显示" : shortSha(selfResult.certSha)));
        card.addView(Widgets.kv(c, "隐私", "无账号 · 无统计 SDK · 不上传"));

        card.addView(Widgets.kv(c, "更新检查",
                com.nebula.guard.UpdateStore.lastCheck(c) == 0 ? "还没检查过" : Fmt.ago(com.nebula.guard.UpdateStore.lastCheck(c))));

        LinearLayout upd = Widgets.horizontal(c);
        TextView check = Widgets.smallButton(c, "检查更新", Theme.PRIMARY_DEEP);
        check.setOnClickListener(v -> host.checkUpdate(true));
        upd.addView(check);
        TextView seen = Widgets.text(c, com.nebula.guard.UpdateStore.lastSeen(c).isEmpty()
                ? "" : "远端最新 " + com.nebula.guard.UpdateStore.lastSeen(c), 11, Theme.TEXT_FAINT, false);
        seen.setPadding(Theme.dp(c, 10), 0, 0, 0);
        upd.addView(seen);
        card.addView(upd, Widgets.lpMatch(10, c));

        String crash = host.lastCrash();
        if (crash != null) {
            TextView crashBtn = Widgets.smallButton(c, "上次崩溃记录", Theme.RED);
            crashBtn.setOnClickListener(v -> new android.app.AlertDialog.Builder(host)
                    .setTitle("上次崩溃")
                    .setMessage(crash)
                    .setPositiveButton("清除记录", (d, w) -> {
                        host.clearCrash();
                        host.toast("崩溃记录已清除");
                        render();
                    })
                    .setNegativeButton("关闭", null)
                    .show());
            card.addView(crashBtn, Widgets.lpMatch(10, c));
        }

        LinearLayout row = Widgets.horizontal(c);
        TextView repo = Widgets.smallButton(c, "GitHub 仓库", Theme.PRIMARY_DEEP);
        repo.setOnClickListener(v -> {
            try {
                c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/yzOnline/nebula-guard"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Throwable t) { host.toast("没有可用的浏览器"); }
        });
        TextView lic = Widgets.smallButton(c, "开源许可", Theme.TEXT_SUB);
        lic.setOnClickListener(v -> new android.app.AlertDialog.Builder(host)
                .setTitle("MIT License")
                .setMessage("Copyright (c) 2026 Yotta Zero\n\nPermission is hereby granted, free of charge, to any person obtaining a copy of this software "
                        + "and associated documentation files (the \"Software\"), to deal in the Software without restriction, including without "
                        + "limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software.")
                .setPositiveButton("知道了", null)
                .show());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = Theme.dp(c, 8);
        row.addView(repo, lp);
        row.addView(lic);
        row.setPadding(0, Theme.dp(c, 12), 0, 0);
        card.addView(row);
        return card;
    }

    private String shortSha(String sha) {
        if (sha == null || sha.length() < 12) return "未知";
        return sha.substring(0, 12) + "…";
    }

    @Override
    public void onShow() {
        render();
    }
}
