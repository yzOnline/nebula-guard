package com.nebula.guard.ui;

import android.content.Context;
import android.view.View;

/** 页面基类：一个页签 = 一个 Page，根视图只构建一次。 */
public abstract class Page {

    protected final MainActivity host;
    protected final Context c;
    private View built;

    protected Page(MainActivity host) {
        this.host = host;
        this.c = host;
    }

    public View root() {
        if (built == null) built = build();
        return built;
    }

    protected abstract View build();

    /** 每次切到本页时调用，用于刷新数据。 */
    public void onShow() {}

    /** 数据来源变化后强制重建。 */
    public void rebuild() {
        built = null;
    }
}
