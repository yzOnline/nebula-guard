# 资料汇编（2026-12）

写这份东西的目的不是凑资料，是回答三个具体问题：**别人怎么做**、**哪些现成东西能直接用**、**平台在哪划了红线**。每一条都写明来源，后面 ROADMAP 里的取舍都从这儿推出来。

## 一、竞品把功能拆成了四块

**360 手机卫士**的功能面很宽：病毒查杀、骚扰拦截、清理加速、手机防盗、程序锁、来电秀、降温、WiFi 检测、生活记录。它的隐私政策把这些功能逐项对应到了权限与云端查询——例如清理加速会上传已安装应用名和 SD 卡根目录去云端比对规则，欺诈拦截会把可疑短信/号码送到云安全中心查询。

**火绒安全 6.0** 的划分更接近工程视角，四大块：病毒查杀、防护中心、访问控制、安全工具。防护中心下面按场景列：恶意行为监控、内存防护、U 盘保护、下载保护、邮件监控、系统加固、应用加固、风险软件监控、软件安装拦截、隐私设备保护（摄像头/麦克风被调用时弹窗）、浏览器保护、联网控制。

对星云安全的直接结论：

- 360 的路线是**云端规则 + 全功能**，代价是必须上传数据；火绒的路线是**本地引擎 + 分场景防护**，代价是规则要靠自己维护。
- 我们没有云端，也没有病毒分析师，所以只能走火绒那条路，但把"防护"换成"可见"：不拦截，先把谁拿了什么权限、谁在后台常驻讲清楚。
- 摄像头/麦克风调用提示这一条值得抄——Android 有现成回调（`CameraManager.AvailabilityCallback`、`AudioManager.registerAudioRecordingCallback`），不需要 root。

来源：
- [360 手机卫士功能介绍](http://shouji.360.cn/v2/intro.html)
- [360 手机卫士隐私政策（安卓版）](http://www.360.cn/privacy/v3/shoujiweishi.html)
- [火绒安全软件 6.0 用户操作手册](https://cdn-www.huorong.cn/Public/Uploads/uploadfile/files/20250423/huoronganquanruanjian6.0yonghucaozuoshouce6.0.6.0banben.pdf)

## 二、开源签名库：Hypatia 是唯一能直接借鉴的样本

Hypatia 是 DivestOS 团队做的开源 Android 恶意软件扫描器，AGPLv3，代码不到 1000 行。关键设计：

- **用 ClamAV 风格的签名库**，序列化成 Guava BloomFilter，查询 O(k)。
- 一次读取同时算 MD5 / SHA-1 / SHA-256。
- 完全离线，联网只用于下载签名库；签名库有 GPG 分离签名校验。
- 默认库全开时内存占用 120MB 以内；1MB 文件 20ms 内扫完，40MB 文件约 1s。
- 实时扫描靠递归 `FileObserver`，多线程，只用一半核心。

可借用 / 不可借用：

| 做法 | 我们能不能用 | 原因 |
| --- | --- | --- |
| BloomFilter 存哈希 | 能 | 纯 Java 可实现，几十万条签名只占几 MB |
| ClamAV .hdb/.hsb 哈希库格式 | 能 | 格式是公开的文本/二进制，可直接解析导入 |
| 整套 ClamAV 引擎（libclamav） | 不能 | C 库 + JNI，APK 会从 200KB 涨到 20MB 以上 |
| AGPLv3 代码直接抄 | 不能 | 本项目是 MIT，AGPL 有传染性；只能借鉴思路，不能复制代码 |
| 实时 FileObserver 常驻 | 谨慎 | 常驻进程耗电、被 ROM 杀，用户感知差 |

另一个现实问题：Hypatia 的库来自 ClamAV、ESET、MalwareBazaar 等，**授权各不相同**（GPLv2 / BSD / CC0 / CC BY），直接打包进 MIT 项目会有许可证冲突。可行的做法是"用户自己导入"——App 只提供导入器和格式解析，库文件由用户从上游下载。

来源：
- [Hypatia 项目主页（GitLab）](https://gitlab.com/divested-mobile/hypatia/)
- [ClamAV 官方文档](https://docs.clamav.net/)

## 三、平台红线：普通应用读不到 AppOps 历史

这是本轮调研里最有价值的一条。

- `AppOpsManager` 确实记录了"哪个应用什么时候用了相机/定位"，`getPackagesForOps` 能读最近一次访问时间。
- 但读取别人的 app-ops 需要 `GET_APP_OPS_STATS`，这个权限的 protectionLevel 是 `signature|privileged|development`，**普通应用拿不到**，只能靠 root 或 ADB 手动授予（App Manager 这类工具就是这么干的）。
- 想让别的应用的权限模式生效需要 `UPDATE_APP_OPS_STATS`，只发给系统应用。

所以星云安全的权限审计只能停在"授予状态"这一层，做不了"调用时间线"。要做，就得走 Shizuku/ADB 授权这条路——这是 3.0 的候选项，不是 2.x 能顺手加的。

来源：
- [AOSP AppOpsManager 说明](https://android.googlesource.com/platform/frameworks/base/+/master/core/java/android/app/AppOps.md)
- [AOSP 权限说明（GET_APP_OPS_STATS）](https://android.googlesource.com/platform/frameworks/base/+/master/core/java/android/permission/Permissions.md)
- [App Manager 关于 app ops 的说明](https://muntashir.dev/AppManager/ru/)

## 四、更新检查：API 每小时 60 次，必须留兜底

- GitHub REST API 未认证限额 **60 次/小时/IP**，认证后 5000 次；这个额度按出口 IP 共享，同一台机器上别的脚本能把额度花光。
- 花光后 `api.github.com/repos/{owner}/{repo}/releases/latest` 返回 403。
- 兜底方案：请求网页版 `https://github.com/{owner}/{repo}/releases/latest`，它返回 302，`Location` 头就是 `.../releases/tag/vX.Y.Z`，不用读正文。这个路径不吃 API 额度。

2.1.0 的 `UpdateChecker` 就是按这个思路写的：先 API，失败退到 302 解析；两天内自动检查过就不再打扰；用户可以"跳过此版本"。

来源：
- [GitHub API 限流与 releases/latest 兜底实践](https://dev.to/ashwar_sadh_f7abe6f82c8e9/the-github-api-rate-limit-broke-my-self-updater-for-20-minutes-falling-back-to-the-releaseslatest-42db)
- [self_update 关于 GitHub 限流的说明](https://lib.rs/crates/self_update)
- [GitHub REST API 版本说明](https://github.blog/changelog/2026-03-12-rest-api-version-2026-03-10-is-now-available/)

## 五、还没解决的问题清单

1. **没有真机**：云主机没有 Android 设备也没有模拟器，所有界面改动只能靠编译 + 清单校验 + 签名校验，观感和触控必须用户验收。
2. **没有病毒分析师**：误报一次就会失去信任，所以签名库宁可少、不可乱。
3. **AGPL 与 MIT 的边界**：借鉴思路可以，复制代码不行。
4. **大陆网络**：GitHub 直连不稳定，更新检查失败要能安静失败，不能弹一堆错误。
