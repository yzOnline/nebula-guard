package com.nebula.guard.ui;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import com.nebula.guard.GuardEngine;
import com.nebula.guard.TrustStore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 应用页：搜索、筛选、逐条查看；列表用原生 ListView，滑动交给系统。 */
public class AppsPage extends Page {

    private static final int FILTER_ALL = 0;
    private static final int FILTER_RISK = 1;
    private static final int FILTER_TRUST = 2;

    private static final class Entry {
        String label;
        String pkg;
        boolean system;
        int risk;
        String reason;
        Drawable icon;
        boolean trusted;
    }

    private final List<Entry> all = new ArrayList<>();
    private final List<Entry> shown = new ArrayList<>();
    private final Map<String, GuardEngine.RiskApp> riskMap = new HashMap<>();

    private EditText search;
    private TextView summary;
    private ListView list;
    private Adapter adapter;
    private TextView deepBtn;
    private LinearLayout filterRow;
    private final TextView[] filterChips = new TextView[3];
    private int filter = FILTER_ALL;
    private boolean loaded;

    public AppsPage(MainActivity host) {
        super(host);
    }

    @Override
    protected View build() {
        LinearLayout root = Widgets.vertical(c);
        root.setBackgroundColor(Theme.BG);

        // 搜索行固定在顶部，不随列表滚动，永远压不下也盖不住
        LinearLayout searchWrap = Widgets.horizontal(c);
        searchWrap.setPadding(Theme.dp(c, 16), Theme.dp(c, 10), Theme.dp(c, 16), Theme.dp(c, 4));

        LinearLayout box = Widgets.horizontal(c);
        box.setBackground(Theme.stroke(Theme.CARD, 14, Theme.LINE, 1, c));
        box.setPadding(Theme.dp(c, 12), Theme.dp(c, 4), Theme.dp(c, 8), Theme.dp(c, 4));
        TextView icon = Widgets.text(c, "⌕", 17, Theme.TEXT_FAINT, false);
        icon.setPadding(0, 0, Theme.dp(c, 6), 0);
        search = new EditText(c);
        search.setHint("搜索应用名或包名");
        search.setHintTextColor(Theme.TEXT_FAINT);
        search.setTextColor(Theme.TEXT);
        search.setTextSize(13.5f);
        search.setSingleLine(true);
        search.setBackground(null);
        search.setPadding(0, Theme.dp(c, 8), 0, Theme.dp(c, 8));
        box.addView(icon);
        box.addView(search, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView clear = Widgets.text(c, "×", 18, Theme.TEXT_FAINT, false);
        clear.setPadding(Theme.dp(c, 8), 0, Theme.dp(c, 6), 0);
        clear.setOnClickListener(v -> search.setText(""));
        box.addView(clear);
        searchWrap.addView(box, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(searchWrap);

        filterRow = Widgets.horizontal(c);
        filterRow.setPadding(Theme.dp(c, 16), Theme.dp(c, 4), Theme.dp(c, 16), Theme.dp(c, 6));
        String[] names = {"全部", "有风险", "已信任"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView chip = Widgets.chip(c, names[i], Theme.CARD, Theme.TEXT_SUB);
            chip.setBackground(Theme.ripple(Theme.stroke(Theme.CARD, 99, Theme.LINE, 1, c), 0x22000000));
            chip.setPadding(Theme.dp(c, 13), Theme.dp(c, 6), Theme.dp(c, 13), Theme.dp(c, 6));
            chip.setOnClickListener(v -> {
                filter = idx;
                paintFilters();
                applyFilter();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = Theme.dp(c, 8);
            filterRow.addView(chip, lp);
            filterChips[i] = chip;
        }
        root.addView(filterRow);
        paintFilters();

        LinearLayout bar = Widgets.horizontal(c);
        bar.setPadding(Theme.dp(c, 18), Theme.dp(c, 2), Theme.dp(c, 16), Theme.dp(c, 6));
        summary = Widgets.text(c, "正在读取应用…", 11.5f, Theme.TEXT_SUB, false);
        bar.addView(summary, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        deepBtn = Widgets.smallButton(c, "全方位复扫", Theme.PRIMARY_DEEP);
        deepBtn.setOnClickListener(v -> {
            if (host.scanning()) { host.toast("正在体检，等这轮跑完"); return; }
            host.startScan(com.nebula.guard.ScanSettings.MODE_FULL);
            host.openPage(0);
        });
        bar.addView(deepBtn);
        root.addView(bar);

        list = new ListView(c);
        list.setDivider(new android.graphics.drawable.ColorDrawable(0x00000000));
        list.setDividerHeight(Theme.dp(c, 7));
        list.setClipToPadding(false);
        list.setPadding(Theme.dp(c, 16), 0, Theme.dp(c, 16), Theme.dp(c, 18));
        list.setVerticalScrollBarEnabled(false);
        adapter = new Adapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> {
            Entry e = shown.get(position);
            host.showAppSheet(e.pkg, e.label);
        });
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void afterTextChanged(Editable s) { applyFilter(); }
        });

        load();
        return root;
    }

    private void paintFilters() {
        for (int i = 0; i < filterChips.length; i++) {
            boolean on = i == filter;
            filterChips[i].setTextColor(on ? 0xFFFFFFFF : Theme.TEXT_SUB);
            filterChips[i].setBackground(Theme.ripple(on
                    ? Theme.round(Theme.PRIMARY, 99, c)
                    : Theme.stroke(Theme.CARD, 99, Theme.LINE, 1, c), 0x22000000));
        }
    }

    private void load() {
        if (loaded) { applyFilter(); return; }
        loaded = true;
        host.runBg(() -> {
            PackageManager pm = c.getPackageManager();
            List<ApplicationInfo> apps = pm.getInstalledApplications(PackageManager.GET_META_DATA);
            List<Entry> temp = new ArrayList<>();
            java.util.Set<String> trusted = TrustStore.packages(c);
            for (ApplicationInfo ai : apps) {
                Entry e = new Entry();
                e.pkg = ai.packageName;
                e.label = String.valueOf(pm.getApplicationLabel(ai));
                e.system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                e.trusted = trusted.contains(e.pkg);
                try { e.icon = pm.getApplicationIcon(ai); } catch (Throwable ignored) {}
                temp.add(e);
            }
            Collections.sort(temp, (a, b) -> {
                if (a.system != b.system) return a.system ? 1 : -1;
                return a.label.compareToIgnoreCase(b.label);
            });
            host.runUi(() -> {
                all.clear();
                all.addAll(temp);
                refreshRiskFlags();
                applyFilter();
            });
        });
    }

    private void refreshRiskFlags() {
        riskMap.clear();
        GuardEngine.Report r = host.report();
        if (r != null) {
            for (GuardEngine.RiskApp ra : r.risks) riskMap.put(ra.pkg, ra);
        }
        for (Entry e : all) {
            GuardEngine.RiskApp ra = riskMap.get(e.pkg);
            e.risk = ra == null ? 0 : ra.points;
            e.reason = ra == null ? null : ra.reason;
            e.trusted = TrustStore.isTrusted(c, e.pkg);
        }
    }

    private void applyFilter() {
        String q = search == null ? "" : search.getText().toString().trim().toLowerCase(Locale.CHINA);
        shown.clear();
        for (Entry e : all) {
            if (filter == FILTER_RISK && e.risk <= 0) continue;
            if (filter == FILTER_TRUST && !e.trusted) continue;
            if (!q.isEmpty() && !e.label.toLowerCase(Locale.CHINA).contains(q) && !e.pkg.toLowerCase(Locale.CHINA).contains(q)) continue;
            shown.add(e);
        }
        if (adapter != null) adapter.notifyDataSetChanged();
        if (summary != null) {
            int third = 0;
            for (Entry e : all) if (!e.system) third++;
            summary.setText(String.format(Locale.CHINA, "共 %d 个（第三方 %d）· 当前显示 %d", all.size(), third, shown.size()));
        }
    }

    public void reload() {
        all.clear();
        loaded = false;
        load();
    }

    @Override
    public void onShow() {
        if (loaded) {
            refreshRiskFlags();
            applyFilter();
        }
    }

    private class Adapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int i) { return shown.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout row;
            if (convertView == null) {
                row = Widgets.horizontal(c);
                row.setBackground(Theme.ripple(Theme.stroke(Theme.CARD, 14, Theme.LINE, 1, c), 0x140FA97E));
                row.setPadding(Theme.dp(c, 12), Theme.dp(c, 11), Theme.dp(c, 12), Theme.dp(c, 11));
                row.setTag("row");
            } else {
                row = (LinearLayout) convertView;
            }
            row.removeAllViews();
            Entry e = shown.get(position);

            ImageView icon = new ImageView(c);
            if (e.icon != null) icon.setImageDrawable(e.icon);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Theme.dp(c, 34), Theme.dp(c, 34));
            ilp.rightMargin = Theme.dp(c, 11);
            row.addView(icon, ilp);

            LinearLayout col = Widgets.vertical(c);
            TextView name = Widgets.text(c, e.label, 13.5f, Theme.TEXT, true);
            name.setSingleLine(true);
            TextView pkg = Widgets.text(c, e.pkg, 11, Theme.TEXT_FAINT, false);
            pkg.setSingleLine(true);
            pkg.setPadding(0, Theme.dp(c, 2), 0, 0);
            col.addView(name);
            col.addView(pkg);
            row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            LinearLayout tags = Widgets.vertical(c);
            tags.setGravity(Gravity.END);
            if (e.trusted) tags.addView(Widgets.chip(c, "已信任", Theme.PRIMARY_SOFT, Theme.PRIMARY_DEEP));
            else if (e.risk >= 10) tags.addView(Widgets.chip(c, e.risk >= 20 ? "高风险" : "可疑", Theme.RED_SOFT, Theme.RED));
            else if (e.risk > 0) tags.addView(Widgets.chip(c, "留意", Theme.ORANGE_SOFT, Theme.ORANGE));
            else if (e.system) tags.addView(Widgets.chip(c, "系统", Theme.CARD_SOFT, Theme.TEXT_FAINT));
            row.addView(tags);

            return row;
        }
    }
}
