# 权限审计（1.6.0）

## 入口

首页 → 隐私权限 → 底部「高危权限明细」。返回键回到隐私页。

## 统计口径

- 用 `PackageManager.checkPermission(perm, pkg)` 判断，只统计返回 `PERMISSION_GRANTED` 的应用。
- 主体是第三方应用；`FLAG_SYSTEM` 的应用单独计数，在行尾显示「含系统 N」，不与用户应用混算。
- 无障碍服务读 `Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES`，按 `包名/服务名` 拆分后去重。
- 设备管理员读 `DevicePolicyManager.getActiveAdmins()`。

## 收录的 16 类权限

| 权限 | 显示名 | 风险 |
| --- | --- | --- |
| READ_SMS | 读取短信 | 高 |
| RECEIVE_SMS | 接收短信 | 高 |
| READ_CALL_LOG | 读取通话记录 | 高 |
| CALL_PHONE | 直接拨号 | 中 |
| READ_CONTACTS | 读取通讯录 | 高 |
| ACCESS_BACKGROUND_LOCATION | 后台定位 | 高 |
| ACCESS_FINE_LOCATION | 精确定位 | 中 |
| RECORD_AUDIO | 麦克风 | 高 |
| CAMERA | 相机 | 中 |
| READ_PHONE_STATE | 电话状态 | 中 |
| MANAGE_EXTERNAL_STORAGE | 所有文件访问 | 高 |
| SYSTEM_ALERT_WINDOW | 悬浮窗 | 高 |
| REQUEST_INSTALL_PACKAGES | 安装应用 | 高 |
| PACKAGE_USAGE_STATS | 使用情况访问 | 中 |
| BIND_ACCESSIBILITY_SERVICE | 无障碍服务 | 高 |
| BIND_DEVICE_ADMIN | 设备管理员 | 高 |

## 权限分怎么算

从 100 起扣：

- 每项高危权限按持有应用数扣分，单项上限 8；中危项上限 4。
- 每个「权限堆叠」应用（命中 3 项以上）额外扣 3。
- 存在无障碍服务扣 6，设备管理员多于 1 个扣 4。
- 总扣分封顶 60，所以最低分为 35，不会被算成 0。

## 已知限制

- 只能看到「授予状态」，看不到调用频次和调用时间；真正的行为审计需要 `AppOpsManager` 的历史记录，多数 ROM 不开放。
- 部分定制 ROM 会把预装但可卸载的应用标成第三方，计数会偏大。
- 系统应用被计入 `systemCount` 而不是主体，评估的是「用户装了什么」，不是「系统自带了什么」。
- 跳转设置页依赖各 ROM 对 `Settings.ACTION_*` 的支持，个别页面会被替换或缺失。
