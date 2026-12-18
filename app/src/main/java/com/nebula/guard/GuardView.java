package com.nebula.guard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.net.TrafficStats;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 全部界面由 Canvas 自绘，无第三方依赖。 */
public class GuardView extends View {

    public interface Host {
        void startScan();
        void refreshTools();
        void loadAllApps();
        void launchTool(ToolRegistry.Tool tool);
        void openAppDetails(String pkg);
        void cleanCache();
        void openRootManager();
        void openToolSearch(String kind);
        void toast(String text);
        void refreshNetwork();
        void setScreen(int screen);
        void openDeviceInfo();
        void copyDeviceInfo();
        void runEngines();
        void importHashLibrary();
        void trustApp(String pkg, String label);
        void untrustApp(String pkg);
        void clearHistory();
        void setScanMode(int mode);
        void setAutoScan(boolean auto);
        void runSelfCheck();
        void repairSelf();
    }

    public static final int HOME = 0;
    public static final int SCAN = 1;
    public static final int TOOLS = 2;
    public static final int ROOT = 3;
    public static final int NETWORK = 4;
    public static final int PRIVACY = 5;
    public static final int JUNK = 6;
    public static final int PICKER = 7;
    public static final int DEVICE = 8;
    public static final int ENGINE = 9;
    public static final int CAPTURE = 10;
    public static final int SETTINGS = 11;
    public static final int TRUST = 12;
    public static final int HISTORY = 13;
    public static final int SELFCHECK = 14;
    public static final int PERMISSIONS = 15;

    private static final int C_BG1 = 0xFFF8FBF9;
    private static final int C_BG2 = 0xFFEAF4EF;
    private static final int C_INK = 0xFF14231D;
    private static final int C_MUTED = 0xFF6C8076;
    private static final int C_TEAL = 0xFF0FA97E;
    private static final int C_TEAL_DARK = 0xFF087A5E;
    private static final int C_TEAL_SOFT = 0xFFDDF3EA;
    private static final int C_WHITE = 0xFFFFFFFF;
    private static final int C_BORDER = 0xFFE3EFE9;
    private static final int C_ORANGE = 0xFFF0A039;
    private static final int C_ORANGE_BG = 0xFFFFF2DE;
    private static final int C_BLUE = 0xFF4D8DFF;
    private static final int C_BLUE_BG = 0xFFE9F1FF;
    private static final int C_PURPLE = 0xFF8C6DF2;
    private static final int C_PURPLE_BG = 0xFFF0ECFF;
    private static final int C_RED = 0xFFE05C5C;
    private static final int C_RED_BG = 0xFFFDEBEB;

    private final Host host;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface regular = Typeface.create("sans-serif", Typeface.NORMAL);
    private final Typeface medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    public int screen = HOME;
    public GuardEngine.Report report;
    public List<ToolRegistry.Tool> tools = new ArrayList<>();
    public List<ToolRegistry.Tool> allApps;
    public boolean scanning;
    public int scanPct;
    public String scanStage = "准备中";
    public boolean loadingApps;
    public boolean cleaning;
    public long lastFreed;
    public List<DeviceInspector.Section> deviceSections;
    public boolean loadingDevice;
    public ApkScanEngine.Result apkResult;
    public int hashCount;
    public boolean enginesRunning;
    public int enginePct;
    public String engineStage = "待运行";
    public int scanMode = ScanSettings.MODE_NORMAL;
    public boolean autoScan = true;
    public List<TrustStore.Entry> trusted = new ArrayList<>();
    public List<ScanHistory.Entry> history = new ArrayList<>();
    public SelfCheck.Result selfCheck;
    public boolean repairing;
    public PermissionAudit.Report permissionReport;
    public boolean loadingPermissions;

    public float scroll;
    private int contentH;
    private int navH;
    private float downX, downY, lastY;
    private boolean moved;

    public GuardView(Context c, Host host) {
        super(c);
        this.host = host;
        setFocusable(true);
    }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    private int navHeight() { return (int) dp(66); }

    // ---------------------------------------------------------------- draw

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth(), h = getHeight();
        navH = navHeight();
        contentH = measureContent(w, h);
        float max = Math.max(0, contentH - (h - navH));
        if (scroll > max) scroll = max;
        if (scroll < 0) scroll = 0;

