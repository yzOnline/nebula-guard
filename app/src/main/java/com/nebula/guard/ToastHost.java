package com.nebula.guard;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

/** 引擎层需要提示用户时的统一出口，避免引擎直接依赖界面类。 */
public final class ToastHost {

    private ToastHost() {}

    public static void show(Context ctx, String msg) {
        if (ctx == null || msg == null) return;
        final Context app = ctx.getApplicationContext();
        new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(app, msg, Toast.LENGTH_SHORT).show());
    }
}
