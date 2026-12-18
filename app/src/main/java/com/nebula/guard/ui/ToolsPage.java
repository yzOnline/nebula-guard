package com.nebula.guard.ui;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.nebula.guard.GuardEngine;
import com.nebula.guard.ToolRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 工具页：网络诊断、抓包工具、Root 管理器挂载。 */
public class ToolsPage extends Page {

    private LinearLayout body;
    private List<ToolRegistry.Tool> tools = new ArrayList<>();
    private boolean loading;
    private TextView latencyValue;
    private long latency = -1;

    public ToolsPage(MainActivity host) {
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
        loadTools();
        return scroll;
    }

    private void loadTools() {
        if (loading) return;
        loading = true;
        host.runBg(() -> {
            List<ToolRegistry.Tool> list;
            try { list = ToolRegistry.discover(c); } catch (Throwable t) { list = new ArrayList<>(); }
            final List<ToolRegistry.Tool> out = list;
            host.runUi(() -> {
                tools = out;
                loading = false;
                render();
            });
        });
    }

    private void render() {
        if (body == null) return;
        body.removeAllViews();
        body.addView(networkCard(), Widgets.lpMatch(0, c));
        body.addView(Widgets.sectionLabel(c, "抓包与网络调试"), Widgets.lpMatch(4, c));
        body.addView(toolCard("抓包"), Widgets.lpMatch(0, c));
        body.addView(Widgets.sectionLabel(c, "Root 与调试"), Widgets.lpMatch(4, c));
        body.addView(rootCard(), Widgets.lpMatch(0, c));
        body.addView(toolCard("Root"), Widgets.lpMatch(10, c));
        body.addView(toolCard("ADB"), Widgets.lpMatch(10, c));

        TextView note = Widgets.text(c, "本应用只做识别和“显式启动”，抓包本身由你选定的工具执行；不会静默建立 VPN、不会解密 TLS、不会上传流量。",
                11.5f, Theme.TEXT_FAINT, false);
        note.setPadding(0, Theme.dp(c, 14), 0, 0);
        body.addView(note);
    }

