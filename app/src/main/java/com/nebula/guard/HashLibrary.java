package com.nebula.guard;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/** 本地哈希签名库：支持内置库 + 用户导入的 hash 列表。 */
public final class HashLibrary {

    private static final String IMPORTED = "imported_hashes.txt";

    private HashLibrary() {}

    public static Set<String> load(Context ctx) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        read(ctx, "hashes.txt", out);
        File f = new File(ctx.getFilesDir(), IMPORTED);
        if (f.exists()) read(ctx, f, out);
        return out;
    }

    public static int count(Context ctx) {
        return load(ctx).size();
    }

    public static int importStream(Context ctx, InputStream in) throws IOException {
        int added = 0;
        LinkedHashSet<String> keep = new LinkedHashSet<>();
        BufferedReader br = new BufferedReader(new InputStreamReader(in));
        String line;
        while ((line = br.readLine()) != null) {
            String h = parseHash(line);
            if (h != null && keep.add(h)) added++;
            if (keep.size() >= 200000) break;
        }
        if (added == 0) return 0;

        File f = new File(ctx.getFilesDir(), IMPORTED);
        try (FileOutputStream fos = new FileOutputStream(f, true)) {
            for (String h : keep) fos.write((h + "\n").getBytes("UTF-8"));
        }
        return added;
    }

    private static void read(Context ctx, String asset, Set<String> out) {
        try (InputStream in = ctx.getAssets().open(asset)) { read(in, out); } catch (Throwable ignored) {}
    }

    private static void read(Context ctx, File f, Set<String> out) {
        try (InputStream in = new java.io.FileInputStream(f)) { read(in, out); } catch (Throwable ignored) {}
    }

    private static void read(InputStream in, Set<String> out) throws IOException {
        BufferedReader br = new BufferedReader(new InputStreamReader(in));
        String line;
        while ((line = br.readLine()) != null) {
            String h = parseHash(line);
            if (h != null) out.add(h);
        }
    }

    private static String parseHash(String line) {
        if (line == null) return null;
        line = line.trim();
        if (line.isEmpty() || line.startsWith("#")) return null;
        String[] parts = line.split("\\s+");
        if (parts.length == 0) return null;
        String h = parts[0].toLowerCase(Locale.ROOT);
        if (h.length() != 64) return null;
        for (int i = 0; i < 64; i++) {
            char c = h.charAt(i);
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) return null;
        }
        return h;
    }
}
