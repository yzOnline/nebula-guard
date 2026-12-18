package com.nebula.guard.ui;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.nebula.guard.PermissionAudit;

import java.util.List;
import java.util.Locale;

/** 隐私页：权限审计结果与跳转。 */
public class PrivacyPage extends Page {

    private PermissionAudit.Report report;
    private boolean loading;
    private LinearLayout body;
    private TextView refresh;

    public PrivacyPage(MainActivity host) {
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

    private void load() {
        if (loading || report != null) return;
        loading = true;
        render();
        host.runBg(() -> {
            PermissionAudit.Report r;
            try { r = PermissionAudit.audit(c); } catch (Throwable t) { r = PermissionAudit.Report.EMPTY; }
            final PermissionAudit.Report rr = r;
            host.runUi(() -> {
                report = rr;
                loading = false;
                render();
            });
        });
    }

    private void render() {
        if (body == null) return;
        body.removeAllViews();

        body.addView(scoreCard(), Widgets.lpMatch(0, c));
        if (report != null && !report.stacked.isEmpty()) {
            body.addView(stackCard(), Widgets.lpMatch(12, c));
        }
        body.addView(Widgets.sectionLabel(c, "敏感权限明细"), Widgets.lpMatch(4, c));
        body.addView(listCard(), Widgets.lpMatch(0, c));
        body.addView(Widgets.text(c, "统计只用本机 PackageManager 的授权状态，不联网、不上传。系统应用单独计数，不计入用户应用。",
                11.5f, Theme.TEXT_FAINT, false), Widgets.lpMatch(12, c));
    }

    private View scoreCard() {
        LinearLayout card = Widgets.card(c);
        LinearLayout head = Widgets.horizontal(c);
        head.addView(Widgets.text(c, "权限分", 13.5f, Theme.TEXT, true));
        head.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1f));
        refresh = Widgets.smallButton(c, loading ? "统计中…" : "刷新", Theme.PRIMARY_DEEP);
        refresh.setOnClickListener(v -> {
            report = null;
            loading = false;
            load();
        });
        head.addView(refresh);
        card.addView(head);

        int score = report == null ? 0 : report.score;
        TextView big = Widgets.text(c, report == null ? "—" : String.valueOf(score), 38, Theme.scoreColor(score), true);
        big.setPadding(0, Theme.dp(c, 8), 0, 0);
        card.addView(big);
        card.addView(Widgets.text(c, report == null ? "正在读取授权状态" : summaryText(report), 12.5f, Theme.TEXT_SUB, false),
                Widgets.lpMatch(2, c));