    private View networkCard() {
        LinearLayout card = Widgets.card(c);
        LinearLayout head = Widgets.horizontal(c);
        head.addView(Widgets.text(c, "网络状态", 13.5f, Theme.TEXT, true));
        head.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView retest = Widgets.smallButton(c, "测延迟", Theme.PRIMARY_DEEP);
        retest.setOnClickListener(v -> {
            retest.setText("测速中…");
            host.runBg(() -> {
                long start = System.currentTimeMillis();
                long result = -1;
                try (java.net.Socket s = new java.net.Socket()) {
                    s.connect(new java.net.InetSocketAddress("223.5.5.5", 53), 2000);
                    result = System.currentTimeMillis() - start;
                } catch (Throwable ignored) {}
                final long r = result;
                host.runUi(() -> {
                    latency = r;
                    retest.setText("测延迟");
                    if (latencyValue != null) latencyValue.setText(Fmt.ms(r));
                });
            });
        });
        head.addView(retest);
        card.addView(head);

        GuardEngine.Report r = host.report();
        String type = r == null ? "未检测" : r.networkType;
        String dns = r == null ? "未检测" : r.dns;
        String proxy = r == null ? "未检测" : (r.vpn ? "VPN 已连接" : (r.proxy ? "代理 " + r.proxyText : "无代理"));
        long lat = latency >= 0 ? latency : (r == null ? -1 : r.latency);

        card.addView(Widgets.kv(c, "网络类型", type));
        card.addView(Widgets.kv(c, "DNS", dns));
        card.addView(Widgets.kv(c, "VPN / 代理", proxy));
        LinearLayout latRow = Widgets.horizontal(c);
        latRow.setPadding(0, Theme.dp(c, 7), 0, Theme.dp(c, 7));
        latRow.addView(Widgets.text(c, "到 223.5.5.5", 13, Theme.TEXT_SUB, false));
        latencyValue = Widgets.text(c, Fmt.ms(lat), 13, lat >= 0 && lat < 120 ? Theme.PRIMARY : Theme.ORANGE, true);
        latencyValue.setGravity(Gravity.END);
        latRow.addView(latencyValue, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(latRow);

        TextView sys = Widgets.smallButton(c, "打开系统网络设置", Theme.TEXT_SUB);
        sys.setOnClickListener(v -> {
            try {
                c.startActivity(new android.content.Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Throwable t) { host.toast("这个系统没有对应设置页"); }
        });
        card.addView(sys, Widgets.lpMatch(8, c));
        return card;
    }

    private View rootCard() {
        LinearLayout card = Widgets.card(c);
        GuardEngine.Report r = host.report();
        boolean root = r != null && r.root;
        card.addView(Widgets.text(c, root ? "已 Root" : "未 Root", 15, root ? Theme.RED : Theme.PRIMARY, true));
        String detail = r == null ? "先跑一次体检再判断" : (root ? (r.magisk ? "Magisk " + r.magiskVersion : r.rootDetail) : "普通应用权限，没有提权通道");
        card.addView(Widgets.text(c, detail, 12, Theme.TEXT_SUB, false), Widgets.lpMatch(4, c));
        card.addView(Widgets.text(c, "Root 授权始终由 Root 管理器决定，本应用不会偷偷提权，也不会写系统分区。",
                11.5f, Theme.TEXT_FAINT, false), Widgets.lpMatch(6, c));
        return card;
    }

    private View toolCard(String kind) {
        LinearLayout card = Widgets.card(c, 8);
        int count = 0;
        for (ToolRegistry.Tool t : tools) if (kind.equals(t.kind)) count++;
        if (count == 0) {
            card.addView(Widgets.text(c, loading ? "正在扫描已装应用…" : "没有检测到" + kind + "类应用", 12.5f, Theme.TEXT_FAINT, false));
            return card;
        }
        boolean first = true;
        for (ToolRegistry.Tool t : tools) {
            if (!kind.equals(t.kind)) continue;
            card.addView(toolRow(t, first));
            first = false;
        }
        return card;
    }

    private View toolRow(ToolRegistry.Tool t, boolean first) {
        LinearLayout row = Widgets.horizontal(c);
        row.setPadding(Theme.dp(c, 8), Theme.dp(c, 10), Theme.dp(c, 8), Theme.dp(c, 10));
        row.setBackground(Theme.ripple(Theme.round(Theme.CARD, 12, c), 0x140FA97E));
        row.setClickable(true);
        Theme.pressable(row);

        ImageView icon = new ImageView(c);
        if (t.icon != null) icon.setImageDrawable(t.icon);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Theme.dp(c, 30), Theme.dp(c, 30));
        ilp.rightMargin = Theme.dp(c, 10);
        row.addView(icon, ilp);

        LinearLayout col = Widgets.vertical(c);
        col.addView(Widgets.text(c, t.label, 13, t.installed ? Theme.TEXT : Theme.TEXT_FAINT, true));
        TextView sub = Widgets.text(c, t.installed ? "点一下直接启动" : "未安装", 11, Theme.TEXT_FAINT, false);
        sub.setPadding(0, Theme.dp(c, 2), 0, 0);
        col.addView(sub);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView state = Widgets.chip(c, t.installed ? "已安装" : "未安装",
                t.installed ? Theme.PRIMARY_SOFT : Theme.CARD_SOFT,
                t.installed ? Theme.PRIMARY_DEEP : Theme.TEXT_FAINT);
        row.addView(state);

        row.setOnClickListener(v -> {
            if (t.installed) ToolRegistry.launch(c, t);
            else host.toast("没装 " + t.label + "，应用商店里搜一下");
        });
        return row;
    }

    @Override
    public void onShow() {
        render();
        if (tools.isEmpty()) loadTools();
    }
}
