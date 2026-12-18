# 架构（2.0.0 起）

2.0.0 是把界面层整个推倒重来的一版。旧版所有界面画在一块 `Canvas` 上（单文件 1700 多行），滑不动、点不准、搜索框会被内容盖住，都是那套画法的直接后果。新版本按三层重排：

```
com.nebula.guard              核心层：只算数据，不认识任何视图
├── GuardEngine               体检主引擎（风险评分、Root/网络/补丁状态）
├── ApkScanEngine             安装包结构、签名、壳、哈希比对
├── PermissionAudit           16 类敏感权限授权统计
├── SelfCheck                 自检与修复
├── DeviceInspector           设备信息采集
└── ToolRegistry              已装工具识别与显式启动

com.nebula.guard.data         数据层：全部落在 SharedPreferences
├── ScanSettings              扫描模式、深度、自动体检
├── ScanHistory               扫描记录（含旧格式兼容）
├── TrustStore                信任列表
└── HashLibrary               哈希库导入

com.nebula.guard.ui           界面层：原生 View，页面之间互不干扰
├── MainActivity              外壳：顶部状态条 + 内容区 + 底部导航
├── Theme                     颜色、圆角、水波纹、按压缩放
├── Widgets                   卡片/按钮/胶囊/分隔线/进度条工厂
├── ScoreRing                 安全分圆环（自绘，只负责这一个图元）
├── Page                      页面基类
├── HomePage / AppsPage / PrivacyPage / ToolsPage / MinePage
└── Fmt                       时间、体积、延迟格式化
```

## 为什么这么切

**核心层不认识视图。** 引擎只接收 `Context`，返回纯数据对象（`Report`、`Result`、`Item`）。这样换界面不用动引擎，测试引擎也不用起 Activity。旧版引擎和界面是同一个类里的两张脸，改一个按钮要读 1700 行。

**数据层只有四件事。** 模式、历史、信任、哈希库，全部走 `SharedPreferences`，没有数据库，没有文件锁，不需要迁移脚本。

**界面层只做三件事。** 拼视图、绑数据、发起后台任务。所有耗时动作（扫应用、读权限、采设备信息）都走 `Host.runBg`，回主线程再更新视图。

## 外壳结构

```
LinearLayout (vertical)
├── 顶部状态条     固定，不参与滚动
├── FrameLayout    权重 1，五个页面叠在这，只显示当前页
└── 底部导航       固定，5 个页签
```

应用页的搜索框放在页面自己的顶部，列表是原生 `ListView`，两者是上下级关系而不是叠放关系，所以搜索框既不会被列表盖住，也不会随列表滚走。列表滑动、惯性、点击全交给系统，不再自己算坐标。

## 交互约定

- 所有可点元素都有水波纹（`RippleDrawable`）和按下缩放到 0.96 的回弹，抬手立刻复原。
- 页面切换只改可见性，不重建视图，滚动位置保留。
- 需要重建的页面（自检结果、历史清空）由页面自己暴露 `render()`。

## 版本边界

- 2.0.0 的包名、签名证书、数据结构与 1.x 完全一致，可直接覆盖安装，设置与历史记录保留。
- 1.x 的 `GuardView` 已删除，不再维护；引擎层的公开方法签名未变。
