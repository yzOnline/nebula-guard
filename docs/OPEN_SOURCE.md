# 星云安全 · 开源引擎与训练数据调研

更新于 2026-12-04，对应星云安全 1.2.0。

## 1. 1.2.0 已接入的引擎

- **行为启发式**：权限组合、无障碍服务、未知来源、悬浮窗、短信、设备管理员等。
- **APK 结构**：读取已安装 APK 的 ZIP 目录、DEX 数量、native 库、加固壳特征、导出组件、签名证书、目标 SDK。
- **哈希签名**：对已安装 APK 计算 SHA-256，与本地签名库比对；支持从文件导入 SHA-256 列表。
- **完整性**：Root、SELinux、ADB、安全补丁等状态。
- **网络环境**：VPN、代理、DNS、连接类型。

以上都在手机本地执行，不上传应用或设备数据。APK 结构引擎只读取文件目录和清单，不执行样本。

## 2. 可用的开源引擎

| 项目 | 用途 | 许可证 | 接入建议 |
| --- | --- | --- | --- |
| [Androguard](https://github.com/androguard/androguard) | APK/DEX 解析、权限与 API 提取 | Apache-2.0 | 适合放在电脑端做特征提取，许可证宽松 |
| [Quark-Engine](https://github.com/quark-engine/quark-engine) | Android 恶意行为评分 | GPL-3.0 | 适合服务端/研究环境；闭源 App 不要直接内嵌 |
| [APKiD](https://github.com/rednaga/APKiD) | 加固壳、保护器、混淆器识别 | GPL-3.0 或商业双许可 | 适合电脑端；闭源分发需购买商业许可 |
| [MobSF](https://github.com/MobSF/Mobile-Security-Framework-MobSF) | Android/iOS 静态与动态分析平台 | GPL-3.0 | 适合做分析后台，不适合塞进手机 App |
| [YARA](https://github.com/VirusTotal/yara) | 模式匹配规则引擎 | BSD-3-Clause | 规则格式可参考；Android 原生接入需移植 libyara |
| [ClamAV](https://github.com/Cisco-Talos/clamav) | 开源杀毒引擎与病毒库 | GPL-2.0 | 适合电脑/服务器；libclamav 不能链接进闭源 App |

结论：手机端不直接嵌入 GPL 引擎。Androguard 可在电脑端做特征提取；Quark-Engine、APKiD、MobSF 更适合在电脑或服务器侧做分析与标注；ClamAV 的病毒库可以在服务器上扫描，再把哈希/YARA 结果下发到手机。

## 3. 可用的规则库与病毒库

- [YARAify](https://yaraify.abuse.ch/)：abuse.ch 的 YARA 规则共享平台，可检索和下载规则；使用前核对单条规则的作者与许可证。
- [MalwareBazaar](https://bazaar.abuse.ch/)：只收录已确认的恶意样本，提供哈希导出和 API；社区 API 免费但按 fair use，商业/营利使用可能需要付费增强 API；文件下载限制 2,000/IP/天。
- [VirusShare](https://virusshare.com/)：大规模样本库，通常需要注册/申请。
- [VirusTotal](https://www.virustotal.com/)：不是开源数据库，API 有免费额度与条款限制，适合做为可选云端复核，不适合作为唯一数据源。
- [Yara-Rules/rules](https://github.com/Yara-Rules/rules)：GPL-2.0，规则数量多，但直接打包进闭源 App会有许可证传染风险。
- [Neo23x0/signature-base](https://github.com/Neo23x0/signature-base)：YARA/IOC 集合，GitHub 许可证标识为 NOASSERTION，使用前必须逐条确认授权。

## 4. 可用于训练的数据集

| 数据集 | 规模 | 获取方式 | 主要限制 |
| --- | --- | --- | --- |
| [Drebin](https://drebin.mlsec.org/) | 5,560 个应用 / 179 个家族 | 邮件申请，说明身份与研究范围 | 学术与产业申请方式不同；不可转售 |
| [CICMalDroid 2020](https://www.unb.ca/cic/datasets/maldroid-2020.html) | 17,341 个样本，含 Adware/Banking/SMS/Riskware/Benign | 官网公开给研究人员 | 主要用于研究；引用原始论文 |
| [AndroZoo](https://androzoo.uni.lu/) | 约 2,790 万个 APK | 机构邮箱申请 API key | 禁止转售、禁止商用、禁止做应用市场；6 个月有效 |
| [RmvDroid](https://doi.org/10.5281/zenodo.2593596) | 9,133 个样本 / 56 个家族 | Zenodo | 以其页面许可为准；研究用途 |
| [AMD](http://amd.arguslab.org/) | 4,354 个样本 / 42 个家族 | 项目页面申请 | 较旧，适合做补充基准 |

建议先用 CICMalDroid 2020 做五分类基线，再用 RmvDroid 做二分类/家族分类验证，Drebin 只作为老样本基准，不要用它代表 2026 年的威胁。

## 5. 推荐的训练与落地路线

1. **训练放在电脑/服务器，不放在手机**。手机只加载训练好的模型、YARA 规则和哈希库，避免把恶意样本和训练框架塞进 APK。
2. **特征先做可解释的一组**：权限、组件、Intent、API 调用、证书、加固壳、DEX 字符串、动态行为日志。对应工具可用 Androguard（Apache-2.0）提取，Quark-Engine 做行为标注。
3. **模型先轻量**：LightGBM / 逻辑回归做二分类基线，再尝试 PyTorch；导出 ONNX 或 TFLite，Android 端用 TFLite 推理。
4. **规则与哈希分开更新**：YARA 规则走规则包，SHA-256 走哈希包；两者都在服务器生成并签名，手机端只校验签名后加载。
5. **许可证隔离**：GPL 引擎只在服务器或独立进程使用；手机端不复制 GPL 代码和规则。APKiD 若要闭源集成，走商业许可。
6. **验收指标**：除准确率外，必须看误报率（FPR）、不同厂商 ROM 的兼容性、扫描耗时和电量；安全软件误杀正常应用比漏报更容易造成真实损失。

## 6. 1.2.0 的边界

- 未内置任何真实恶意样本或未经验证的哈希，默认哈希库为空，避免误报。
- 未在真机/模拟器上做安装、滑动、扫描和导入文件的实机验收；当前只完成编译和签名校验。
- APK 结构引擎是启发式，不是 Quark/ClamAV 级别的完整行为沙箱；它的价值是快速筛出加固、过度导出组件、旧 SDK 等结构风险。
