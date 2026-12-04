package com.nebula.guard;

import android.app.ActivityManager;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Point;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.hardware.usb.UsbManager;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.ProxyInfo;
import android.net.wifi.WifiManager;
import android.nfc.NfcAdapter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Debug;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.Settings;
import android.telephony.TelephonyManager;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.Size;
import android.util.SizeF;
import android.view.Display;
import android.view.WindowManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** 采集本机硬件、系统、电池、相机、传感器与网络详情，全部只在本地展示。 */
public final class DeviceInspector {

    public static final class Row {
        public final String label;
        public final String value;
        Row(String label, String value) { this.label = label; this.value = value; }
    }

    public static final class Section {
        public final String title;
        public final String note;
        public final List<Row> rows = new ArrayList<>();
        Section(String title, String note) { this.title = title; this.note = note; }
    }

    private DeviceInspector() {}

    public static List<Section> collect(Context ctx, GuardEngine.Report report) {
        List<Section> out = new ArrayList<>();
        PackageManager pm = ctx.getPackageManager();
        ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);

        overview(ctx, out, pm);
        system(out);
        cpuAndMemory(ctx, am, out);
        storage(ctx, pm, out);
        display(ctx, out);
        battery(ctx, out);
        cameras(ctx, out);
        sensors(ctx, out);
        network(ctx, out);
        security(ctx, out, report);
        apps(ctx, pm, out);
        return out;
    }

    // ------------------------------------------------------------ sections

    private static void overview(Context ctx, List<Section> out, PackageManager pm) {
        Section s = new Section("设备概览", "品牌、型号与唯一标识");
        add(s, "品牌", safe(Build.BRAND));
        add(s, "型号", safe(Build.MODEL));
        add(s, "制造商", safe(Build.MANUFACTURER));
        add(s, "产品名", safe(Build.PRODUCT));
        add(s, "设备代号", safe(Build.DEVICE));
        add(s, "硬件平台", safe(Build.HARDWARE));
        add(s, "主板", safe(Build.BOARD));
        if (Build.VERSION.SDK_INT >= 31) {
            add(s, "SoC 型号", safe(Build.SOC_MODEL));
            add(s, "SoC 厂商", safe(Build.SOC_MANUFACTURER));
        }
        String name = null;
        try { name = Settings.Global.getString(ctx.getContentResolver(), "device_name"); } catch (Throwable ignored) {}
        if (TextUtils.isEmpty(name)) name = Build.MODEL;
        add(s, "设备名称", safe(name));
        String aid = null;
        try { aid = Settings.Secure.getString(ctx.getContentResolver(), Settings.Secure.ANDROID_ID); } catch (Throwable ignored) {}
        add(s, "Android ID", safe(aid));
        add(s, "序列号", "系统限制，普通应用不可读");
        add(s, "IMEI / MEID", "系统限制，普通应用不可读");
        add(s, "启动时间", time(System.currentTimeMillis() - SystemClock.elapsedRealtime()));
        add(s, "已运行", duration(SystemClock.elapsedRealtime()));
        add(s, "语言 / 时区", Locale.getDefault().toLanguageTag() + " · " + TimeZone.getDefault().getID());
        out.add(s);
    }

    private static void system(List<Section> out) {
        Section s = new Section("系统版本", "ROM、内核与安全补丁");
        add(s, "Android", safe(Build.VERSION.RELEASE) + " · API " + Build.VERSION.SDK_INT);
        add(s, "版本类型", versionType());
        add(s, "构建 ID", safe(Build.ID));
        add(s, "显示版本", safe(Build.DISPLAY));
        add(s, "增量版本", safe(Build.VERSION.INCREMENTAL));
        add(s, "构建类型", safe(Build.TYPE));
        add(s, "构建标签", safe(Build.TAGS));
        add(s, "构建时间", time(Build.TIME));
        add(s, "安全补丁", safe(Build.VERSION.SECURITY_PATCH));
        add(s, "内核", safe(System.getProperty("os.version")));
        add(s, "基带", safe(Build.getRadioVersion()));
        add(s, "Bootloader", safe(Build.BOOTLOADER));
        add(s, "Java VM", safe(System.getProperty("java.vm.version")));
        add(s, "SELinux", execLine("getenforce"));
        add(s, "系统指纹", safe(Build.FINGERPRINT));
        out.add(s);
    }

    private static void cpuAndMemory(Context ctx, ActivityManager am, List<Section> out) {
        Section s = new Section("处理器与内存", "核心、频率与 RAM");
        if (Build.VERSION.SDK_INT >= 31) add(s, "SoC", safe(Build.SOC_MANUFACTURER) + " " + safe(Build.SOC_MODEL));
        add(s, "CPU 核心", Runtime.getRuntime().availableProcessors() + " 核");
        add(s, "ABI", TextUtils.join(" / ", Build.SUPPORTED_ABIS));
        String max = readOne("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq");
        String min = readOne("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_min_freq");
        add(s, "最高频率", freq(max));
        add(s, "最低频率", freq(min));
        String cpuModel = cpuModel();
        if (!TextUtils.isEmpty(cpuModel)) add(s, "CPU 标识", cpuModel);
        try {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            add(s, "RAM 总量", bytes(mi.totalMem));
            add(s, "RAM 可用", bytes(mi.availMem));
            add(s, "低内存阈值", bytes(mi.threshold));
            add(s, "低内存设备", mi.lowMemory ? "是" : "否");
        } catch (Throwable ignored) {}
        add(s, "应用堆上限", bytes(Runtime.getRuntime().maxMemory()));
        add(s, "Native 已分配", bytes(Debug.getNativeHeapAllocatedSize()));
        try {
            add(s, "MemoryClass", am.getMemoryClass() + " MB · Large " + am.getLargeMemoryClass() + " MB");
        } catch (Throwable ignored) {}
        out.add(s);
    }

    private static void storage(Context ctx, PackageManager pm, List<Section> out) {
        Section s = new Section("存储空间", "内部、外部与安装包占用");
        try {
            StatFs data = new StatFs(Environment.getDataDirectory().getAbsolutePath());
            long total = data.getTotalBytes();
            long free = data.getAvailableBytes();
            add(s, "内部总容量", bytes(total));
            add(s, "内部可用", bytes(free));
            add(s, "内部已用", bytes(total - free));
            add(s, "块大小", data.getBlockSizeLong() + " B");
        } catch (Throwable ignored) {}
        String state = Environment.getExternalStorageState();
        add(s, "外部存储状态", state);
        try {
            File ext = Environment.getExternalStorageDirectory();
            StatFs e = new StatFs(ext.getAbsolutePath());
            add(s, "外部总容量", bytes(e.getTotalBytes()));
            add(s, "外部可用", bytes(e.getAvailableBytes()));
        } catch (Throwable ignored) {}
        try {
            StorageManager sm = (StorageManager) ctx.getSystemService(Context.STORAGE_SERVICE);
            if (sm != null && Build.VERSION.SDK_INT >= 24) {
                List<StorageVolume> vols = sm.getStorageVolumes();
                for (StorageVolume v : vols) {
                    String desc = v.getDescription(ctx);
                    add(s, "卷 · " + desc, (v.isRemovable() ? "可移除" : "内置") + " · " + v.getState());
                }
            }
        } catch (Throwable ignored) {}
        long apk = 0;
        int sys = 0, user = 0;
        try {
            for (ApplicationInfo ai : pm.getInstalledApplications(PackageManager.GET_META_DATA)) {
                if ((ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0) sys++; else user++;
                if (ai.sourceDir != null) apk += new File(ai.sourceDir).length();
            }
        } catch (Throwable ignored) {}
        add(s, "应用安装包占用", bytes(apk));
        add(s, "应用数量", (sys + user) + " 个 · 系统 " + sys + " / 用户 " + user);
        add(s, "本应用缓存", bytes(dirSize(ctx.getCacheDir()) + dirSize(ctx.getExternalCacheDir())));
        out.add(s);
    }

    private static void display(Context ctx, List<Section> out) {
        Section s = new Section("屏幕与显示", "分辨率、密度与刷新率");
        try {
            WindowManager wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
            Display d = wm.getDefaultDisplay();
            DisplayMetrics dm = new DisplayMetrics();
            d.getRealMetrics(dm);
            add(s, "分辨率", dm.widthPixels + " × " + dm.heightPixels + " px");
            add(s, "密度", dm.densityDpi + " dpi · " + String.format(Locale.US, "%.2f", dm.density) + "x");
            double inches = Math.sqrt(Math.pow(dm.widthPixels / dm.xdpi, 2) + Math.pow(dm.heightPixels / dm.ydpi, 2));
            add(s, "物理尺寸", String.format(Locale.US, "%.2f 英寸", inches));
            add(s, "刷新率", String.format(Locale.US, "%.1f Hz", d.getRefreshRate()));
            if (Build.VERSION.SDK_INT >= 23) {
                Display.Mode[] modes = d.getSupportedModes();
                float max = d.getRefreshRate();
                for (Display.Mode m : modes) max = Math.max(max, m.getRefreshRate());
                add(s, "支持模式", modes.length + " 种 · 最高 " + String.format(Locale.US, "%.1f", max) + " Hz");
            }
            if (Build.VERSION.SDK_INT >= 24) {
                int[] types = d.getHdrCapabilities().getSupportedHdrTypes();
                add(s, "HDR", types.length == 0 ? "不支持" : types.length + " 种");
            }
            add(s, "字体缩放", String.format(Locale.US, "%.2f", ctx.getResources().getConfiguration().fontScale));
            int bright = -1;
            try { bright = Settings.System.getInt(ctx.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, -1); } catch (Throwable ignored) {}
            if (bright >= 0) add(s, "屏幕亮度", Math.round(bright * 100f / 255f) + "%");
            int timeout = -1;
            try { timeout = Settings.System.getInt(ctx.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, -1); } catch (Throwable ignored) {}
            if (timeout > 0) add(s, "自动熄屏", timeout / 1000 + " 秒");
        } catch (Throwable ignored) {}
        out.add(s);
    }

    private static void battery(Context ctx, List<Section> out) {
        Section s = new Section("电池", "电量、健康与充放电");
        try {
            BatteryManager bm = (BatteryManager) ctx.getSystemService(Context.BATTERY_SERVICE);
            int cap = bm == null ? -1 : bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            add(s, "电量", cap >= 0 ? cap + "%" : "未知");
            Intent it = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (it != null) {
                int level = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = it.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                if (level >= 0 && scale > 0) add(s, "系统电量", Math.round(level * 100f / scale) + "%");
                add(s, "状态", batteryStatus(it.getIntExtra(BatteryManager.EXTRA_STATUS, -1)));
                add(s, "健康", batteryHealth(it.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)));
                int temp = it.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
                if (temp >= 0) add(s, "温度", String.format(Locale.US, "%.1f ℃", temp / 10f));
                int volt = it.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
                if (volt >= 0) add(s, "电压", String.format(Locale.US, "%.3f V", volt / 1000f));
                add(s, "技术", safe(it.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)));
                add(s, "充电方式", plugged(it.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)));
            }
            if (bm != null) {
                int charge = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
                if (charge > 0) add(s, "电荷计数", String.format(Locale.US, "%.0f mAh", charge / 1000f));
                int current = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
                if (current != 0 && current != Integer.MIN_VALUE) add(s, "实时电流", String.format(Locale.US, "%.0f mA%s", Math.abs(current) / 1000f, current < 0 ? "（放电）" : "（充电）"));
                if (Build.VERSION.SDK_INT >= 23) add(s, "是否充电", bm.isCharging() ? "是" : "否");
            }
            add(s, "设计容量", "系统未向普通应用开放，仅显示电荷计数");
        } catch (Throwable ignored) {}
        out.add(s);
    }

    private static void cameras(Context ctx, List<Section> out) {
        Section s = new Section("相机", "数量、像素与变焦");
        try {
            CameraManager cm = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
            String[] ids = cm.getCameraIdList();
            add(s, "相机数量", ids.length + " 个");
            for (String id : ids) {
                CameraCharacteristics ch = cm.getCameraCharacteristics(id);
                Integer facing = ch.get(CameraCharacteristics.LENS_FACING);
                String label = facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT ? "前置" : "后置";
                Size size = ch.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE);
                int mp = size == null ? 0 : Math.round(size.getWidth() * size.getHeight() / 1000000f);
                Boolean flash = ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Float zoom = ch.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM);
                SizeF physical = ch.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
                StringBuilder v = new StringBuilder();
                if (mp > 0) v.append(mp).append(" MP · ");
                v.append(flash != null && flash ? "有闪光灯" : "无闪光灯");
                if (zoom != null) v.append(" · 最大 ").append(String.format(Locale.US, "%.1f", zoom)).append("x");
                if (physical != null) v.append(" · ").append(String.format(Locale.US, "%.1f×%.1f mm", physical.getWidth(), physical.getHeight()));
                add(s, label + "相机 " + id, v.toString());
            }
        } catch (Throwable ignored) {}
        out.add(s);
    }

    private static void sensors(Context ctx, List<Section> out) {
        Section s = new Section("传感器", "型号、厂商与功耗");
        try {
            SensorManager sm = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
            List<Sensor> list = sm.getSensorList(Sensor.TYPE_ALL);
            add(s, "传感器数量", list.size() + " 个");
            for (Sensor sensor : list) {
                String type = sensor.getStringType();
                if (type != null && type.startsWith("android.sensor.")) type = type.substring("android.sensor.".length());
                String v = safe(sensor.getVendor()) + " · " + safe(type) + " · v" + sensor.getVersion()
                        + " · 量程 " + String.format(Locale.US, "%.2f", sensor.getMaximumRange())
                        + " · 功耗 " + String.format(Locale.US, "%.2f mA", sensor.getPower());
                add(s, sensor.getName(), v);
            }
        } catch (Throwable ignored) {}
        out.add(s);
    }

    private static void network(Context ctx, List<Section> out) {
        Section s = new Section("网络与连接", "链路、地址与运营商");
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n = cm.getActiveNetwork();
            if (n != null) {
                NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                LinkProperties lp = cm.getLinkProperties(n);
                if (nc != null) {
                    add(s, "网络类型", transport(nc));
                    add(s, "下行带宽", nc.getLinkDownstreamBandwidthKbps() / 1000 + " Mbps");
                    add(s, "计费网络", nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ? "不限流量" : "可能计费");
                    add(s, "VPN", nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ? "已开启" : "未开启");
                }
                if (lp != null) {
                    add(s, "接口", safe(lp.getInterfaceName()));
                    ProxyInfo proxy = lp.getHttpProxy();
                    add(s, "系统代理", proxy == null ? "未设置" : proxy.getHost() + ":" + proxy.getPort());
                    List<LinkAddress> addrs = lp.getLinkAddresses();
                    for (LinkAddress a : addrs) {
                        if (a.getAddress() != null) add(s, "链路地址", a.getAddress().getHostAddress());
                    }
                    List<InetAddress> dns = lp.getDnsServers();
                    StringBuilder d = new StringBuilder();
                    for (InetAddress a : dns) {
                        if (d.length() > 0) d.append("  ");
                        d.append(a.getHostAddress());
                    }
                    add(s, "DNS", d.length() == 0 ? "系统默认" : d.toString());
                }
            } else {
                add(s, "网络类型", "无活动网络");
            }
        } catch (Throwable ignored) {}
        try {
            Enumeration<NetworkInterface> ifs = NetworkInterface.getNetworkInterfaces();
            List<String> rows = new ArrayList<>();
            while (ifs.hasMoreElements()) {
                NetworkInterface ni = ifs.nextElement();
                if (ni.isLoopback() || !ni.isUp()) continue;
                Enumeration<InetAddress> as = ni.getInetAddresses();
                while (as.hasMoreElements()) {
                    InetAddress a = as.nextElement();
                    if (a.isLoopbackAddress() || a.isLinkLocalAddress()) continue;
                    rows.add(ni.getName() + " · " + a.getHostAddress());
                }
            }
            for (String row : rows) add(s, "本机地址", row);
        } catch (Throwable ignored) {}
        try {
            TelephonyManager tm = (TelephonyManager) ctx.getSystemService(Context.TELEPHONY_SERVICE);
            if (tm != null) {
                add(s, "运营商", safe(tm.getNetworkOperatorName()));
                add(s, "SIM 运营商", safe(tm.getSimOperatorName()));
                add(s, "SIM 状态", simState(tm.getSimState()));
            }
        } catch (Throwable ignored) {}
        try {
            WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                add(s, "Wi-Fi 开关", wm.isWifiEnabled() ? "开启" : "关闭");
                String ssid = null;
                try { ssid = wm.getConnectionInfo().getSSID(); } catch (Throwable ignored) {}
                add(s, "Wi-Fi 名称", TextUtils.isEmpty(ssid) || "<unknown ssid>".equals(ssid) ? "受定位权限限制" : ssid);
            }
        } catch (Throwable ignored) {}
        try {
            NfcAdapter nfc = NfcAdapter.getDefaultAdapter(ctx);
            add(s, "NFC", nfc == null ? "不支持" : (nfc.isEnabled() ? "已开启" : "已关闭"));
        } catch (Throwable ignored) {}
        try {
            UsbManager usb = (UsbManager) ctx.getSystemService(Context.USB_SERVICE);
            add(s, "USB 设备", usb == null ? "未知" : usb.getDeviceList().size() + " 个已连接");
        } catch (Throwable ignored) {}
        try {
            add(s, "飞行模式", Settings.Global.getInt(ctx.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) == 1 ? "开启" : "关闭");
        } catch (Throwable ignored) {}
        add(s, "Wi-Fi MAC", "Android 6+ 系统限制，普通应用不可读");
        out.add(s);
    }

    private static void security(Context ctx, List<Section> out, GuardEngine.Report report) {
        Section s = new Section("安全状态", "Root、调试与系统加固");
        add(s, "Root", report != null ? (report.root ? "已授权" : "未检测到") : (new File("/system/bin/su").exists() ? "检测到 su" : "未检测到"));
        if (report != null) add(s, "Root 详情", report.rootDetail);
        add(s, "SELinux", execLine("getenforce"));
        add(s, "安全补丁", safe(Build.VERSION.SECURITY_PATCH));
        try {
            add(s, "ADB 调试", Settings.Global.getInt(ctx.getContentResolver(), Settings.Global.ADB_ENABLED, 0) == 1 ? "已开启" : "关闭");
        } catch (Throwable ignored) {}
        try {
            add(s, "开发者选项", Settings.Global.getInt(ctx.getContentResolver(), Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1 ? "已开启" : "关闭");
        } catch (Throwable ignored) {}
        try {
            KeyguardManager km = (KeyguardManager) ctx.getSystemService(Context.KEYGUARD_SERVICE);
            if (km != null && Build.VERSION.SDK_INT >= 23) add(s, "锁屏密码", km.isDeviceSecure() ? "已设置" : "未设置");
        } catch (Throwable ignored) {}
        try {
            add(s, "未知来源安装", Settings.Secure.getInt(ctx.getContentResolver(), Settings.Secure.INSTALL_NON_MARKET_APPS, 0) == 1 ? "允许" : "关闭");
        } catch (Throwable ignored) {}
        add(s, "系统签名", Build.TAGS != null && Build.TAGS.contains("test-keys") ? "test-keys（非官方）" : "release-keys");
        out.add(s);
    }

    private static void apps(Context ctx, PackageManager pm, List<Section> out) {
        Section s = new Section("应用概况", "数量、体积与大户");
        int sys = 0, user = 0, launch = 0;
        long total = 0;
        final List<Object[]> sizes = new ArrayList<>();
        try {
            for (ApplicationInfo ai : pm.getInstalledApplications(PackageManager.GET_META_DATA)) {
                if ((ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0) sys++; else user++;
                if (pm.getLaunchIntentForPackage(ai.packageName) != null) launch++;
                long len = ai.sourceDir == null ? 0 : new File(ai.sourceDir).length();
                total += len;
                String label;
                try { label = String.valueOf(ai.loadLabel(pm)); } catch (Throwable t) { label = ai.packageName; }
                sizes.add(new Object[]{label, len});
            }
        } catch (Throwable ignored) {}
        add(s, "应用总数", (sys + user) + " 个");
        add(s, "系统应用", sys + " 个");
        add(s, "用户应用", user + " 个");
        add(s, "可启动应用", launch + " 个");
        add(s, "安装包合计", bytes(total));
        Collections.sort(sizes, new Comparator<Object[]>() {
            @Override public int compare(Object[] a, Object[] b) {
                return Long.compare((Long) b[1], (Long) a[1]);
            }
        });
        for (int i = 0; i < Math.min(6, sizes.size()); i++) {
            Object[] row = sizes.get(i);
            add(s, "体积大户 " + (i + 1), row[0] + " · " + bytes((Long) row[1]));
        }
        out.add(s);
    }

    // ------------------------------------------------------------ text export

    public static String toText(List<Section> sections, GuardEngine.Report report) {
        StringBuilder sb = new StringBuilder();
        sb.append("星云安全 · 设备详情\n");
        sb.append("导出时间：").append(time(System.currentTimeMillis())).append("\n");
        for (Section s : sections) {
            sb.append("\n【").append(s.title).append("】").append(s.note == null ? "" : " · " + s.note).append("\n");
            for (Row r : s.rows) sb.append(r.label).append("：").append(r.value).append("\n");
        }
        if (report != null) {
            sb.append("\n【体检结果】\n安全分：").append(report.score).append("\n风险应用：").append(report.riskCount).append("\n");
        }
        return sb.toString();
    }

    // ------------------------------------------------------------ helpers

    private static void add(Section s, String label, String value) {
        s.rows.add(new Row(label, value == null || value.length() == 0 ? "未知" : value));
    }

    private static String safe(String s) { return s == null || s.length() == 0 ? "未知" : s; }

    private static String time(long ms) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(new Date(ms));
    }

    private static String duration(long ms) {
        long sec = ms / 1000;
        long d = sec / 86400, h = (sec % 86400) / 3600, m = (sec % 3600) / 60;
        if (d > 0) return d + " 天 " + h + " 小时 " + m + " 分";
        if (h > 0) return h + " 小时 " + m + " 分";
        return m + " 分 " + (sec % 60) + " 秒";
    }

    private static String versionType() {
        switch (Build.VERSION.SDK_INT) {
            case 24: return "Android 7.0";
            case 25: return "Android 7.1";
            case 26: return "Android 8.0";
            case 27: return "Android 8.1";
            case 28: return "Android 9";
            case 29: return "Android 10";
            case 30: return "Android 11";
            case 31: return "Android 12";
            case 32: return "Android 12L";
            case 33: return "Android 13";
            case 34: return "Android 14";
            default: return Build.VERSION.RELEASE;
        }
    }

    private static String batteryStatus(int s) {
        switch (s) {
            case BatteryManager.BATTERY_STATUS_CHARGING: return "充电中";
            case BatteryManager.BATTERY_STATUS_DISCHARGING: return "放电中";
            case BatteryManager.BATTERY_STATUS_FULL: return "已充满";
            case BatteryManager.BATTERY_STATUS_NOT_CHARGING: return "未充电";
            default: return "未知";
        }
    }

    private static String batteryHealth(int h) {
        switch (h) {
            case BatteryManager.BATTERY_HEALTH_GOOD: return "良好";
            case BatteryManager.BATTERY_HEALTH_OVERHEAT: return "过热";
            case BatteryManager.BATTERY_HEALTH_DEAD: return "损坏";
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE: return "过压";
            case BatteryManager.BATTERY_HEALTH_COLD: return "过冷";
            case BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE: return "故障";
            default: return "未知";
        }
    }

    private static String plugged(int p) {
        switch (p) {
            case BatteryManager.BATTERY_PLUGGED_AC: return "AC 充电器";
            case BatteryManager.BATTERY_PLUGGED_USB: return "USB";
            case BatteryManager.BATTERY_PLUGGED_WIRELESS: return "无线充电";
            default: return "未连接电源";
        }
    }

    private static String simState(int s) {
        switch (s) {
            case TelephonyManager.SIM_STATE_ABSENT: return "无 SIM";
            case TelephonyManager.SIM_STATE_READY: return "就绪";
            case TelephonyManager.SIM_STATE_PIN_REQUIRED: return "需要 PIN";
            case TelephonyManager.SIM_STATE_PUK_REQUIRED: return "需要 PUK";
            case TelephonyManager.SIM_STATE_NETWORK_LOCKED: return "网络锁定";
            default: return "未知";
        }
    }

    private static String transport(NetworkCapabilities nc) {
        if (nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "Wi-Fi";
        if (nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return "移动数据";
        if (nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "以太网";
        if (nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return "VPN";
        if (nc.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) return "蓝牙";
        return "其他";
    }

    private static String bytes(long b) {
        if (b <= 0) return "0 B";
        if (b < 1024) return b + " B";
        if (b < 1024L * 1024) return String.format(Locale.US, "%.1f KB", b / 1024f);
        if (b < 1024L * 1024 * 1024) return String.format(Locale.US, "%.1f MB", b / 1024f / 1024f);
        return String.format(Locale.US, "%.2f GB", b / 1024f / 1024f / 1024f);
    }

    private static String freq(String khz) {
        if (khz == null) return "未知";
        try {
            long v = Long.parseLong(khz.trim());
            if (v <= 0) return "未知";
            return String.format(Locale.US, "%.2f GHz", v / 1000000f);
        } catch (Throwable t) { return "未知"; }
    }

    private static String cpuModel() {
        try {
            BufferedReader br = new BufferedReader(new FileReader("/proc/cpuinfo"));
            String line;
            String hardware = null, model = null, processor = null;
            while ((line = br.readLine()) != null) {
                String low = line.toLowerCase(Locale.ROOT);
                if (hardware == null && low.startsWith("hardware")) hardware = afterColon(line);
                if (model == null && low.startsWith("model name")) model = afterColon(line);
                if (processor == null && low.startsWith("processor") && !line.contains(": 0")) processor = afterColon(line);
            }
            br.close();
            if (!TextUtils.isEmpty(hardware)) return hardware;
            if (!TextUtils.isEmpty(model)) return model;
            if (!TextUtils.isEmpty(processor)) return processor;
        } catch (Throwable ignored) {}
        return null;
    }

    private static String afterColon(String line) {
        int i = line.indexOf(':');
        return i < 0 ? null : line.substring(i + 1).trim();
    }

    private static String readOne(String path) {
        try {
            BufferedReader br = new BufferedReader(new FileReader(path));
            String s = br.readLine();
            br.close();
            return s;
        } catch (Throwable t) { return null; }
    }

    private static String execLine(String cmd) {
        try {
            Process p = Runtime.getRuntime().exec(cmd);
            BufferedReader br = new BufferedReader(new java.io.InputStreamReader(p.getInputStream()));
            String line = br.readLine();
            br.close();
            p.destroy();
            return line == null || line.trim().length() == 0 ? "未知" : line.trim();
        } catch (Throwable t) { return "未知"; }
    }

    private static long dirSize(File f) {
        if (f == null || !f.exists()) return 0;
        if (f.isFile()) return f.length();
        long total = 0;
        File[] list = f.listFiles();
        if (list != null) for (File c : list) total += dirSize(c);
        return total;
    }
}
