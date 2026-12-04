package com.nebula.guard;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

public final class ToastHost {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private ToastHost() {}
    public static void show(Context ctx, String text) {
        MAIN.post(() -> Toast.makeText(ctx.getApplicationContext(), text, Toast.LENGTH_SHORT).show());
    }
}
