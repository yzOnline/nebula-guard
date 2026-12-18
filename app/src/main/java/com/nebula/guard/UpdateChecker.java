package com.nebula.guard;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/**
 * 版本检查：先问 GitHub API，被限流就退回到 releases/latest 的 302 跳转。
 * 只读公开信息，不登录、不带 token、不上报任何设备数据。
 */
public final class UpdateChecker {

    public static final String REPO = "yzOnline/nebula-guard";
    private static final String API = "https://api.github.com/repos/" + REPO + "/releases/latest";
    private static final String PAGE = "https://github.com/" + REPO + "/releases/latest";

    public static final class Release {
        public String tag = "";
        public String name = "";
        public String notes = "";
        public String url = "";
        public long publishedAt;

        public String version() {
            return tag.startsWith("v") || tag.startsWith("V") ? tag.substring(1) : tag;
        }
    }

    private UpdateChecker() {}

    /** 网络异常直接抛，由调用方决定提示方式。 */
    public static Release latest() throws IOException {
        IOException apiError;
        try {
            return fromApi();
        } catch (IOException e) {
            apiError = e;
        }
        try {
            return fromRedirect();
        } catch (IOException e) {
            throw apiError;
        }
    }

    private static Release fromApi() throws IOException {
        HttpURLConnection conn = open(API);
        int code = conn.getResponseCode();
        if (code != 200) {
            conn.disconnect();
            throw new IOException("API " + code);
        }
        String body = read(conn.getInputStream());
        conn.disconnect();
        try {
            JSONObject o = new JSONObject(body);
            Release r = new Release();
            r.tag = o.optString("tag_name", "");
            r.name = o.optString("name", r.tag);
            r.notes = o.optString("body", "");
            r.url = o.optString("html_url", PAGE);
            r.publishedAt = 0;
            return r;
        } catch (Exception e) {
            throw new IOException("解析失败", e);
        }
    }

    /** 未认证 API 每小时 60 次，被别的脚本花光时用网页跳转兜底。 */
    private static Release fromRedirect() throws IOException {
        HttpURLConnection conn = open(PAGE);
        int code = conn.getResponseCode();
        String location = conn.getHeaderField("Location");
        conn.disconnect();
        if (code < 300 || code >= 400 || location == null) throw new IOException("跳转 " + code);
        int idx = location.lastIndexOf("/tag/");
        if (idx < 0) throw new IOException("没有 tag");
        String tag = location.substring(idx + 5);
        Release r = new Release();
        r.tag = tag;
        r.name = tag;
        r.url = location;
        return r;
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(6000);
        conn.setReadTimeout(8000);
        conn.setInstanceFollowRedirects(false);
        conn.setRequestProperty("User-Agent", "NebulaGuard/" + BuildConfig.VERSION_NAME);
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        return conn;
    }

    private static String read(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
        }
        return sb.toString();
    }

    /** 返回 true 表示 remote 比 local 新。版本号按数字段比较，忽略前导 v。 */
    public static boolean isNewer(String remote, String local) {
        int[] a = parse(remote);
        int[] b = parse(local);
        int n = Math.max(a.length, b.length);
        for (int i = 0; i < n; i++) {
            int x = i < a.length ? a[i] : 0;
            int y = i < b.length ? b[i] : 0;
            if (x != y) return x > y;
        }
        return false;
    }

    private static int[] parse(String v) {
        if (v == null) return new int[0];
        String s = v.trim().toLowerCase(Locale.ROOT);
        if (s.startsWith("v")) s = s.substring(1);
        int dash = s.indexOf('-');
        if (dash > 0) s = s.substring(0, dash);
        String[] parts = s.split("\\.");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try { out[i] = Integer.parseInt(parts[i].replaceAll("[^0-9]", "")); }
            catch (Throwable t) { out[i] = 0; }
        }
        return out;
    }
}