        p.setShader(new LinearGradient(0, 0, 0, h, C_BG1, C_BG2, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        c.save();
        c.clipRect(0, 0, w, h - navH);
        c.translate(0, -scroll);
        if (screen == HOME) drawHome(c, w);
        else if (screen == SCAN) drawScan(c, w);
        else if (screen == TOOLS) drawTools(c, w);
        else if (screen == ROOT) drawRoot(c, w);
        else if (screen == NETWORK) drawNetwork(c, w);
        else if (screen == PRIVACY) drawPrivacy(c, w);
        else if (screen == JUNK) drawJunk(c, w);
        else if (screen == PICKER) drawPicker(c, w);
        else if (screen == DEVICE) drawDevice(c, w);
        else if (screen == ENGINE) drawEngine(c, w);
        else if (screen == CAPTURE) drawCapture(c, w);
        else if (screen == SETTINGS) drawSettings(c, w);
        else if (screen == TRUST) drawTrust(c, w);
        else if (screen == HISTORY) drawHistory(c, w);
        else if (screen == SELFCHECK) drawSelfCheck(c, w);
        else if (screen == PERMISSIONS) drawPermissions(c, w);
        c.restore();
        drawNav(c, w, h);
    }

    private int measureContent(int w, int h) {
        float m = dp(20);
        switch (screen) {
            case HOME: return (int) (dp(88 + 228 + 16) + dp(94) * 2 + dp(12) + dp(36) + dp(92) + dp(30) + dp(14) + dp(76) + dp(26) + dp(112) + dp(30));
            case SCAN:
                if (scanning) return (int) (dp(96) + dp(300) + dp(40));
                int risks = report == null ? 0 : report.risks.size();
                return (int) (dp(96) + dp(292) + dp(40) + (risks == 0 ? dp(90) : risks * dp(74)) + dp(40));
            case TOOLS:
                return (int) (dp(92) + dp(64) + tools.size() * dp(78) + dp(96) + dp(40));
            case ROOT:
                return (int) (dp(92) + dp(210) + (report != null && !report.modules.isEmpty() ? Math.min(8, report.modules.size()) * dp(44) + dp(40) : 0) + dp(90) + dp(130) + dp(40));
            case NETWORK:
                return (int) (dp(92) + dp(230) + dp(36) + dp(46) + netTools().size() * dp(76) + dp(40) + dp(120) + dp(40));
            case PRIVACY: {
                int n = report == null ? 0 : report.risks.size();
                return (int) (dp(92) + dp(104) + dp(40) + (n == 0 ? dp(100) : n * dp(74)) + dp(66));
            }
            case PERMISSIONS: {
                if (permissionReport == null) return (int) (dp(92) + dp(150) + dp(40));
                int n = permissionReport.items.size();
                return (int) (dp(92) + dp(132) + dp(34) + n * dp(84) + dp(70));
            }
            case JUNK: return (int) (dp(92) + dp(340) + dp(40));
            case PICKER: {
                int n = allApps == null ? 0 : allApps.size();
                return (int) (dp(92) + dp(58) + n * dp(66) + dp(30));
            }
            case DEVICE: {
                if (deviceSections == null) return (int) (dp(92) + dp(210) + dp(40));
                float yy = dp(206);
                for (DeviceInspector.Section sec : deviceSections) {
                    yy += dp(30) + dp(16) + sec.rows.size() * dp(42) + dp(14);
                }
                return (int) (yy + dp(40));
            }
            case ENGINE: {
                int n = apkResult == null ? 0 : Math.min(5, apkResult.findings.size());
                return (int) (dp(84) + dp(122) + dp(14) + 5 * dp(86) + dp(12) + dp(46) + dp(26) + dp(36) + (n == 0 ? 0 : n * dp(66)) + dp(40));
            }
            case CAPTURE: {
                int n = captureTools().size();
                return (int) (dp(84) + dp(146) + dp(12) + dp(104) + dp(24) + dp(22) + Math.max(1, Math.min(5, n)) * dp(64) + dp(96) + dp(30));
            }
            case SETTINGS: return (int) (dp(90) + dp(196) + dp(14) + dp(250) + dp(14) + dp(112) + dp(40));
            case TRUST: return (int) (dp(92) + dp(54) + Math.max(1, trusted.size()) * dp(74) + dp(40));
            case HISTORY: return (int) (dp(92) + dp(42) + Math.max(1, history.size()) * dp(80) + dp(40));
            case SELFCHECK: {
                int n = selfCheck == null ? 1 : Math.max(1, selfCheck.items.size());
                return (int) (dp(92) + dp(96) + n * dp(64) + dp(92) + dp(40));
            }
        }
        return h;
    }

    private void drawHome(Canvas c, int w) {
        float m = dp(20);
        float y = dp(16);

        // header
        float logo = dp(36);
        drawLogo(c, m, y, logo);
        text(c, "星云安全", m + logo + dp(10), y + dp(25), dp(21), C_INK, true);
        text(c, "NEBULA GUARD · 本地防护", m + logo + dp(10), y + dp(42), dp(9), C_MUTED, false);
        String mode = "本地模式";
        float cw = textWidth(mode, dp(10), true) + dp(22);
        pill(c, w - m - cw, y + dp(4), cw, dp(26), C_TEAL_SOFT, mode, C_TEAL_DARK, dp(10));

        // hero
        float heroY = dp(84);
        float heroH = dp(228);
        card(c, m, heroY, w - m * 2, heroH, dp(26));
        // soft wash
        p.setShader(new LinearGradient(m, heroY, w, heroY + heroH, 0xFFF2FBF7, 0xFFFFFFFF, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(m, heroY, w - m, heroY + heroH), dp(26), dp(26), p);
        p.setShader(null);

        int score = report == null ? 0 : report.score;
        int ringColor = score >= 80 ? C_TEAL : (score >= 60 ? C_ORANGE : C_RED);
        float cx = m + dp(80), cy = heroY + dp(110), rr = dp(56);
        drawScoreRing(c, cx, cy, rr, score, ringColor);
        textCenter(c, report == null ? "—" : String.valueOf(score), cx, cy + dp(8), dp(36), C_INK, true);
        textCenter(c, "安全分", cx, cy + dp(30), dp(9), C_MUTED, false);

        float tx = m + dp(158);
        float tw = w - m - dp(16) - tx;
        String title = report == null ? "准备体检" : report.title;
        textFit(c, title, tx, heroY + dp(46), tw, dp(18), C_INK, true);
        String sub = report == null ? "正在读取本机状态" : report.subtitle;
        drawWrap(c, sub, tx, heroY + dp(70), tw, dp(11), 2, C_MUTED, dp(15));

        // mini metrics in hero
        float my = heroY + dp(118);
        text(c, report == null ? "—" : String.valueOf(report.appCount), tx, my + dp(12), dp(16), C_TEAL_DARK, true);
        text(c, "应用", tx + dp(34), my + dp(12), dp(10), C_MUTED, false);
        text(c, report == null ? "—" : String.valueOf(report.riskCount), tx + dp(78), my + dp(12), dp(16), report != null && report.riskCount > 0 ? C_ORANGE : C_TEAL_DARK, true);
        text(c, "风险", tx + dp(108), my + dp(12), dp(10), C_MUTED, false);

        // scan button
        float bw = dp(128), bh = dp(40);
        float bx = w - m - dp(14) - bw;
        float by = heroY + heroH - dp(14) - bh;
        pillFill(c, bx, by, bw, bh, C_TEAL, scanning ? "体检中…" : "一键体检", C_WHITE, dp(13));
        if (scanning) {
            p.setColor(0x33FFFFFF);
            c.drawRoundRect(new RectF(bx, by, bx + bw * (scanPct / 100f), by + bh), bh / 2, bh / 2, p);
        }

        // tiles 2x2
        float gridY = heroY + heroH + dp(14);
        float gap = dp(12);
        float twid = (w - m * 2 - gap) / 2;
        float th = dp(94);
        String v1 = report == null ? "待检测" : (report.riskCount == 0 ? "未发现风险" : report.riskCount + " 个可疑");
        String v2 = report == null ? "待检测" : (report.vpn ? "VPN 已开启" : (report.proxy ? "代理已设置" : "网络环境干净"));
        String v3 = report == null ? "待检测" : report.permissionApps + " 个应用";
        String v4 = report == null ? "待检测" : GuardEngine.bytes(report.cacheBytes);
        tile(c, m, gridY, twid, th, "virus", "病毒查杀", v1, C_TEAL_SOFT, C_TEAL_DARK);
        tile(c, m + twid + gap, gridY, twid, th, "wifi", "网络防护", v2, C_BLUE_BG, C_BLUE);
        tile(c, m, gridY + th + gap, twid, th, "lock", "隐私权限", v3, C_PURPLE_BG, C_PURPLE);
        tile(c, m + twid + gap, gridY + th + gap, twid, th, "trash", "垃圾清理", v4, C_ORANGE_BG, C_ORANGE);

        // quick
        float qy = gridY + th * 2 + gap + dp(30);
        text(c, "快捷工具", m, qy, dp(16), C_INK, true);
        text(c, "调用本机已有能力", w - m - dp(96), qy, dp(10), C_MUTED, false);
        float qcy = qy + dp(14);
        float qw = (w - m * 2 - gap * 2) / 3;
        float qh = dp(92);
        quick(c, m, qcy, qw, qh, "tool", "抓包中心", "流量审计 · 工具");
        quick(c, m + qw + gap, qcy, qw, qh, "net", "网络诊断", "DNS · 代理 · 延迟");
        quick(c, m + (qw + gap) * 2, qcy, qw, qh, "root", "Root 管理", report != null && report.root ? "已授权" : "未检测到");

        // device info entry
        float devTitle = qcy + qh + dp(26);
        text(c, "设备信息", m, devTitle, dp(16), C_INK, true);
        text(c, "最详细的本机档案", w - m - dp(104), devTitle, dp(10), C_MUTED, false);
        float devY = devTitle + dp(14);
        card(c, m, devY, w - m * 2, dp(76), dp(18));
        p.setColor(C_BLUE_BG);
        c.drawRoundRect(new RectF(m + dp(14), devY + dp(14), m + dp(62), devY + dp(62)), dp(14), dp(14), p);
        drawGlyph(c, "phone", m + dp(38), devY + dp(38), dp(24), C_BLUE);
        text(c, "设备详情", m + dp(76), devY + dp(32), dp(14), C_INK, true);
        text(c, "硬件 · 系统 · 电池 · 传感器 · 网络", m + dp(76), devY + dp(52), dp(9), C_MUTED, false);
        text(c, "查看 ›", w - m - dp(62), devY + dp(42), dp(11), C_TEAL_DARK, true);
        if (loadingDevice) text(c, "读取中…", w - m - dp(62), devY + dp(58), dp(8), C_MUTED, false);

        // advice
        float ay = devY + dp(76) + dp(26);
        text(c, "安全建议", m, ay, dp(16), C_INK, true);
        float acY = ay + dp(14);
        card(c, m, acY, w - m * 2, dp(104), dp(20));
        List<String> tips = tips();
        for (int i = 0; i < Math.min(2, tips.size()); i++) {
            float ty = acY + dp(30) + i * dp(40);
            p.setColor(C_TEAL);
            c.drawCircle(m + dp(18), ty - dp(4), dp(3), p);
            drawWrap(c, tips.get(i), m + dp(30), ty, w - m * 2 - dp(46), dp(11), 2, C_INK, dp(15));
        }
    }

    private List<String> tips() {
        List<String> list = new ArrayList<>();
        if (report == null) { list.add("正在读取应用与网络状态。"); return list; }
        if (report.riskCount > 0) list.add("发现 " + report.riskCount + " 个存在可疑行为的应用，点击「本地查杀」查看原因。");
        else list.add("未发现高风险应用，保持系统更新即可。");
        if (report.proxy || report.vpn) list.add("已检测到代理或 VPN 环境，抓包前请确认证书与目标应用。");
        else list.add("当前未设置系统代理；使用抓包工具时需在工具内手动配置。");
        if (report.root) list.add("设备已 Root，模块与全局权限会扩大攻击面，请只保留可信模块。");
        else list.add("设备未 Root，普通应用无法静默读取其他应用数据。");
        return list;
    }

    private void drawScan(Canvas c, int w) {
        header(c, w, "本地查杀", "只在本机分析，不上传应用清单", true);
        float m = dp(20);
        text(c, "设置", w - m - dp(38), dp(40), dp(11), C_TEAL_DARK, true);
        float y = dp(90);
        card(c, m, y, w - m * 2, dp(276), dp(24));

        if (scanning) {
            float cx = w / 2f, cy = y + dp(104), rr = dp(58);
            drawScoreRing(c, cx, cy, rr, scanPct, C_TEAL);
            textCenter(c, scanPct + "%", cx, cy + dp(8), dp(28), C_INK, true);
            textCenter(c, "正在体检", cx, cy + dp(26), dp(9), C_MUTED, false);
            textCenter(c, scanStage, w / 2f, y + dp(196), dp(13), C_INK, true);
            textCenter(c, report == null ? "正在读取应用清单" : "已读取 " + report.appCount + " 个应用，请稍候", w / 2f, y + dp(218), dp(10), C_MUTED, false);
            p.setColor(C_BORDER);
            c.drawRoundRect(new RectF(m + dp(24), y + dp(244), w - m - dp(24), y + dp(250)), dp(3), dp(3), p);
            p.setColor(C_TEAL);
            c.drawRoundRect(new RectF(m + dp(24), y + dp(244), m + dp(24) + (w - m * 2 - dp(48)) * scanPct / 100f, y + dp(250)), dp(3), dp(3), p);
            return;
        }

        if (report == null) {
            textCenter(c, "暂无结果", w / 2f, y + dp(130), dp(16), C_INK, true);
            return;
        }

        int score = report.score;
        int col = score >= 80 ? C_TEAL : (score >= 60 ? C_ORANGE : C_RED);
        drawScoreRing(c, m + dp(62), y + dp(64), dp(40), score, col);
        textCenter(c, String.valueOf(score), m + dp(62), y + dp(70), dp(25), C_INK, true);
        text(c, report.title, m + dp(118), y + dp(56), dp(18), C_INK, true);
        textFit(c, report.subtitle, m + dp(118), y + dp(78), w - m - dp(132), dp(10), C_MUTED, false);

        float sy = y + dp(124);
        stat(c, m + dp(18), sy, (w - m * 2 - dp(36)) / 4, "应用", String.valueOf(report.appCount), C_INK);
        stat(c, m + dp(18) + (w - m * 2 - dp(36)) / 4, sy, (w - m * 2 - dp(36)) / 4, "可疑", String.valueOf(report.riskCount), report.riskCount > 0 ? C_ORANGE : C_TEAL_DARK);
        stat(c, m + dp(18) + (w - m * 2 - dp(36)) * 2 / 4, sy, (w - m * 2 - dp(36)) / 4, "敏感权限", String.valueOf(report.permissionApps), C_PURPLE);
        stat(c, m + dp(18) + (w - m * 2 - dp(36)) * 3 / 4, sy, (w - m * 2 - dp(36)) / 4, "无障碍", String.valueOf(report.accessibilityApps), C_BLUE);

        float by = y + dp(196);
        pillFill(c, m + dp(18), by, w - m * 2 - dp(36), dp(42), C_TEAL, scanning ? "体检中…" : "重新体检", C_WHITE, dp(13));
        String mode = SelfCheck.modeName(scanMode);
        if (report != null && report.selfCheck != null) {
            mode += " · 自检 " + report.selfCheck.pass + " 通过";
        }
        textCenter(c, mode + " · 已信任 " + trusted.size() + " 个", w / 2f, y + dp(258), dp(9),
                scanMode == ScanSettings.MODE_FULL ? C_TEAL_DARK : C_MUTED, scanMode == ScanSettings.MODE_FULL);

        // list
        float ly = y + dp(276) + dp(30);
        text(c, report.risks.isEmpty() ? "未发现可疑应用" : "可疑应用 · " + report.risks.size(), m, ly, dp(16), C_INK, true);
        text(c, "点按详情 · 右侧信任", w - m - dp(100), ly, dp(10), C_MUTED, false);
        if (report.risks.isEmpty()) {
            float ey = ly + dp(16);
            card(c, m, ey, w - m * 2, dp(70), dp(18));
            text(c, "所有已安装应用均未命中本地风险特征。", m + dp(16), ey + dp(42), dp(11), C_MUTED, false);
            return;
        }
        for (int i = 0; i < report.risks.size(); i++) {
            GuardEngine.RiskApp ra = report.risks.get(i);
            float ry = ly + dp(16) + i * dp(74);
            card(c, m, ry, w - m * 2, dp(66), dp(16));
            float ix = m + dp(14), iy = ry + dp(33);
            p.setColor(ra.points >= 10 ? C_RED_BG : C_ORANGE_BG);
            c.drawRoundRect(new RectF(ix, iy - dp(17), ix + dp(34), iy + dp(17)), dp(10), dp(10), p);
            drawGlyph(c, "app", ix + dp(17), iy, dp(16), ra.points >= 10 ? C_RED : C_ORANGE);
            textFit(c, ra.label, ix + dp(44), ry + dp(26), w - m * 2 - dp(112), dp(12), C_INK, true);
            textFit(c, ra.reason, ix + dp(44), ry + dp(45), w - m * 2 - dp(124), dp(10), C_MUTED, false);
            textFitRight(c, "+" + ra.points, w - m - dp(12), ry + dp(22), dp(44), dp(11), ra.points >= 10 ? C_RED : C_ORANGE, true);
            pill(c, w - m - dp(54), ry + dp(36), dp(42), dp(22), C_TEAL_SOFT, "信任", C_TEAL_DARK, dp(9));
        }
    }

    private void drawSettings(Canvas c, int w) {
        header(c, w, "扫描设置", "三大模式、自动体检、可信应用与自检", true);
        float m = dp(20), y = dp(90);
        card(c, m, y, w - m * 2, dp(196), dp(24));
        text(c, "扫描模式", m + dp(16), y + dp(30), dp(14), C_INK, true);
        drawWrap(c, "紧急只显示高风险并跳过延迟检测；普通为强力驱动日常扫描；全方位额外读取 APK 结构并检查星云安全自身。",
                m + dp(16), y + dp(48), w - m * 2 - dp(32), dp(9), 3, C_MUTED, dp(13));
        float gap = dp(10);
        float pw = (w - m * 2 - dp(32) - gap * 2) / 3;
        float my = y + dp(94);
        String[] labels = {"紧急", "普通", "全方位"};
        int[] modes = {ScanSettings.MODE_EMERGENCY, ScanSettings.MODE_NORMAL, ScanSettings.MODE_FULL};
        for (int i = 0; i < 3; i++) {
            float px = m + dp(16) + i * (pw + gap);
            if (scanMode == modes[i]) pillFill(c, px, my, pw, dp(40), i == 0 ? C_ORANGE : C_TEAL, labels[i], C_WHITE, dp(10));
            else pill(c, px, my, pw, dp(40), C_BG1, labels[i], C_INK, dp(10));
        }
        text(c, "当前：" + SelfCheck.modeName(scanMode), m + dp(16), my + dp(64), dp(9),
                scanMode == ScanSettings.MODE_EMERGENCY ? C_ORANGE : C_TEAL_DARK, false);

        float y2 = y + dp(210);
        card(c, m, y2, w - m * 2, dp(250), dp(22));
        text(c, "启动时自动体检", m + dp(16), y2 + dp(32), dp(12), C_INK, true);
        text(c, "打开应用后自动运行一次", m + dp(16), y2 + dp(51), dp(9), C_MUTED, false);
        toggle(c, w - m - dp(60), y2 + dp(24), autoScan);
        p.setColor(C_BORDER);
        c.drawRect(m + dp(16), y2 + dp(68), w - m - dp(16), y2 + dp(69), p);

        text(c, "可信应用", m + dp(16), y2 + dp(91), dp(12), C_INK, true);
        text(c, trusted.isEmpty() ? "未添加，扫描会检查全部应用" : "已信任 " + trusted.size() + " 个，扫描时跳过",
                m + dp(16), y2 + dp(108), dp(9), C_MUTED, false);
        text(c, "管理 ›", w - m - dp(56), y2 + dp(96), dp(10), C_TEAL_DARK, true);

        p.setColor(C_BORDER);
        c.drawRect(m + dp(16), y2 + dp(124), w - m - dp(16), y2 + dp(125), p);
        text(c, "扫描历史", m + dp(16), y2 + dp(147), dp(12), C_INK, true);
        text(c, history.isEmpty() ? "暂无记录" : "最近 " + history.size() + " 次记录", m + dp(16), y2 + dp(164), dp(9), C_MUTED, false);
        text(c, "查看 ›", w - m - dp(56), y2 + dp(152), dp(10), C_TEAL_DARK, true);

        p.setColor(C_BORDER);
        c.drawRect(m + dp(16), y2 + dp(180), w - m - dp(16), y2 + dp(181), p);
        text(c, "自检与修复", m + dp(16), y2 + dp(203), dp(12), C_INK, true);
        String selfSub = selfCheck == null ? "尚未运行，可检查自身签名与配置"
                : selfCheck.pass + " 通过 · " + selfCheck.warn + " 警告 · " + selfCheck.fail + " 异常";
        textFit(c, selfSub, m + dp(16), y2 + dp(220), w - m * 2 - dp(74), dp(9), C_MUTED, false);
        text(c, "查看 ›", w - m - dp(56), y2 + dp(208), dp(10), C_TEAL_DARK, true);

        float y3 = y2 + dp(264);
        card(c, m, y3, w - m * 2, dp(112), dp(20));
        text(c, "说明", m + dp(16), y3 + dp(28), dp(12), C_INK, true);
        drawWrap(c, "三大模式都只在本机扫描，不上传应用清单。全方位结果仍是启发式判断；自检只检查星云安全自己的签名、APK、缓存和配置，不碰其他应用数据。",
                m + dp(16), y3 + dp(44), w - m * 2 - dp(32), dp(9), 3, C_MUTED, dp(14));
    }

    private void drawSelfCheck(Canvas c, int w) {
        header(c, w, "自检与修复", "检查星云安全自身，不碰其他应用", true);
        float m = dp(20), y = dp(90);
        if (selfCheck == null) {
            card(c, m, y, w - m * 2, dp(96), dp(20));
            text(c, "尚未自检", m + dp(16), y + dp(32), dp(14), C_INK, true);
            text(c, "检查签名、APK、版本、哈希库、可信引用、配置与缓存", m + dp(16), y + dp(52), dp(9), C_MUTED, false);
            pillFill(c, m + dp(16), y + dp(64), w - m * 2 - dp(32), dp(38), C_TEAL,
                    repairing ? "检查中…" : "运行自检", C_WHITE, dp(11));
            return;
        }

        card(c, m, y, w - m * 2, dp(96), dp(20));
        text(c, "自检结果", m + dp(16), y + dp(30), dp(14), C_INK, true);
        String summary = selfCheck.pass + " 通过 · " + selfCheck.warn + " 警告 · " + selfCheck.fail + " 异常";
        text(c, summary, m + dp(16), y + dp(52), dp(12), selfCheck.fail > 0 ? C_RED : (selfCheck.warn > 0 ? C_ORANGE : C_TEAL_DARK), true);
        String cert = selfCheck.certSha == null ? "未知" : selfCheck.certSha;
        textFit(c, "证书 " + cert.substring(0, Math.min(16, cert.length())) + "…", m + dp(16), y + dp(72),
                w - m * 2 - dp(32), dp(9), C_MUTED, false);

        float ly = y + dp(108);
        for (int i = 0; i < selfCheck.items.size(); i++) {
            SelfCheck.Item it = selfCheck.items.get(i);
            float ry = ly + i * dp(64);
            card(c, m, ry, w - m * 2, dp(56), dp(14));
            int col = it.state == SelfCheck.PASS ? C_TEAL : (it.state == SelfCheck.WARN ? C_ORANGE : C_RED);
            p.setColor(it.state == SelfCheck.PASS ? C_TEAL_SOFT : (it.state == SelfCheck.WARN ? C_ORANGE_BG : C_RED_BG));
            c.drawCircle(m + dp(26), ry + dp(28), dp(11), p);
            textCenter(c, it.state == SelfCheck.PASS ? "✓" : (it.state == SelfCheck.WARN ? "!" : "×"),
                    m + dp(26), ry + dp(32), dp(13), col, true);
            textFit(c, it.title, m + dp(46), ry + dp(23), w - m * 2 - dp(120), dp(11), C_INK, true);
            textFit(c, it.detail, m + dp(46), ry + dp(41), w - m * 2 - dp(120), dp(9), C_MUTED, false);
            text(c, it.state == SelfCheck.PASS ? "通过" : (it.state == SelfCheck.WARN ? "警告" : "异常"),
                    w - m - dp(42), ry + dp(33), dp(9), col, true);
        }

        float by = ly + selfCheck.items.size() * dp(64) + dp(12);
        pillFill(c, m, by, w - m * 2, dp(44), repairing ? C_MUTED : C_TEAL,
                repairing ? "修复中…" : "一键修复", C_WHITE, dp(12));
        textCenter(c, "只清理本应用缓存、失效可信引用和损坏历史记录", w / 2f, by + dp(64), dp(9), C_MUTED, false);
    }

    private void drawTrust(Canvas c, int w) {
        header(c, w, "可信应用", "被信任的应用不参与风险评分", true);
        float m = dp(20), y = dp(90);
        if (trusted.isEmpty()) {
            card(c, m, y, w - m * 2, dp(86), dp(18));
            text(c, "暂无可信应用", m + dp(16), y + dp(34), dp(13), C_INK, true);
            text(c, "在查杀结果右侧点「信任」即可添加", m + dp(16), y + dp(54), dp(9), C_MUTED, false);
            return;
        }
        float ly = y + dp(54);
        for (int i = 0; i < trusted.size(); i++) {
            TrustStore.Entry e = trusted.get(i);
            float ry = ly + i * dp(74);
            card(c, m, ry, w - m * 2, dp(66), dp(16));
            float ix = m + dp(14), iy = ry + dp(33);
            p.setColor(C_PURPLE_BG);
            c.drawRoundRect(new RectF(ix, iy - dp(17), ix + dp(34), iy + dp(17)), dp(10), dp(10), p);
            drawGlyph(c, "lock", ix + dp(17), iy, dp(15), C_PURPLE);
            textFit(c, e.label, ix + dp(44), ry + dp(26), w - m * 2 - dp(114), dp(12), C_INK, true);
            textFit(c, e.pkg, ix + dp(44), ry + dp(45), w - m * 2 - dp(114), dp(9), C_MUTED, false);
            pill(c, w - m - dp(56), ry + dp(22), dp(44), dp(22), C_RED_BG, "移除", C_RED, dp(9));
        }
    }

    private void drawHistory(Canvas c, int w) {
        header(c, w, "扫描历史", "最近 8 次本机体检，只保存在本机", true);
        float m = dp(20);
        text(c, "清空", w - m - dp(36), dp(40), dp(11), C_RED, true);
        float y = dp(90);
        if (history.isEmpty()) {
            card(c, m, y, w - m * 2, dp(86), dp(18));
            text(c, "暂无扫描记录", m + dp(16), y + dp(34), dp(13), C_INK, true);
            text(c, "完成一次体检后会自动记录在这里", m + dp(16), y + dp(54), dp(9), C_MUTED, false);
            return;
        }
        float ly = y + dp(42);
        SimpleDateFormat fmt = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);
        for (int i = 0; i < history.size(); i++) {
            ScanHistory.Entry e = history.get(i);
            float ry = ly + i * dp(80);
            card(c, m, ry, w - m * 2, dp(72), dp(17));
            int col = e.score >= 80 ? C_TEAL : (e.score >= 60 ? C_ORANGE : C_RED);
            drawScoreRing(c, m + dp(36), ry + dp(36), dp(19), e.score, col);
            textCenter(c, String.valueOf(e.score), m + dp(36), ry + dp(40), dp(11), C_INK, true);
            text(c, fmt.format(new Date(e.time)), m + dp(68), ry + dp(27), dp(11), C_INK, true);
            text(c, "风险 " + e.riskCount + " · 应用 " + e.appCount + " · " + ScanHistory.shortModeLabel(e.mode),
                    m + dp(68), ry + dp(46), dp(9), e.riskCount > 0 ? C_ORANGE : C_MUTED, false);
            textFitRight(c, e.durationMs > 0 ? String.format(Locale.CHINA, "%.1fs", e.durationMs / 1000f) : "—",
                    w - m - dp(12), ry + dp(38), dp(46), dp(9), C_MUTED, false);
        }
    }

    private void toggle(Canvas c, float x, float y, boolean on) {
        p.setColor(on ? C_TEAL : C_BORDER);
        c.drawRoundRect(new RectF(x, y, x + dp(44), y + dp(24)), dp(12), dp(12), p);
        p.setColor(C_WHITE);
        c.drawCircle(x + (on ? dp(32) : dp(12)), y + dp(12), dp(8), p);
    }

    private void drawTools(Canvas c, int w) {
        header(c, w, "工具挂载", "识别并拉起已安装的抓包、ADB、Root 工具", false);
        float m = dp(20);
        float y = dp(88);
        card(c, m, y, w - m * 2, dp(56), dp(16));
        text(c, "只调用外部应用，不读取其进程、证书或流量内容", m + dp(16), y + dp(34), dp(10), C_MUTED, false);

        float ly = y + dp(52) + dp(22);
        text(c, "已识别工具", m, ly, dp(15), C_INK, true);
        text(c, tools.size() + " 个", w - m - dp(30), ly, dp(10), C_MUTED, false);
        if (tools.isEmpty()) {
            card(c, m, ly + dp(14), w - m * 2, dp(70), dp(16));
            text(c, "正在扫描，或本机没有已安装的调试工具。", m + dp(16), ly + dp(56), dp(10), C_MUTED, false);
            return;
        }
        for (int i = 0; i < tools.size(); i++) {
            ToolRegistry.Tool t = tools.get(i);
            float ry = ly + dp(14) + i * dp(78);
            card(c, m, ry, w - m * 2, dp(68), dp(16));
            float ix = m + dp(14), iy = ry + dp(34);
            p.setColor(kindBg(t.kind));
            c.drawRoundRect(new RectF(ix, iy - dp(18), ix + dp(36), iy + dp(18)), dp(11), dp(11), p);
            drawGlyph(c, kindGlyph(t.kind), ix + dp(18), iy, dp(17), kindColor(t.kind));
            textFit(c, t.label, ix + dp(46), ry + dp(27), w - m * 2 - dp(116), dp(12), t.installed ? C_INK : C_MUTED, true);
            String sub = t.kind + (t.installed ? " · 已安装" : " · 未安装");
            text(c, sub, ix + dp(46), ry + dp(46), dp(9), t.installed ? C_TEAL_DARK : C_MUTED, false);
            text(c, "›", w - m - dp(16), ry + dp(40), dp(20), t.installed ? C_TEAL : 0xFFB9C7C0, false);
        }

        float fy = ly + dp(14) + tools.size() * dp(78) + dp(10);
        pill(c, m, fy, w - m * 2, dp(44), C_WHITE, "找不到？手动绑定已安装应用", C_INK, dp(11));
        textCenter(c, "例如名字记不清的抓包或网络调试应用", w / 2f, fy + dp(64), dp(9), C_MUTED, false);
    }

    private void drawRoot(Canvas c, int w) {
        header(c, w, "Root 管理", "状态检测与模块查看，不代替 Root 授权", false);
        float m = dp(20);
        float y = dp(90);
        boolean root = report != null && report.root;
        card(c, m, y, w - m * 2, dp(190), dp(24));
        float ix = m + dp(24), iy = y + dp(44);
        p.setColor(root ? C_TEAL_SOFT : 0xFFF1F4F2);
        c.drawRoundRect(new RectF(ix, iy, ix + dp(52), iy + dp(52)), dp(16), dp(16), p);
        drawGlyph(c, "key", ix + dp(26), iy + dp(26), dp(28), root ? C_TEAL_DARK : C_MUTED);
        text(c, root ? "Root 已授权" : "未检测到 Root", ix + dp(68), iy + dp(20), dp(16), C_INK, true);
        textFit(c, root ? (report.magisk ? "Magisk " + report.magiskVersion : "非 Magisk 环境") : "普通应用无法静默提权", ix + dp(68), iy + dp(42), w - m - ix - dp(82), dp(10), C_MUTED, false);
        if (root) {
            text(c, report.modules.size() + " 个模块", ix + dp(68), iy + dp(60), dp(10), C_TEAL_DARK, false);
        }

        float by = y + dp(118);
        float bw = (w - m * 2 - dp(28) - dp(10)) / 2;
        if (root) {
            pillFill(c, m + dp(14), by, bw, dp(40), C_TEAL, "打开 Root 管理器", C_WHITE, dp(11));
            pill(c, m + dp(14) + bw + dp(10), by, bw, dp(40), C_WHITE, "重新检测", C_INK, dp(11));
        } else {
            pillFill(c, m + dp(14), by, bw, dp(40), C_TEAL, "重新检测", C_WHITE, dp(11));
            pill(c, m + dp(14) + bw + dp(10), by, bw, dp(40), C_WHITE, "了解 Root", C_INK, dp(11));
        }

        float my = y + dp(206);
        if (root && report != null && !report.modules.isEmpty()) {
            text(c, "已加载模块", m, my, dp(15), C_INK, true);
            int n = Math.min(8, report.modules.size());
            for (int i = 0; i < n; i++) {
                float ry = my + dp(14) + i * dp(44);
                card(c, m, ry, w - m * 2, dp(38), dp(12));
                p.setColor(C_TEAL);
                c.drawCircle(m + dp(16), ry + dp(19), dp(3), p);
                textFit(c, report.modules.get(i), m + dp(28), ry + dp(24), w - m * 2 - dp(40), dp(11), C_INK, false);
            }
            my = my + dp(14) + n * dp(44) + dp(20);
        } else if (!root) {
            card(c, m, my, w - m * 2, dp(90), dp(18));
            text(c, "检测说明", m + dp(16), my + dp(30), dp(12), C_INK, true);
            drawWrap(c, "星云安全通过 su -c id 检测是否已授权，不会尝试绕过系统或自动提权。需要 Root 请使用 Magisk / KernelSU / APatch。", m + dp(16), my + dp(52), w - m * 2 - dp(32), dp(10), 2, C_MUTED, dp(14));
            my += dp(112);
        }

        text(c, "安全边界", m, my + dp(4), dp(15), C_INK, true);
        card(c, m, my + dp(16), w - m * 2, dp(104), dp(18));
        drawWrap(c, "Root 会取消应用沙箱隔离。请只授予可信应用，定期清理不再使用的模块，并保持系统安全补丁更新。", m + dp(16), my + dp(44), w - m * 2 - dp(32), dp(10), 3, C_MUTED, dp(14));
    }

    private void drawNetwork(Canvas c, int w) {
        header(c, w, "网络诊断", "查看当前链路、代理与 DNS，并调用抓包工具", false);
        float m = dp(20);
        float y = dp(90);
        card(c, m, y, w - m * 2, dp(214), dp(24));
        text(c, report == null ? "未知" : report.networkType, m + dp(18), y + dp(38), dp(18), C_INK, true);
        String st = report == null ? "正在读取" : (report.proxy || report.vpn ? "存在代理或 VPN" : "直连");
        pill(c, w - m - dp(16) - dp(104), y + dp(18), dp(104), dp(26), report != null && (report.proxy || report.vpn) ? C_ORANGE_BG : C_TEAL_SOFT, st, report != null && (report.proxy || report.vpn) ? 0xFFB4741B : C_TEAL_DARK, dp(9));
        netRow(c, m + dp(18), y + dp(72), w - m * 2 - dp(36), "系统代理", report == null ? "读取中" : report.proxyText);
        netRow(c, m + dp(18), y + dp(104), w - m * 2 - dp(36), "DNS", report == null ? "读取中" : report.dns);
        netRow(c, m + dp(18), y + dp(136), w - m * 2 - dp(36), "网络延迟", report == null || report.latency < 0 ? "不可达" : report.latency + " ms");
        netRow(c, m + dp(18), y + dp(168), w - m * 2 - dp(36), "VPN", report != null && report.vpn ? "已开启" : "未开启");

        float by = y + dp(214) + dp(12);
        pillFill(c, m, by, w - m * 2, dp(42), C_TEAL, "重新检测网络", C_WHITE, dp(12));

        float ty = by + dp(72);
        text(c, "网络调试工具", m, ty, dp(15), C_INK, true);
        text(c, "点按直接拉起", w - m - dp(70), ty, dp(10), C_MUTED, false);
        List<ToolRegistry.Tool> nt = netTools();
        if (nt.isEmpty()) {
            text(c, "本机暂未发现抓包或弱网工具。", m, ty + dp(28), dp(10), C_MUTED, false);
        }
        for (int i = 0; i < nt.size(); i++) {
            ToolRegistry.Tool t = nt.get(i);
            float ry = ty + dp(14) + i * dp(76);
            card(c, m, ry, w - m * 2, dp(66), dp(16));
            float ix = m + dp(14), iy = ry + dp(33);
            p.setColor(C_BLUE_BG);
            c.drawRoundRect(new RectF(ix, iy - dp(17), ix + dp(34), iy + dp(17)), dp(10), dp(10), p);
            drawGlyph(c, "net", ix + dp(17), iy, dp(16), C_BLUE);
            textFit(c, t.label, ix + dp(44), ry + dp(26), w - m * 2 - dp(100), dp(12), C_INK, true);
            text(c, t.kind + (t.installed ? " · 已安装" : " · 未安装"), ix + dp(44), ry + dp(45), dp(9), t.installed ? C_TEAL_DARK : C_MUTED, false);
            text(c, "›", w - m - dp(16), ry + dp(39), dp(20), C_TEAL, false);
        }

        float ay = ty + dp(14) + Math.max(1, nt.size()) * dp(76) + dp(20);
        text(c, "排障建议", m, ay, dp(15), C_INK, true);
        card(c, m, ay + dp(14), w - m * 2, dp(104), dp(18));
        drawWrap(c, "· 抓包需目标应用信任用户证书；Android 7 以上默认不信任用户证书。\n· 若代理无法生效，检查是否有 VPN 抢占链路。\n· 延迟异常时先切换 Wi-Fi / 移动数据对比。", m + dp(16), ay + dp(40), w - m * 2 - dp(32), dp(10), 4, C_MUTED, dp(15));
    }

    private void drawPrivacy(Canvas c, int w) {
        header(c, w, "隐私权限", "按已安装应用统计敏感权限与无障碍服务", false);
        float m = dp(20);
        float y = dp(90);
        card(c, m, y, w - m * 2, dp(92), dp(20));
        int pa = report == null ? 0 : report.permissionApps;
        int aa = report == null ? 0 : report.accessibilityApps;
        text(c, String.valueOf(pa), m + dp(20), y + dp(48), dp(28), C_PURPLE, true);
        text(c, "个应用申请多项敏感权限", m + dp(20), y + dp(68), dp(10), C_MUTED, false);
        text(c, String.valueOf(aa), m + dp(20) + (w - m * 2) / 2, y + dp(48), dp(28), C_BLUE, true);
        text(c, "个无障碍服务注册", m + dp(20) + (w - m * 2) / 2, y + dp(68), dp(10), C_MUTED, false);

        float ly = y + dp(120);
        text(c, "需要关注的应用", m, ly, dp(15), C_INK, true);
        int riskCount = report == null ? 0 : report.risks.size();
        if (riskCount == 0) {
            card(c, m, ly + dp(14), w - m * 2, dp(76), dp(16));
            text(c, "没有应用同时命中多项敏感权限。", m + dp(16), ly + dp(58), dp(10), C_MUTED, false);
        }
        for (int i = 0; i < riskCount; i++) {
            GuardEngine.RiskApp ra = report.risks.get(i);
            float ry = ly + dp(14) + i * dp(74);
            card(c, m, ry, w - m * 2, dp(66), dp(16));
            p.setColor(C_PURPLE_BG);
            c.drawRoundRect(new RectF(m + dp(14), ry + dp(15), m + dp(50), ry + dp(51)), dp(10), dp(10), p);
            drawGlyph(c, "lock", m + dp(32), ry + dp(33), dp(16), C_PURPLE);
            textFit(c, ra.label, m + dp(60), ry + dp(27), w - m * 2 - dp(92), dp(12), C_INK, true);
            textFit(c, ra.reason, m + dp(60), ry + dp(46), w - m * 2 - dp(76), dp(9), C_MUTED, false);
            text(c, "›", w - m - dp(14), ry + dp(38), dp(18), C_MUTED, false);
        }

        // 高危权限明细入口
        float by = ly + dp(14) + (riskCount == 0 ? dp(76) : riskCount * dp(74)) + dp(18);
        pillFill(c, m, by, w - m * 2, dp(46), C_TEAL, "高危权限明细", C_WHITE, dp(13));
        textCenter(c, "逐项查看谁在读取短信、定位、麦克风", w / 2f, by + dp(64), dp(9), C_MUTED, false);
    }

    private void drawPermissions(Canvas c, int w) {
        header(c, w, "权限审计", "按授权结果统计，只看第三方应用", true);
        float m = dp(20);
        float y = dp(90);
        PermissionAudit.Report r = permissionReport;
        if (r == null) {
            card(c, m, y, w - m * 2, dp(120), dp(20));
            textCenter(c, loadingPermissions ? "正在统计权限授权…" : "暂无数据", w / 2f, y + dp(66), dp(12), C_MUTED, false);
            return;
        }

        card(c, m, y, w - m * 2, dp(118), dp(20));
        text(c, String.valueOf(r.score), m + dp(20), y + dp(52), dp(32), r.score >= 80 ? C_TEAL : (r.score >= 60 ? C_ORANGE : C_RED), true);
        text(c, "权限分", m + dp(20), y + dp(72), dp(10), C_MUTED, false);
        text(c, r.totalGranted + " 次授权", m + dp(110), y + dp(44), dp(13), C_INK, true);
        text(c, r.holders + " 个应用权限堆叠", m + dp(110), y + dp(64), dp(10), C_MUTED, false);
        text(c, r.accessibilityCount + " 个无障碍 · " + r.adminCount + " 个设备管理员", m + dp(110), y + dp(86), dp(10), C_MUTED, false);
        text(c, "点任意一行去系统设置", m + dp(20), y + dp(106), dp(9), C_MUTED, false);

        float ly = y + dp(132);
        text(c, "敏感权限明细", m, ly, dp(15), C_INK, true);
        if (r.items.isEmpty()) {
            card(c, m, ly + dp(14), w - m * 2, dp(76), dp(16));
            text(c, "没有第三方应用持有下列敏感权限。", m + dp(16), ly + dp(58), dp(10), C_MUTED, false);
            return;
        }

        for (int i = 0; i < r.items.size(); i++) {
            PermissionAudit.Item it = r.items.get(i);
            float ry = ly + dp(34) + i * dp(84);
            card(c, m, ry, w - m * 2, dp(76), dp(16));
            boolean high = "高".equals(it.risk);
            p.setColor(high ? C_RED_BG : C_ORANGE_BG);
            c.drawRoundRect(new RectF(m + dp(14), ry + dp(14), m + dp(50), ry + dp(50)), dp(10), dp(10), p);
            drawGlyph(c, "lock", m + dp(32), ry + dp(32), dp(16), high ? C_RED : C_ORANGE);
            textFit(c, it.label, m + dp(60), ry + dp(28), w - m * 2 - dp(150), dp(12), C_INK, true);
            String names = it.apps.isEmpty() ? "无" : android.text.TextUtils.join("、", it.apps);
            textFit(c, it.count + " 个 · " + names, m + dp(60), ry + dp(47), w - m * 2 - dp(150), dp(9), C_MUTED, false);
            pill(c, w - m - dp(58), ry + dp(18), dp(44), dp(22), high ? C_RED_BG : C_ORANGE_BG, it.risk + "危", high ? C_RED : C_ORANGE, dp(9));
            textFitRight(c, it.systemCount > 0 ? "含系统 " + it.systemCount : "", w - m - dp(14), ry + dp(62), dp(70), dp(8), C_MUTED, false);
        }
        textCenter(c, "统计口径：checkPermission 返回已授予，系统应用单独计数", w / 2f,
                ly + dp(34) + r.items.size() * dp(84) + dp(30), dp(9), C_MUTED, false);
    }

    private void drawJunk(Canvas c, int w) {
        header(c, w, "垃圾清理", "仅清理本应用可安全访问的缓存", false);
        float m = dp(20);
        float y = dp(90);
        card(c, m, y, w - m * 2, dp(320), dp(24));
        long total = report == null ? 0 : report.totalBytes;
        long free = report == null ? 0 : report.freeBytes;
        long cache = report == null ? 0 : report.cacheBytes;
        text(c, report == null ? "—" : GuardEngine.bytes(cache), m + dp(20), y + dp(56), dp(32), C_INK, true);
        text(c, "可清理缓存", m + dp(20), y + dp(78), dp(10), C_MUTED, false);

        float barY = y + dp(104);
        float barW = w - m * 2 - dp(40);
        p.setColor(0xFFEDF3F0);
        c.drawRoundRect(new RectF(m + dp(20), barY, m + dp(20) + barW, barY + dp(10)), dp(5), dp(5), p);
        if (total > 0) {
            float used = (float) ((total - free) / (double) total) * barW;
            p.setColor(C_TEAL);
            c.drawRoundRect(new RectF(m + dp(20), barY, m + dp(20) + used, barY + dp(10)), dp(5), dp(5), p);
            p.setColor(C_ORANGE);
            float cw = Math.min(used, (float) (cache / (double) total) * barW);
            c.drawRoundRect(new RectF(m + dp(20), barY, m + dp(20) + cw, barY + dp(10)), dp(5), dp(5), p);
        }
        text(c, "已用 " + GuardEngine.bytes(total - free) + " / " + GuardEngine.bytes(total), m + dp(20), barY + dp(28), dp(9), C_MUTED, false);
        text(c, "缓存占比", w - m - dp(80), barY + dp(28), dp(9), C_ORANGE, false);

        float by = y + dp(166);
        pillFill(c, m + dp(20), by, w - m * 2 - dp(40), dp(44), C_TEAL, cleaning ? "清理中…" : "清理本应用缓存", C_WHITE, dp(12));

        card(c, m + dp(20), y + dp(226), w - m * 2 - dp(40), dp(74), dp(16));
        text(c, "清理范围", m + dp(34), y + dp(252), dp(11), C_INK, true);
        drawWrap(c, "只删除星云安全自己的 cache 目录，不动其他应用数据；清理其他应用缓存需要系统权限或 Root。", m + dp(34), y + dp(270), w - m * 2 - dp(68), dp(9), 2, C_MUTED, dp(13));
        if (lastFreed > 0) text(c, "上次清理 " + GuardEngine.bytes(lastFreed), m + dp(20), y + dp(310), dp(9), C_TEAL_DARK, false);
    }

    private void drawDevice(Canvas c, int w) {
        header(c, w, "设备详情", "硬件 · 系统 · 电池 · 传感器 · 网络", true);
        float m = dp(20);
        // copy pill
        pill(c, w - m - dp(76), dp(12), dp(76), dp(30), C_WHITE, "复制", C_INK, dp(10));
        float y = dp(90);
        card(c, m, y, w - m * 2, dp(94), dp(20));
        p.setColor(C_BLUE_BG);
        c.drawRoundRect(new RectF(m + dp(16), y + dp(16), m + dp(62), y + dp(62)), dp(14), dp(14), p);
        drawGlyph(c, "phone", m + dp(39), y + dp(39), dp(24), C_BLUE);
        textFit(c, safe(Build.MANUFACTURER) + " " + safe(Build.MODEL), m + dp(76), y + dp(34), w - m * 2 - dp(156), dp(15), C_INK, true);
        textFit(c, "Android " + Build.VERSION.RELEASE + " · API " + Build.VERSION.SDK_INT + " · " + Build.DEVICE, m + dp(76), y + dp(54), w - m * 2 - dp(156), dp(9), C_MUTED, false);
        int count = 0;
        if (deviceSections != null) for (DeviceInspector.Section sec : deviceSections) count += sec.rows.size();
        pill(c, w - m - dp(14) - dp(70), y + dp(16), dp(70), dp(26), C_TEAL_SOFT, count + " 项", C_TEAL_DARK, dp(9));
        textFit(c, "全部数据只在本机展示，可一键复制", m + dp(16), y + dp(80), w - m * 2 - dp(32), dp(9), C_MUTED, false);

        if (deviceSections == null) {
            card(c, m, y + dp(110), w - m * 2, dp(88), dp(18));
            textCenter(c, loadingDevice ? "正在读取设备信息…" : "暂无设备信息", w / 2f, y + dp(160), dp(12), C_MUTED, false);
            return;
        }

        float sy = y + dp(94) + dp(22);
        for (DeviceInspector.Section sec : deviceSections) {
            textFit(c, sec.title, m, sy, w - m * 2 - dp(70), dp(15), C_INK, true);
            text(c, sec.rows.size() + " 项", w - m - dp(20), sy, dp(9), C_MUTED, false);
            float cy = sy + dp(14);
            float ch = sec.rows.size() * dp(42) + dp(16);
            card(c, m, cy, w - m * 2, ch, dp(16));
            float maxLabel = (w - m * 2) * 0.44f;
            float valueRight = w - m - dp(14);
            for (int i = 0; i < sec.rows.size(); i++) {
                DeviceInspector.Row row = sec.rows.get(i);
                float ry = cy + dp(8) + i * dp(42);
                textFit(c, row.label, m + dp(14), ry + dp(20), maxLabel, dp(10), C_MUTED, false);
                float vx = m + dp(14) + maxLabel + dp(8);
                textFitRight(c, row.value, valueRight, ry + dp(20), valueRight - vx, dp(10), C_INK, false);
                if (i < sec.rows.size() - 1) {
                    p.setColor(0xFFF0F5F2);
                    c.drawRect(m + dp(14), ry + dp(32), w - m - dp(14), ry + dp(33), p);
                }
            }
            sy = cy + ch + dp(16);
        }
        textCenter(c, "受 Android 隐私限制，IMEI、序列号、手机号等不会向普通应用开放。", w / 2f, sy + dp(16), dp(9), C_MUTED, false);
    }

    private void drawPicker(Canvas c, int w) {
        header(c, w, "手动绑定", "选择任意已安装应用，星云安全只负责拉起", true);
        float m = dp(20);
        float y = dp(90);
        if (loadingApps) {
            textCenter(c, "正在读取应用列表…", w / 2f, y + dp(90), dp(12), C_MUTED, false);
            return;
        }
        if (allApps == null || allApps.isEmpty()) {
            textCenter(c, "没有可启动的应用", w / 2f, y + dp(90), dp(12), C_MUTED, false);
            return;
        }
        text(c, allApps.size() + " 个可启动应用", m, y, dp(12), C_INK, true);
        text(c, "按名称排序", w - m - dp(60), y, dp(9), C_MUTED, false);
        for (int i = 0; i < allApps.size(); i++) {
            ToolRegistry.Tool t = allApps.get(i);
            float ry = y + dp(14) + i * dp(66);
            c.drawRect(m, ry + dp(54), w - m, ry + dp(55), setPaint(C_BORDER));
            textFit(c, t.label, m + dp(6), ry + dp(30), w - m * 2 - dp(130), dp(12), C_INK, false);
            textFit(c, t.pkg, m + dp(6), ry + dp(45), w - m * 2 - dp(130), dp(8), C_MUTED, false);
            text(c, "打开", w - m - dp(6), ry + dp(36), dp(10), C_TEAL_DARK, true);
        }
    }

    private void drawCapture(Canvas c, int w) {
        float m = dp(20);
        header(c, w, "抓包中心", "本机抓包 · 流量审计 · 不做静默上传", true);

        float y = dp(78);
        card(c, m, y, w - m * 2, dp(146), dp(22));
        text(c, "流量审计", m + dp(18), y + dp(28), dp(15), C_INK, true);
        text(c, "本次开机累计", w - m - dp(18), y + dp(28), dp(9), C_MUTED, false);
        long rx = TrafficStats.getTotalRxBytes();
        long tx = TrafficStats.getTotalTxBytes();
        long mrx = TrafficStats.getMobileRxBytes();
        long mtx = TrafficStats.getMobileTxBytes();
        float c1 = m + dp(18), c2 = m + (w - m * 2) / 2f + dp(8);
        traffic(c, "总接收", trafficText(rx), c1, y + dp(58), (w - m * 2) / 2f - dp(26), C_TEAL_DARK);
        traffic(c, "总发送", trafficText(tx), c2, y + dp(58), (w - m * 2) / 2f - dp(26), C_BLUE);
        traffic(c, "移动接收", trafficText(mrx), c1, y + dp(104), (w - m * 2) / 2f - dp(26), C_ORANGE);
        traffic(c, "移动发送", trafficText(mtx), c2, y + dp(104), (w - m * 2) / 2f - dp(26), C_PURPLE);
        p.setColor(C_BORDER);
        c.drawRect(m + dp(18), y + dp(92), w - m - dp(18), y + dp(93), p);

        float ey = y + dp(146) + dp(12);
        card(c, m, ey, w - m * 2, dp(104), dp(18));
        text(c, "抓包环境", m + dp(18), ey + dp(27), dp(14), C_INK, true);
        String env = report == null ? "待检测" : (report.vpn ? "VPN 已开启" : (report.proxy ? "代理已设置" : "直连"));
        textFitRight(c, env, w - m - dp(18), ey + dp(27), dp(130), dp(10), report != null && (report.vpn || report.proxy) ? C_ORANGE : C_TEAL_DARK, true);
        netRow(c, m + dp(18), ey + dp(48), w - m * 2 - dp(36), "VPN", report == null ? "—" : (report.vpn ? "已开启" : "未开启"));
        netRow(c, m + dp(18), ey + dp(66), w - m * 2 - dp(36), "系统代理", report == null ? "—" : report.proxyText);
        text(c, "已装抓包工具 " + captureTools().size() + " 个", m + dp(18), ey + dp(96), dp(9), C_MUTED, false);

        float ty = ey + dp(104) + dp(20);
        text(c, "抓包工具", m, ty + dp(14), dp(15), C_INK, true);
        text(c, "只做显式启动，不读取对方流量", w - m - dp(140), ty + dp(14), dp(8), C_MUTED, false);
        List<ToolRegistry.Tool> ct = captureTools();
        if (ct.isEmpty()) {
            card(c, m, ty + dp(24), w - m * 2, dp(48), dp(14));
            text(c, "未发现抓包工具，可在「工具」页手动绑定。", m + dp(14), ty + dp(54), dp(10), C_MUTED, false);
        } else {
            for (int i = 0; i < Math.min(5, ct.size()); i++) {
                ToolRegistry.Tool t = ct.get(i);
                float ry = ty + dp(24) + i * dp(64);
                card(c, m, ry, w - m * 2, dp(56), dp(14));
                p.setColor(C_BLUE_BG);
                c.drawRoundRect(new RectF(m + dp(12), ry + dp(12), m + dp(46), ry + dp(46)), dp(10), dp(10), p);
                drawGlyph(c, "net", m + dp(29), ry + dp(29), dp(15), C_BLUE);
                textFit(c, t.label, m + dp(58), ry + dp(24), w - m * 2 - dp(132), dp(12), C_INK, true);
                textFit(c, t.pkg, m + dp(58), ry + dp(42), w - m * 2 - dp(132), dp(8), C_MUTED, false);
                text(c, "打开 ›", w - m - dp(58), ry + dp(32), dp(10), C_TEAL_DARK, true);
            }
        }

        float cy = ty + dp(24) + Math.max(1, Math.min(5, ct.size())) * dp(64) + dp(12);
        card(c, m, cy, w - m * 2, dp(86), dp(18));
        text(c, "云端抓包", m + dp(16), cy + dp(28), dp(14), C_INK, true);
        textFit(c, "需要你自建采集端地址与 Token；当前不做静默上传。", m + dp(16), cy + dp(50),
                w - m * 2 - dp(96), dp(9), C_MUTED, false);
        pill(c, w - m - dp(78), cy + dp(16), dp(62), dp(28), C_BLUE_BG, "说明", C_BLUE, dp(10));
    }

    private void traffic(Canvas c, String label, String value, float x, float y, float maxW, int color) {
        text(c, label, x, y, dp(9), C_MUTED, false);
        textFit(c, value, x, y + dp(26), maxW, dp(19), color, true);
    }

    private String trafficText(long v) {
        if (v < 0) return "不支持";
        return GuardEngine.bytes(v);
    }

    private List<ToolRegistry.Tool> captureTools() {
        List<ToolRegistry.Tool> list = new ArrayList<>();
        if (tools == null) return list;
        for (ToolRegistry.Tool t : tools) if (t.installed && "抓包".equals(t.kind)) list.add(t);
        return list;
    }

    private void drawEngine(Canvas c, int w) {
        float m = dp(20);
        header(c, w, "引擎中心", "多层检测 · 全部本地执行", true);

        float hy = dp(78), hh = dp(122);
        card(c, m, hy, w - m * 2, hh, dp(22));
        p.setColor(C_TEAL_SOFT);
        c.drawRoundRect(new RectF(m + dp(16), hy + dp(18), m + dp(62), hy + dp(64)), dp(16), dp(16), p);
        drawGlyph(c, "engine", m + dp(39), hy + dp(41), dp(23), C_TEAL_DARK);
        text(c, "5 个", m + dp(76), hy + dp(42), dp(23), C_INK, true);
        text(c, "检测引擎", m + dp(128), hy + dp(42), dp(11), C_MUTED, false);
        String status = enginesRunning ? engineStage + " " + enginePct + "%" : "先跑引擎，再看结论";
        textFit(c, status, m + dp(76), hy + dp(66), w - m * 2 - dp(160), dp(10), C_MUTED, false);
        float bw = dp(122), bh = dp(40);
        float bx = w - m - dp(14) - bw, by = hy + hh - dp(14) - bh;
        pillFill(c, bx, by, bw, bh, enginesRunning ? C_TEAL_SOFT : C_TEAL,
                enginesRunning ? "运行中…" : "运行全部", enginesRunning ? C_TEAL_DARK : C_WHITE, dp(12));
        if (enginesRunning) {
            p.setColor(0x331A8F70);
            c.drawRoundRect(new RectF(bx, by + bh - dp(4), bx + bw * enginePct / 100f, by + bh), dp(2), dp(2), p);
        }

        float ey = hy + hh + dp(12);
        engineCard(c, m, ey, w - m * 2, "shield", "行为启发式",
                "权限组合 · 无障碍 · 未知来源",
                report == null ? "待运行" : report.riskCount + " 个风险", C_TEAL, C_TEAL_SOFT);
        engineCard(c, m, ey + dp(86), w - m * 2, "app", "APK 结构",
                "加固壳 · 组件 · 签名 · 多 DEX",
                apkResult == null ? "待运行" : apkResult.appCount + " 应用 / " + apkResult.suspicious + " 可疑", C_BLUE, C_BLUE_BG);
        engineCard(c, m, ey + dp(172), w - m * 2, "key", "哈希签名",
                "SHA-256 比对本地签名库",
                hashCount == 0 ? "库为空 · 可导入" : hashCount + " 条" + (apkResult != null ? " / 命中 " + apkResult.hashMatches : ""), C_PURPLE, C_PURPLE_BG);
        engineCard(c, m, ey + dp(258), w - m * 2, "root", "完整性",
                "Root · SELinux · ADB · 安全补丁",
                report == null ? "待运行" : (report.root ? "Root 已授权" : (report.adb ? "ADB 已开启" : "基础正常")), C_ORANGE, C_ORANGE_BG);
        engineCard(c, m, ey + dp(344), w - m * 2, "net", "网络环境",
                "VPN · 代理 · DNS · 连接状态",
                report == null ? "待运行" : (report.vpn ? "VPN 已开启" : (report.proxy ? "代理已设置" : "直连")), C_BLUE, C_BLUE_BG);

        float iy = ey + 5 * dp(86) + dp(10);
        pillFill(c, m, iy, dp(132), dp(38), C_BLUE_BG, "导入哈希库", C_BLUE, dp(11));
        textFit(c, "支持 MalwareBazaar / VirusShare 的 SHA-256 列表", m + dp(144), iy + dp(23),
                w - m - (m + dp(144)), dp(9), C_MUTED, false);

        float fy = iy + dp(46);
        text(c, "最近发现", m, fy + dp(14), dp(15), C_INK, true);
        int n = apkResult == null ? 0 : Math.min(5, apkResult.findings.size());
        if (n == 0) {
            card(c, m, fy + dp(22), w - m * 2, dp(42), dp(14));
            text(c, apkResult == null ? "运行 APK 结构引擎后，这里会列出可疑应用。" : "未发现需要列出的结构风险。",
                    m + dp(16), fy + dp(48), dp(10), C_MUTED, false);
        } else {
            for (int i = 0; i < n; i++) {
                ApkScanEngine.AppFinding f = apkResult.findings.get(i);
                float ry = fy + dp(22) + i * dp(66);
                card(c, m, ry, w - m * 2, dp(58), dp(14));
                textFit(c, f.label, m + dp(14), ry + dp(24), w - m * 2 - dp(72), dp(12), C_INK, true);
                textFit(c, f.reason, m + dp(14), ry + dp(43), w - m * 2 - dp(76), dp(9), C_MUTED, false);
                textFitRight(c, String.valueOf(f.score), w - m - dp(14), ry + dp(32), dp(32), dp(13), f.score >= 20 ? C_RED : C_ORANGE, true);
            }
        }
    }

    private void engineCard(Canvas c, float x, float y, float w, String glyph, String title, String desc, String status, int fg, int bg) {
        card(c, x, y, w, dp(78), dp(16));
        p.setColor(bg);
        c.drawRoundRect(new RectF(x + dp(12), y + dp(15), x + dp(52), y + dp(55)), dp(13), dp(13), p);
        drawGlyph(c, glyph, x + dp(32), y + dp(35), dp(18), fg);
        textFit(c, title, x + dp(64), y + dp(28), w - dp(150), dp(12), C_INK, true);
        textFit(c, desc, x + dp(64), y + dp(46), w - dp(150), dp(9), C_MUTED, false);
        textFitRight(c, status, x + w - dp(14), y + dp(32), dp(124), dp(9), fg, true);
    }

    private void drawNav(Canvas c, int w, int h) {
        int top = h - navH;
        p.setShader(null);
        p.setColor(C_WHITE);
        c.drawRect(0, top, w, h, p);
        p.setColor(0x14000000);
        c.drawRect(0, top, w, top + dp(1), p);
        String[] labels = {"首页", "查杀", "工具", "引擎", "Root"};
        int[] icons = {0, 1, 2, 3, 4};
        float itemW = w / 5f;
        for (int i = 0; i < 5; i++) {
            float cx = itemW * i + itemW / 2f;
            boolean active = ((screen == HOME || screen == NETWORK || screen == PRIVACY || screen == PERMISSIONS || screen == JUNK || screen == DEVICE) && i == 0)
                    || ((screen == SCAN || screen == SETTINGS || screen == TRUST || screen == HISTORY || screen == SELFCHECK) && i == 1)
                    || ((screen == TOOLS || screen == PICKER || screen == CAPTURE) && i == 2)
                    || (screen == ENGINE && i == 3)
                    || (screen == ROOT && i == 4);
            if (active) {
                p.setColor(C_TEAL_SOFT);
                c.drawRoundRect(new RectF(cx - dp(30), top + dp(8), cx + dp(30), top + dp(46)), dp(12), dp(12), p);
            }
            navIcon(c, icons[i], cx, top + dp(24), active ? C_TEAL_DARK : 0xFF91A49B);
            textCenter(c, labels[i], cx, top + dp(58), dp(9), active ? C_TEAL_DARK : C_MUTED, active);
        }
    }

    // ---------------------------------------------------------------- touch

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int h = getHeight();
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX(); downY = e.getY(); lastY = downY; moved = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (Math.abs(e.getY() - downY) > dp(8)) moved = true;
                if (moved) {
                    scroll -= (e.getY() - lastY);
                    lastY = e.getY();
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (!moved) tap(downX, downY);
                return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private boolean navHit(float x, float y) {
        return y > getHeight() - navH;
    }

    private void tap(float x, float y) {
        int w = getWidth(), h = getHeight();
        if (navHit(x, y)) {
            int i = (int) (x / (w / 5f));
            host.setScreen(i == 0 ? HOME : i == 1 ? SCAN : i == 2 ? TOOLS : i == 3 ? ENGINE : ROOT);
            if (i == 2) host.refreshTools();
            return;
        }
        if (screen != HOME && x < dp(58) && y < dp(66)) { goBackTo(); return; }

        float cy = y + scroll;
        float m = dp(20);

        if (screen == SCAN && y < dp(56) && x > w - m - dp(74)) {
            host.setScreen(SETTINGS);
            return;
        }

        if (screen == SETTINGS) {
            float y1 = dp(90) + dp(94);
            float gap = dp(10);
            float pw = (w - m * 2 - dp(32) - gap * 2) / 3;
            if (cy > y1 && cy < y1 + dp(40)) {
                int mode = ScanSettings.MODE_NORMAL;
                if (x < m + dp(16) + pw) mode = ScanSettings.MODE_EMERGENCY;
                else if (x > m + dp(16) + pw + gap && x < m + dp(16) + pw * 2 + gap) mode = ScanSettings.MODE_NORMAL;
                else if (x > m + dp(16) + pw * 2 + gap * 2) mode = ScanSettings.MODE_FULL;
                host.setScanMode(mode);
                return;
            }
            float y2 = dp(90) + dp(210);
            if (cy > y2 + dp(16) && cy < y2 + dp(58) && x > w - m - dp(80)) {
                host.setAutoScan(!autoScan);
                return;
            }
            if (cy > y2 + dp(80) && cy < y2 + dp(124)) { host.setScreen(TRUST); return; }
            if (cy > y2 + dp(126) && cy < y2 + dp(174)) { host.setScreen(HISTORY); return; }
            if (cy > y2 + dp(186) && cy < y2 + dp(240)) { host.setScreen(SELFCHECK); return; }
            return;
        }

        if (screen == SELFCHECK) {
            if (selfCheck == null) {
                if (cy > dp(90) + dp(64) && cy < dp(90) + dp(102)) host.runSelfCheck();
            } else {
                float by = dp(90) + dp(108) + selfCheck.items.size() * dp(64) + dp(12);
                if (cy > by && cy < by + dp(44)) host.repairSelf();
            }
            return;
        }

        if (screen == TRUST) {
            float ly = dp(90) + dp(54);
            int idx = (int) ((cy - ly) / dp(74));
            if (cy >= ly && idx >= 0 && idx < trusted.size()
                    && x > w - m - dp(66) && cy > ly + idx * dp(74) + dp(14)
                    && cy < ly + idx * dp(74) + dp(52)) {
                host.untrustApp(trusted.get(idx).pkg);
            }
            return;
        }

        if (screen == HISTORY) {
            if (y < dp(56) && x > w - m - dp(70)) host.clearHistory();
            return;
        }

        if (screen == HOME) {
            float heroY = dp(84), heroH = dp(228);
            if (x > m && x < w - m && cy > heroY && cy < heroY + heroH) {
                float by = heroY + heroH - dp(54);
                if (cy > by) { host.startScan(); return; }
            }
            float gridY = heroY + heroH + dp(14);
            float gap = dp(12);
            float tw = (w - m * 2 - gap) / 2, th = dp(94);
            if (cy > gridY && cy < gridY + th * 2 + gap) {
                int col = x < m + tw ? 0 : 1;
                int row = cy > gridY + th + gap ? 1 : 0;
                int idx = row * 2 + col;
                if (idx == 0) host.setScreen(SCAN);
                else if (idx == 1) host.setScreen(NETWORK);
                else if (idx == 2) host.setScreen(PRIVACY);
                else host.setScreen(JUNK);
                return;
            }
            float qy = gridY + th * 2 + gap + dp(30) + dp(14);
            float qw = (w - m * 2 - gap * 2) / 3;
            if (cy > qy && cy < qy + dp(92)) {
                if (x < m + qw) host.setScreen(CAPTURE);
                else if (x < m + (qw + gap) * 2) host.setScreen(NETWORK);
                else host.setScreen(ROOT);
                return;
            }
            float devY = qy + dp(92) + dp(26) + dp(14);
            if (cy > devY && cy < devY + dp(76)) { host.openDeviceInfo(); return; }
            return;
        }

        if (screen == PRIVACY) {
            int riskCount = report == null ? 0 : report.risks.size();
            float by = dp(210) + dp(14) + (riskCount == 0 ? dp(76) : riskCount * dp(74)) + dp(18);
            if (cy > by && cy < by + dp(46) && x > m && x < w - m) {
                host.setScreen(PERMISSIONS);
            }
            return;
        }

        if (screen == PERMISSIONS) {
            PermissionAudit.Report r = permissionReport;
            if (r == null) return;
            float ly = dp(222) + dp(34);
            int idx = (int) ((cy - ly) / dp(84));
            if (cy >= ly && idx >= 0 && idx < r.items.size()
                    && x > m && x < w - m
                    && cy < ly + idx * dp(84) + dp(76)) {
                PermissionAudit.openSettings(getContext(), r.items.get(idx));
            }
            return;
        }

        if (screen == ENGINE) {
            float hy = dp(78), hh = dp(122);
            float bx = w - m - dp(14) - dp(122), by = hy + hh - dp(54);
            if (cy > by && cy < by + dp(40) && x > bx && x < bx + dp(122)) { host.runEngines(); return; }
            float ey = hy + hh + dp(12);
            float iy = ey + 5 * dp(86) + dp(10);
            if (cy > iy && cy < iy + dp(38) && x > m && x < m + dp(132)) { host.importHashLibrary(); return; }
            if (apkResult != null && !apkResult.findings.isEmpty()) {
                float fy = iy + dp(46) + dp(22);
                int idx = (int) ((cy - fy) / dp(66));
                if (cy >= fy && idx >= 0 && idx < Math.min(5, apkResult.findings.size())) {
                    host.openAppDetails(apkResult.findings.get(idx).pkg);
                }
            }
            return;
        }

        if (screen == CAPTURE) {
            float ty = dp(360);
            List<ToolRegistry.Tool> ct = captureTools();
            float ly = ty + dp(24);
            int idx = (int) ((cy - ly) / dp(64));
            if (!ct.isEmpty() && cy >= ly && idx >= 0 && idx < Math.min(5, ct.size())) {
                host.launchTool(ct.get(idx));
                return;
            }
            float chy = ty + dp(24) + Math.max(1, Math.min(5, ct.size())) * dp(64) + dp(12);
            if (cy > chy + dp(12) && cy < chy + dp(46) && x > w - m - dp(86)) {
                host.toast("云端抓包需要你先提供自建采集端地址与 Token；当前版本不做静默上传");
            }
            return;
        }

        if (screen == SCAN) {
            float sy = dp(90);
            if (cy > sy + dp(190) && cy < sy + dp(240) && !scanning) { host.startScan(); return; }
            if (report != null && !report.risks.isEmpty()) {
                float ly = sy + dp(276) + dp(30) + dp(16);
                int idx = (int) ((cy - ly) / dp(74));
                if (idx >= 0 && idx < report.risks.size() && cy >= ly) {
                    GuardEngine.RiskApp ra = report.risks.get(idx);
                    float ry = ly + idx * dp(74);
                    if (x > w - m - dp(64) && cy > ry + dp(34) && cy < ry + dp(60)) {
                        host.trustApp(ra.pkg, ra.label);
                    } else {
                        host.openAppDetails(ra.pkg);
                    }
                }
            }
            return;
        }

        if (screen == TOOLS) {
            float y0 = dp(88) + dp(52) + dp(22);
            float ly = y0 + dp(14);
            int idx = (int) ((cy - ly) / dp(78));
            if (cy >= ly && idx >= 0 && idx < tools.size()) {
                ToolRegistry.Tool t = tools.get(idx);
                if (t.installed) host.launchTool(t); else host.openToolSearch(t.kind);
                return;
            }
            float fy = y0 + dp(14) + tools.size() * dp(78) + dp(10);
            if (cy > fy && cy < fy + dp(48)) host.loadAllApps();
            return;
        }

        if (screen == ROOT) {
            float y0 = dp(90);
            float by = y0 + dp(118);
            float bw = (w - m * 2 - dp(28) - dp(10)) / 2;
            if (cy > by && cy < by + dp(44)) {
                if (x < m + dp(14) + bw) {
                    if (report != null && report.root) host.openRootManager(); else host.startScan();
                } else {
                    if (report != null && report.root) host.startScan(); else host.toast("Root 需要 Magisk / KernelSU / APatch，星云安全不提供提权");
                }
            }
            return;
        }

        if (screen == NETWORK) {
            float y0 = dp(90);
            float by = y0 + dp(214) + dp(12);
            if (cy > by && cy < by + dp(46)) { host.refreshNetwork(); return; }
            float ty = by + dp(72);
            List<ToolRegistry.Tool> nt = netTools();
            float ly = ty + dp(14);
            int idx = (int) ((cy - ly) / dp(76));
            if (cy >= ly && idx >= 0 && idx < nt.size()) {
                ToolRegistry.Tool t = nt.get(idx);
                if (t.installed) host.launchTool(t); else host.openToolSearch(t.kind);
            }
            return;
        }

        if (screen == PRIVACY) {
            if (report == null || report.risks.isEmpty()) return;
            float ly = dp(90) + dp(120) + dp(14);
            int idx = (int) ((cy - ly) / dp(74));
            if (cy >= ly && idx >= 0 && idx < report.risks.size()) host.openAppDetails(report.risks.get(idx).pkg);
            return;
        }

        if (screen == JUNK) {
            float y0 = dp(90);
            float by = y0 + dp(166);
            if (cy > by && cy < by + dp(48)) host.cleanCache();
            return;
        }

        if (screen == DEVICE) {
            if (y < dp(56) && x > w - m - dp(86)) host.copyDeviceInfo();
            return;
        }

        if (screen == PICKER) {
            if (allApps == null) return;
            float ly = dp(90) + dp(14);
            int idx = (int) ((cy - ly) / dp(66));
            if (cy >= ly && idx >= 0 && idx < allApps.size()) {
                ToolRegistry.Tool t = allApps.get(idx);
                tools.remove(t);
                tools.add(0, t);
                host.launchTool(t);
                host.setScreen(TOOLS);
            }
        }
    }

    public boolean goBack() {
        if (screen == HOME || screen == SCAN || screen == TOOLS || screen == ROOT) return false;
        goBackTo();
        return true;
    }

    private void goBackTo() {
        if (screen == PICKER) host.setScreen(TOOLS);
        else if (screen == PERMISSIONS) host.setScreen(PRIVACY);
        else if (screen == TRUST || screen == HISTORY || screen == SELFCHECK) host.setScreen(SETTINGS);
        else if (screen == SETTINGS) host.setScreen(SCAN);
        else host.setScreen(HOME);
    }

    private List<ToolRegistry.Tool> netTools() {
        List<ToolRegistry.Tool> list = new ArrayList<>();
        for (ToolRegistry.Tool t : tools) {
            if ("抓包".equals(t.kind) || "弱网".equals(t.kind) || "ADB".equals(t.kind)) list.add(t);
        }
        return list;
    }

    // ---------------------------------------------------------------- primitives

    private void header(Canvas c, int w, String title, String sub, boolean back) {
        float m = dp(20);
        if (back) {
            p.setColor(C_WHITE);
            c.drawRoundRect(new RectF(m, dp(12), m + dp(36), dp(48)), dp(12), dp(12), p);
            p.setColor(C_INK);
            p.setStrokeWidth(dp(1.6f));
            Path path = new Path();
            path.moveTo(m + dp(20), dp(22));
            path.lineTo(m + dp(13), dp(30));
            path.lineTo(m + dp(20), dp(38));
            c.drawPath(path, p);
            p.setStrokeWidth(0);
        }
        float tx = back ? m + dp(46) : m;
        text(c, title, tx, dp(36), dp(21), C_INK, true);
        text(c, sub, tx, dp(54), dp(9), C_MUTED, false);
    }

    private void card(Canvas c, float x, float y, float w, float h, float r) {
        p.setShader(null);
        p.setColor(0x0A0A2A1E);
        c.drawRoundRect(new RectF(x, y + dp(2), x + w, y + h + dp(2)), r, r, p);
        p.setColor(C_WHITE);
        c.drawRoundRect(new RectF(x, y, x + w, y + h), r, r, p);
        p.setColor(C_BORDER);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1));
        c.drawRoundRect(new RectF(x, y, x + w, y + h), r, r, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void tile(Canvas c, float x, float y, float w, float h, String glyph, String label, String value, int bg, int fg) {
        card(c, x, y, w, h, dp(18));
        p.setColor(bg);
        c.drawRoundRect(new RectF(x + dp(14), y + dp(14), x + dp(48), y + dp(48)), dp(11), dp(11), p);
        drawGlyph(c, glyph, x + dp(31), y + dp(31), dp(17), fg);
        textFit(c, label, x + dp(56), y + dp(32), w - dp(66), dp(11), C_INK, true);
        textFit(c, value, x + dp(14), y + dp(72), w - dp(24), dp(12), fg, true);
    }

    private void quick(Canvas c, float x, float y, float w, float h, String glyph, String title, String sub) {
        card(c, x, y, w, h, dp(16));
        p.setColor(C_TEAL_SOFT);
        c.drawCircle(x + w / 2f, y + dp(30), dp(16), p);
        drawGlyph(c, glyph, x + w / 2f, y + dp(30), dp(15), C_TEAL_DARK);
        textCenter(c, title, x + w / 2f, y + dp(58), dp(11), C_INK, true);
        textCenter(c, sub, x + w / 2f, y + dp(75), dp(8), C_MUTED, false);
    }

    private void stat(Canvas c, float x, float y, float w, String label, String value, int color) {
        textCenter(c, value, x + w / 2f, y + dp(24), dp(18), color, true);
        textCenter(c, label, x + w / 2f, y + dp(42), dp(9), C_MUTED, false);
        p.setColor(C_BORDER);
        if (x > dp(21)) c.drawRect(x - dp(6), y + dp(2), x - dp(5), y + dp(40), p);
    }

    private void netRow(Canvas c, float x, float y, float w, String label, String value) {
        text(c, label, x, y, dp(10), C_MUTED, false);
        textFitRight(c, value, x + w, y, w - dp(80), dp(11), C_INK, true);
        p.setColor(0xFFEFF5F2);
        c.drawRect(x, y + dp(10), x + w, y + dp(11), p);
    }

    private void drawScoreRing(Canvas c, float cx, float cy, float r, int score, int color) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(10));
        p.setColor(0xFFE6F1EB);
        c.drawCircle(cx, cy, r, p);
        SweepGradient g = new SweepGradient(cx, cy, new int[]{color, color, 0x66FFFFFF, color}, null);
        p.setShader(g);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawArc(new RectF(cx - r, cy - r, cx + r, cy + r), -90, 360f * Math.max(0, Math.min(100, score)) / 100f, false, p);
        p.setShader(null);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
        p.setStrokeWidth(0);
    }