        if (report != null) {
            LinearLayout row = Widgets.horizontal(c);
            LinearLayout.LayoutParams lp = Widgets.lpMatch(12, c);
            row.setLayoutParams(lp);
            row.addView(stat("授权条目", String.valueOf(report.totalGranted), Theme.ORANGE),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(stat("堆叠应用", String.valueOf(report.holders), Theme.RED),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(stat("无障碍", String.valueOf(report.accessibilityCount), Theme.PURPLE),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(stat("设备管理", String.valueOf(report.adminCount), Theme.BLUE),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            card.addView(row);
        }
        return card;
    }

    private View stat(String label, String value, int color) {
        LinearLayout col = Widgets.vertical(c);
        TextView v = Widgets.text(c, value, 17, color, true);
        TextView l = Widgets.text(c, label, 10.5f, Theme.TEXT_FAINT, false);
        l.setPadding(0, Theme.dp(c, 2), 0, 0);
        col.addView(v);
        col.addView(l);
        return col;
    }

    private String summaryText(PermissionAudit.Report r) {
        if (r.totalGranted == 0) return "没有应用拿到敏感权限，状态很干净";
        if (r.holders > 0) return String.format(Locale.CHINA, "%d 个应用持有 3 项以上敏感权限，建议逐个确认", r.holders);
        return "授权分散，暂未发现权限堆叠";
    }

    private View stackCard() {
        LinearLayout card = Widgets.card(c);
        card.addView(Widgets.text(c, "权限堆叠应用", 13.5f, Theme.TEXT, true));
        card.addView(Widgets.text(c, "同时拿到多项敏感权限，风险叠加", 11.5f, Theme.TEXT_FAINT, false),
                Widgets.lpMatch(3, c));
        int i = 0;
        for (String pkg : report.stacked) {
            if (i++ >= 8) break;
            TextView t = Widgets.text(c, "· " + pkg, 12, Theme.TEXT_SUB, false);
            t.setPadding(0, Theme.dp(c, 7), 0, 0);
            t.setOnClickListener(v -> host.showAppSheet(pkg, null));
            card.addView(t);
        }
        return card;
    }

    private View listCard() {
        LinearLayout card = Widgets.card(c, 8);
        if (report == null) {
            card.addView(Widgets.text(c, loading ? "正在统计…" : "点「刷新」开始统计", 12.5f, Theme.TEXT_FAINT, false));
            return card;
        }
        List<PermissionAudit.Item> items = report.items;
        for (int i = 0; i < items.size(); i++) {
            PermissionAudit.Item it = items.get(i);
            card.addView(itemRow(it));
            if (i < items.size() - 1) card.addView(Widgets.divider(c));
        }
        return card;
    }

    private View itemRow(PermissionAudit.Item it) {
        LinearLayout row = Widgets.horizontal(c);
        row.setPadding(Theme.dp(c, 8), Theme.dp(c, 10), Theme.dp(c, 8), Theme.dp(c, 10));
        row.setBackground(Theme.ripple(Theme.round(Theme.CARD, 12, c), 0x140FA97E));
        row.setClickable(true);
        Theme.pressable(row);

        LinearLayout col = Widgets.vertical(c);
        LinearLayout titleRow = Widgets.horizontal(c);
        titleRow.addView(Widgets.text(c, it.label, 13.5f, Theme.TEXT, true));
        TextView risk = Widgets.chip(c, it.risk, "高".equals(it.risk) ? Theme.RED_SOFT : Theme.ORANGE_SOFT,
                "高".equals(it.risk) ? Theme.RED : Theme.ORANGE);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.leftMargin = Theme.dp(c, 6);
        titleRow.addView(risk, rlp);
        col.addView(titleRow);

        String detail = it.count == 0 ? "无应用持有" : it.count + " 个应用持有";
        if (it.systemCount > 0) detail += " · 含系统 " + it.systemCount;
        TextView d = Widgets.text(c, detail, 11.5f, it.count > 0 ? Theme.TEXT_SUB : Theme.TEXT_FAINT, false);
        d.setPadding(0, Theme.dp(c, 3), 0, 0);
        col.addView(d);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView count = Widgets.text(c, String.valueOf(it.count), 16, it.count > 0 ? Theme.TEXT : Theme.TEXT_FAINT, true);
        count.setGravity(Gravity.END);
        row.addView(count);

        row.setOnClickListener(v -> showItem(it));
        return row;
    }

    private void showItem(PermissionAudit.Item it) {
        StringBuilder sb = new StringBuilder();
        if (it.note != null && !it.note.isEmpty()) sb.append(it.note).append("\n\n");
        if (it.apps.isEmpty()) {
            sb.append("没有第三方应用持有这项权限。");
        } else {
            for (int i = 0; i < it.apps.size() && i < 40; i++) sb.append(it.apps.get(i)).append('\n');
            if (it.apps.size() > 40) sb.append("…还有 ").append(it.apps.size() - 40).append(" 个");
        }
        new AlertDialog.Builder(host)
                .setTitle(it.label + " · " + it.perm)
                .setMessage(sb.toString())
                .setPositiveButton("去系统设置", (DialogInterface d, int w) -> PermissionAudit.openSettings(c, it))
                .setNegativeButton("关闭", null)
                .show();
    }

    @Override
    public void onShow() {
        if (report == null) load();
    }

    public void invalidate() {
        report = null;
        loading = false;
        if (body != null) render();
    }
}
