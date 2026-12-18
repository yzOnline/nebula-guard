package com.nebula.guard.ui;

import com.nebula.guard.GuardEngine;

/** 页面与外壳之间的契约：页面只依赖这个接口，不直接碰 Activity。 */
public interface Host {

    /** 轻提示。 */
    void toast(String msg);

    /** 按模式起一次体检。 */
    void startScan(int mode);

    boolean scanning();

    /** 最近一次体检结果，可能为 null。 */
    GuardEngine.Report report();

    /** 切换底部页签。 */
    void openPage(int index);

    void runBg(Runnable r);

    void runUi(Runnable r);

    /** 弹出应用详情面板。 */
    void showAppSheet(String pkg, String label);

    /** 页面数据变了，通知外壳刷新顶部状态。 */
    void markDirty();
}