    private void drawLogo(Canvas c, float x, float y, float s) {
        p.setShader(new LinearGradient(x, y, x + s, y + s, 0xFF14B98A, 0xFF06775B, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(x, y, x + s, y + s), dp(10), dp(10), p);
        p.setShader(null);
        drawShield(c, x + s / 2f, y + s / 2f - dp(2), s * 0.64f, C_WHITE);
        // 小猫探头
        p.setColor(C_WHITE);
        c.drawCircle(x + dp(8), y + s - dp(7), dp(5), p);
        Path ear = new Path();
        ear.moveTo(x + dp(4), y + s - dp(10));
        ear.lineTo(x + dp(5), y + s - dp(15));
        ear.lineTo(x + dp(9), y + s - dp(11));
        c.drawPath(ear, p);
        ear.reset();
        ear.moveTo(x + dp(12), y + s - dp(10));
        ear.lineTo(x + dp(13), y + s - dp(15));
        ear.lineTo(x + dp(9), y + s - dp(11));
        c.drawPath(ear, p);
        p.setColor(0xFF0FA97E);
        c.drawCircle(x + dp(6.5f), y + s - dp(7), dp(0.8f), p);
        c.drawCircle(x + dp(9.5f), y + s - dp(7), dp(0.8f), p);
    }

    private void drawShield(Canvas c, float cx, float cy, float size, int color) {
        float hw = size * 0.31f;
        float hh = size * 0.5f;
        Path path = new Path();
        path.moveTo(cx, cy - hh);
        path.lineTo(cx + hw, cy - hh * 0.65f);
        path.lineTo(cx + hw, cy + hh * 0.1f);
        path.quadTo(cx + hw, cy + hh * 0.62f, cx, cy + hh);
        path.quadTo(cx - hw, cy + hh * 0.62f, cx - hw, cy + hh * 0.1f);
        path.lineTo(cx - hw, cy - hh * 0.65f);
        path.close();
        p.setShader(null);
        p.setColor(color);
        c.drawPath(path, p);
    }

    private void drawGlyph(Canvas c, String type, float cx, float cy, float s, int color) {
        p.setShader(null);
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);
        p.setStrokeWidth(dp(1.4f));
        if ("virus".equals(type)) {
            c.drawCircle(cx, cy, s * 0.30f, p);
            p.setStyle(Paint.Style.STROKE);
            for (int i = 0; i < 6; i++) {
                float a = (float) (Math.PI / 3 * i);
                c.drawLine(cx + (float) Math.cos(a) * s * 0.38f, cy + (float) Math.sin(a) * s * 0.38f,
                        cx + (float) Math.cos(a) * s * 0.52f, cy + (float) Math.sin(a) * s * 0.52f, p);
            }
            p.setStyle(Paint.Style.FILL);
        } else if ("wifi".equals(type)) {
            for (int i = 0; i < 3; i++) {
                p.setStyle(Paint.Style.STROKE);
                float r = s * (0.16f + i * 0.16f);
                c.drawArc(new RectF(cx - r, cy - r, cx + r, cy + r), -145, 110, false, p);
            }
            p.setStyle(Paint.Style.FILL);
            c.drawCircle(cx, cy + s * 0.30f, s * 0.07f, p);
        } else if ("lock".equals(type)) {
            p.setStyle(Paint.Style.STROKE);
            c.drawArc(new RectF(cx - s * 0.18f, cy - s * 0.36f, cx + s * 0.18f, cy + s * 0.06f), 180, 180, false, p);
            p.setStyle(Paint.Style.FILL);
            c.drawRoundRect(new RectF(cx - s * 0.26f, cy - s * 0.04f, cx + s * 0.26f, cy + s * 0.34f), dp(3), dp(3), p);
        } else if ("trash".equals(type)) {
            c.drawRoundRect(new RectF(cx - s * 0.20f, cy - s * 0.20f, cx + s * 0.20f, cy + s * 0.34f), dp(3), dp(3), p);
            c.drawRect(cx - s * 0.30f, cy - s * 0.30f, cx + s * 0.30f, cy - s * 0.24f, p);
            c.drawRect(cx - s * 0.10f, cy - s * 0.42f, cx + s * 0.10f, cy - s * 0.34f, p);
            p.setColor(Color.WHITE);
            c.drawRect(cx - s * 0.08f, cy - s * 0.12f, cx - s * 0.04f, cy + s * 0.26f, p);
            c.drawRect(cx + s * 0.04f, cy - s * 0.12f, cx + s * 0.08f, cy + s * 0.26f, p);
        } else if ("net".equals(type)) {
            c.drawCircle(cx, cy, s * 0.12f, p);
            p.setStyle(Paint.Style.STROKE);
            c.drawCircle(cx, cy, s * 0.32f, p);
            c.drawCircle(cx, cy, s * 0.52f, p);
            p.setStyle(Paint.Style.FILL);
        } else if ("key".equals(type)) {
            c.drawCircle(cx - s * 0.15f, cy - s * 0.13f, s * 0.22f, p);
            p.setColor(Color.TRANSPARENT);
            c.drawCircle(cx - s * 0.15f, cy - s * 0.13f, s * 0.09f, p);
            p.setColor(color);
            p.setStrokeWidth(dp(2.6f));
            c.drawLine(cx + s * 0.01f, cy + s * 0.01f, cx + s * 0.30f, cy + s * 0.32f, p);
            c.drawLine(cx + s * 0.18f, cy + s * 0.20f, cx + s * 0.27f, cy + s * 0.11f, p);
            p.setStrokeWidth(0);
        } else if ("tool".equals(type)) {
            c.drawCircle(cx, cy, s * 0.42f, p);
            p.setColor(Color.WHITE);
            c.drawRect(cx - s * 0.18f, cy - s * 0.04f, cx + s * 0.18f, cy + s * 0.04f, p);
            c.drawRect(cx - s * 0.04f, cy - s * 0.18f, cx + s * 0.04f, cy + s * 0.18f, p);
        } else if ("app".equals(type)) {
            c.drawRoundRect(new RectF(cx - s * 0.30f, cy - s * 0.30f, cx + s * 0.30f, cy + s * 0.30f), dp(4), dp(4), p);
            p.setColor(Color.WHITE);
            c.drawCircle(cx, cy, s * 0.09f, p);
        } else if ("phone".equals(type)) {
            c.drawRoundRect(new RectF(cx - s * 0.30f, cy - s * 0.46f, cx + s * 0.30f, cy + s * 0.46f), dp(5), dp(5), p);
            p.setColor(Color.WHITE);
            c.drawCircle(cx, cy + s * 0.30f, s * 0.045f, p);
            c.drawRect(cx - s * 0.10f, cy - s * 0.38f, cx + s * 0.10f, cy - s * 0.34f, p);
        } else if ("engine".equals(type)) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            c.drawCircle(cx, cy, s * 0.52f, p);
            c.drawCircle(cx, cy, s * 0.28f, p);
            c.drawCircle(cx, cy, s * 0.08f, p);
            c.drawLine(cx - s * 0.52f, cy, cx + s * 0.52f, cy, p);
            c.drawLine(cx, cy - s * 0.52f, cx, cy + s * 0.52f, p);
            p.setStyle(Paint.Style.FILL);
            p.setStrokeWidth(0);
        } else if ("root".equals(type) || "shield".equals(type)) {
            drawShield(c, cx, cy, s * 1.5f, color);
        }
    }

    private void navIcon(Canvas c, int idx, float cx, float cy, int color) {
        p.setShader(null);
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);
        p.setStrokeWidth(dp(1.8f));
        if (idx == 0) {
            drawShield(c, cx, cy, dp(21), color);
        } else if (idx == 1) {
            p.setStyle(Paint.Style.STROKE);
            c.drawCircle(cx, cy, dp(9), p);
            c.drawLine(cx - dp(4), cy, cx + dp(4), cy, p);
            c.drawLine(cx, cy - dp(4), cx, cy + dp(4), p);
            p.setStyle(Paint.Style.FILL);
        } else if (idx == 2) {
            float d = dp(7);
            c.drawRoundRect(new RectF(cx - d - dp(2), cy - d - dp(2), cx - dp(2), cy - dp(2)), dp(3), dp(3), p);
            c.drawRoundRect(new RectF(cx + dp(2), cy - d - dp(2), cx + d + dp(2), cy - dp(2)), dp(3), dp(3), p);
            c.drawRoundRect(new RectF(cx - d - dp(2), cy + dp(2), cx - dp(2), cy + d + dp(2)), dp(3), dp(3), p);
            c.drawRoundRect(new RectF(cx + dp(2), cy + dp(2), cx + d + dp(2), cy + d + dp(2)), dp(3), dp(3), p);
        } else if (idx == 3) {
            p.setStyle(Paint.Style.STROKE);
            c.drawCircle(cx, cy, dp(10), p);
            c.drawCircle(cx, cy, dp(3), p);
            c.drawLine(cx - dp(10), cy, cx + dp(10), cy, p);
            c.drawLine(cx, cy - dp(10), cx, cy + dp(10), p);
            p.setStyle(Paint.Style.FILL);
        } else {
            p.setStyle(Paint.Style.STROKE);
            c.drawCircle(cx - dp(4), cy - dp(4), dp(5), p);
            c.drawLine(cx, cy, cx + dp(8), cy + dp(8), p);
            c.drawLine(cx + dp(5), cy + dp(5), cx + dp(8), cy + dp(2), p);
            p.setStyle(Paint.Style.FILL);
        }
    }

    private int kindBg(String kind) {
        if ("Root".equals(kind)) return C_PURPLE_BG;
        if ("ADB".equals(kind)) return C_ORANGE_BG;
        return C_BLUE_BG;
    }

    private int kindColor(String kind) {
        if ("Root".equals(kind)) return C_PURPLE;
        if ("ADB".equals(kind)) return C_ORANGE;
        return C_BLUE;
    }

    private String kindGlyph(String kind) {
        if ("Root".equals(kind)) return "key";
        if ("ADB".equals(kind)) return "tool";
        return "net";
    }

    // ---------------------------------------------------------------- text

    private Paint setPaint(int color) { p.setShader(null); p.setColor(color); return p; }

    private String safe(String s) { return s == null || s.length() == 0 ? "未知" : s; }

    private float textWidth(String s, float size, boolean bold) {
        tp.setShader(null);
        tp.setTextSize(size);
        tp.setTypeface(bold ? medium : regular);
        return tp.measureText(s == null ? "" : s);
    }

    private void text(Canvas c, String s, float x, float base, float size, int color, boolean bold) {
        if (s == null) s = "";
        tp.setShader(null);
        tp.setColor(color);
        tp.setTextSize(size);
        tp.setTypeface(bold ? medium : regular);
        tp.setTextAlign(Paint.Align.LEFT);
        c.drawText(s, x, base, tp);
    }

    private void textCenter(Canvas c, String s, float cx, float base, float size, int color, boolean bold) {
        if (s == null) s = "";
        tp.setShader(null);
        tp.setColor(color);
        tp.setTextSize(size);
        tp.setTypeface(bold ? medium : regular);
        tp.setTextAlign(Paint.Align.CENTER);
        c.drawText(s, cx, base, tp);
    }

    private void textFit(Canvas c, String s, float x, float base, float maxW, float size, int color, boolean bold) {
        tp.setShader(null);
        tp.setColor(color);
        tp.setTextSize(size);
        tp.setTypeface(bold ? medium : regular);
        if (tp.measureText(s) > maxW) {
            while (s.length() > 1 && tp.measureText(s + "…") > maxW) s = s.substring(0, s.length() - 1);
            s = s + "…";
        }
        tp.setTextAlign(Paint.Align.LEFT);
        c.drawText(s, x, base, tp);
    }

    private void textFitRight(Canvas c, String s, float right, float base, float maxW, float size, int color, boolean bold) {
        tp.setShader(null);
        tp.setColor(color);
        tp.setTextSize(size);
        tp.setTypeface(bold ? medium : regular);
        if (tp.measureText(s) > maxW) {
            while (s.length() > 1 && tp.measureText("…" + s) > maxW) s = s.substring(1);
            s = "…" + s;
        }
        tp.setTextAlign(Paint.Align.RIGHT);
        c.drawText(s, right, base, tp);
    }

    private void pill(Canvas c, float x, float y, float w, float h, int bg, String text, int fg, float size) {
        if (w <= 0 || h <= 0) return;
        p.setShader(null);
        p.setColor(bg);
        c.drawRoundRect(new RectF(x, y, x + w, y + h), h / 2, h / 2, p);
        textCenter(c, text, x + w / 2f, y + h / 2f + size * 0.36f, size, fg, true);
    }

    private void pillFill(Canvas c, float x, float y, float w, float h, int bg, String text, int fg, float size) {
        p.setShader(null);
        p.setColor(bg);
        c.drawRoundRect(new RectF(x, y, x + w, y + h), h / 2, h / 2, p);
        textCenter(c, text, x + w / 2f, y + h / 2f + size * 0.36f, size, fg, true);
    }

    private void drawWrap(Canvas c, String text, float x, float y, float maxW, float size, int maxLines, int color, float lineH) {
        tp.setShader(null);
        tp.setColor(color);
        tp.setTextSize(size);
        tp.setTypeface(regular);
        tp.setTextAlign(Paint.Align.LEFT);
        List<String> lines = wrap(text, maxW);
        for (int i = 0; i < Math.min(maxLines, lines.size()); i++) {
            String line = lines.get(i);
            if (i == maxLines - 1 && lines.size() > maxLines) line = line + "…";
            c.drawText(line, x, y + i * lineH, tp);
        }
    }

    private List<String> wrap(String text, float maxW) {
        List<String> out = new ArrayList<>();
        String rest = text == null ? "" : text;
        while (!rest.isEmpty()) {
            int n = 1;
            while (n < rest.length() && tp.measureText(rest.substring(0, n + 1)) <= maxW) n++;
            out.add(rest.substring(0, n));
            rest = rest.substring(n);
            if (out.size() > 8) break;
        }
        return out;
    }
}
