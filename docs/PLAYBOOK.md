# 操作手册：以后怎么做

这份写给下一次动手的自己。照着做，不需要重新回忆环境。

## 一、环境（云主机）

| 项 | 路径 / 值 |
| --- | --- |
| JDK | `/home/user/jdk/jdk-17.0.21.1+2` |
| Android SDK | `/home/user/.buildozer/android/platform/android-sdk` |
| build-tools | `37.0.0` |
| Gradle | `~/.gradle/wrapper/dists/gradle-8.14.3-bin/*/gradle-8.14.3/bin/gradle` |
| 工作副本 | `/home/user/Doubao/chats/4474747487238658/repo-work/nebula-guard` |
| keystore | `烽火攻城-Java/keystore/nebula-release.jks`，alias `nebula`，口令 `NebulaOS2026` |

## 二、改一版的标准流程

```bash
cd /home/user/Doubao/chats/4474747487238658/repo-work/nebula-guard
export JAVA_HOME=/home/user/jdk/jdk-17.0.21.1+2
export ANDROID_HOME=/home/user/.buildozer/android/platform/android-sdk
GR=$(ls -d ~/.gradle/wrapper/dists/gradle-8.14.3-bin/*/gradle-8.14.3/bin/gradle)

# 1. 改版本号
sed -i 's/versionCode 11/versionCode 12/; s/versionName "2.1.0"/versionName "2.2.0"/' app/build.gradle

# 2. 编译（必须加 --offline，云主机不走外网依赖）
$GR :app:assembleRelease --offline

# 3. 对齐 + 签名
BT=$ANDROID_HOME/build-tools/37.0.0
KS=/home/user/Doubao/chats/4474747487238658/烽火攻城-Java/keystore/nebula-release.jks
cp app/build/outputs/apk/release/app-release-unsigned.apk /tmp/u.apk
$BT/zipalign -f 4 /tmp/u.apk /tmp/a.apk
$BT/apksigner sign --ks "$KS" --ks-key-alias nebula \
  --ks-pass pass:NebulaOS2026 --key-pass pass:NebulaOS2026 \
  --v2-signing-enabled true --v3-signing-enabled true \
  --out /home/user/Doubao/chats/4474747487238658/NebulaGuard-2.2.0.apk /tmp/a.apk

# 4. 三项校验，缺一不可
$BT/apksigner verify -v /home/user/Doubao/chats/4474747487238658/NebulaGuard-2.2.0.apk
$BT/aapt2 dump badging /home/user/Doubao/chats/4474747487238658/NebulaGuard-2.2.0.apk | head -4
sha256sum /home/user/Doubao/chats/4474747487238658/NebulaGuard-2.2.0.apk
```

## 三、发布

```bash
cp /home/user/Doubao/chats/4474747487238658/NebulaGuard-2.2.0.apk .
gh release create v2.2.0 "NebulaGuard-2.2.0.apk" \
  --title "星云安全 2.2.0" --notes-file /tmp/notes.md
rm -f NebulaGuard-2.2.0.apk    # 别把 apk 留在工作区
git add -A && git commit -m "星云安全 2.2.0：..." && git push
```

发布说明固定三段：改了什么 / 打包信息（版本、签名、大小、SHA-256）/ **没验过什么**。

## 四、加一个新页面（架构约定）

1. 在 `ui/` 下新建 `XxxPage extends Page`，`build()` 里返回根视图。
2. 需要滚动就用 `ScrollView + Widgets.card()`；需要长列表就用 `ListView`（不要塞进 ScrollView）。
3. 需要网络/磁盘/包管理查询，一律走 `host.runBg(...)`，结果回 `host.runUi(...)` 更新视图。
4. 数据变更后调自己的 `render()` 重建，不要 `notifyDataSetChanged` 到处飞。
5. 页签数量固定五个，新页面请挂到已有页签下的入口，不要加第六个。

## 五、必须做真机验收的清单

云主机没有设备，以下每次发版都要在手机上过一遍：

- [ ] 冷启动到首屏，不闪退、不白屏
- [ ] 五个页签逐一点开，滚动到底部，不卡顿
- [ ] 应用页搜索框输入、清空、键盘弹起时列表不被遮挡
- [ ] 应用列表滑到底，点击任意应用弹出详情，权限条目与系统设置对得上
- [ ] 跑一次体检，分数、风险列表、系统状态有值
- [ ] 切到「隐私」，权限列表能出数，点一行能跳系统设置
- [ ] 「工具」里已装工具能调起；「我的」设备详情能复制
- [ ] 有新版时弹窗出现，点"以后再说"能关闭
- [ ] 断网状态下点"检查更新"，只提示失败，不崩溃

## 六、出问题怎么定位

| 现象 | 先看哪里 |
| --- | --- |
| 启动闪退 | 「我的 · 上次崩溃记录」，里面有版本、机型、堆栈 |
| 分数一直 0 | 体检是否真的跑完；`GuardEngine.Report.score` 初值 100，0 说明没回填 |
| 权限列表为空 | 是否首次进入就 `render()`，`onShow()` 里是否触发 `load()` |
| 更新检查总失败 | GitHub API 60 次/小时限流，等一小时或看 302 兜底是否生效 |
| 列表点击没反应 | 行内是否有可点控件吃掉了事件；ListView 用 `setOnItemClickListener` |

## 七、节奏建议

- **大版本 3–4 周一次**，中间只修 bug；不要每个灵感都发一版，用户会烦。
- 每版只做一类事：要么加能力，要么修稳定性，不要混在一起。
- 每次发版在 ROADMAP 里把做完的划掉，把新冒出来的问题记进 RESEARCH 的"未解决清单"。
- 真机反馈优先于自己的猜测；用户说"点不动"，先怀疑布局层级，再怀疑点击区域。

## 八、边界（不要越）

- 不改包名、不换签名证书，否则老用户无法覆盖升级。
- 不打包第三方病毒库文件，避免许可证冲突；只提供导入器。
- 不申请短信、通话记录、通讯录权限，一旦申请就再也说不清。
- 不上传任何扫描结果，包括"匿名统计"。
