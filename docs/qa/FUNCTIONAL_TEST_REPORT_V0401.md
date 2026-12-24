# 时价 v0.4.1 独立功能回归报告

- 固定候选：artifacts/TimePrice-v0.4.1-debug.apk，57,221,968 字节，SHA-256 4f554a2516b5d246e392f72aede31e6eabc4e8f4cbed71ba251326de13a2ae15。
- 修复源码提交：ade7f92；交付提交：0ab6848ab8f138e02a4458ebb3f5d8c8e3ca6ad3。
- 证据目录：docs/qa/evidence/F-v0.4.1/。本报告替代 v0.4.0 初版作为最新功能结论；v0.4.0 报告与固定包保持不改。
- 约束：未改生产代码、旧证据或提交 Git；真机视觉/实际 ML Kit 由 qa_device_v040 在固定包上负责，本报告不把 JVM 样式结果写成真实观感。

## 1. 结论

**功能侧建议通过 v0.4.1（范围为制品可复现、JVM 语义/样式/拟合与既有回归）；最终交付仍需设备同事完成固定 v0.4.1 的 M3 真实视觉、实际 OCR、授权/锁屏/保护页与恢复签收。**

v0.4.0 暴露的 3 项新缺陷在 v0.4.1 均按原反例独立复现为 PASS：

- 白底 #FF5000 亮橙红价保持原前景 #FF5000、SOLID 高置信，不再被调暗降级；
- #777777 低对比背景安全降级后实测量化 ARGB 对比 4.68950:1，达到 4.5:1；
- 20px 极窄框下完整“38时53分”得到 12px 字号与约 0.39308 水平缩放，估算宽 20.000001px，不越框。

独立原探针 **37 PASS / 0 FAIL**；隔离 clean build 的 **172 项 JUnit 全过**；旧 FunctionalHarness 44、RegressionProbeR2 80、R3 8、R4 16、R5 5、R6 17 及 Adversarial 均通过。固定 APK 与隔离重建字节一致。

## 2. 制品、签名、权限与范围

| 项目 | 结果 | 证据 |
| --- | --- | --- |
| 固定 APK | PASS：57,221,968 bytes，SHA-256 4f554a2516b5d246e392f72aede31e6eabc4e8f4cbed71ba251326de13a2ae15 | artifact.txt |
| 版本 | PASS：com.timeprice.app，versionName 0.4.1，versionCode 10，minSdk 26，targetSdk 36 | aapt2-badging.txt |
| 签名 | PASS：v2 校验通过，1 signer，Android Debug RSA；证书 SHA-256 a17a5fb…285，与 v0.4.0 同签名可原地升级 | apksigner-verify.txt |
| 权限 | PASS：与 v0.4.0 权限清单完全一致；无 INTERNET、ACCESS_NETWORK_STATE、外部存储；保留原 FGS/悬浮窗/通知/使用情况与用户主动开启的独立无障碍服务 | aapt2-permissions.txt、permission-delta-v040-v041.txt |
| APK 标记/结构 | PASS：544 entries；未发现 QA fixture、test APK/dex/json/txt、screenshot 或 debug-test 条目；版本与权限标记正确 | apk-entries.txt、apk-marker-scan.txt |
| 提交边界 | 修复提交只改版本号、PriceVisualStyle、OverlayController 拟合下限及对应 JUnit；交付提交只新增 v0.4.1 APK、校验文件与说明；v0.4.0 包保留 | git show/stat、artifact.txt |

## 3. 隔离 clean build

从 ade7f92 用 git archive 导出全新临时目录，离线执行 :app:testDebugUnitTest :app:assembleDebug：

- BUILD SUCCESSFUL in 2m 2s；44 tasks executed。
- JUnit：23 suites，**172 tests，0 failures，0 errors，0 skipped**。
- 重建 APK：57,221,968 字节，SHA-256 4f554a2516b5d246e392f72aede31e6eabc4e8f4cbed71ba251326de13a2ae15；与固定包 byte_equal=True。
- 证据：clean-build-ade7f92.log、junit-summary.txt、clean-rebuild-hash.txt。

## 4. 独立修复反例复核

原样使用 v0.4.0 QA 编写的 IndependentV040Probe.java（未改期望值）针对 ade7f92 隔离构建类重跑：

| 原失败项 | v0.4.1 实际 | 判定 |
| --- | --- | --- |
| V04b 白底 #FF5000 | foregroundArgb=#FFFF5000（距离0），background=#FFFFFFFF，SOLID，confidence=0.45630，fallbackReason=null；对比3.2815 | PASS，亮橙红保持原色不再误降级 |
| V08 #777/#808080 低对比 | ADAPTIVE_FALLBACK，前景纯黑 #FF000000，背景 #FF777777，量化后对比4.6894999:1 >=4.5；alpha不透明 | PASS，修复量化对比误差 |
| T03 极窄38时53分 | textSize=12px，horizontalScale=0.39308178，estimatedWidth=20.00000118px（max=20） | PASS，不越过目标宽度 |

总计 **37 PASS / 0 FAIL，exit 0**。其余34项继续通过，覆盖：

- 纯标签“到手价：”+“¥100”、原价标签+数字排除、远距/错基线/裸数字拒绝、三节点标签+¥+数字；
- 199活动价/168会员价及原价299排除、候选 value/label/bounds、状态球/详情文案、切回单值重确认与抖动门控；
- preferInPlaceOverlay 新装 true、v3→v4迁移 true、v4显式 false 保留；
- 680→100更新、清旧价映射、回切680不命中旧缓存、裸币值不强命中、快照年龄；
- 换价撤罩重测策略、普通浅/深/红/渐变样式、复杂/像素不足安全降级、不透明 alpha、正常宽度拟合与紧凑格式。

完整输出：independent-v040-probe-output.txt。

## 5. 旧功能回归

在 ade7f92 隔离构建类上复跑旧 QA 探针（仅临时适配 PriceOutcome 扩展构造签名，不改断言或原 QA 文件）：

| 探针 | 结果 |
| --- | --- |
| FunctionalHarness | 44/44 PASS，exit 0 |
| RegressionProbeR2 | 80/80 PASS，exit 0 |
| R3FixtureProbe | 8/8 PASS，exit 0 |
| R4StateProbe | 16/16 PASS，exit 0 |
| R5ProductNameProbe | 5/5 PASS，exit 0 |
| R6FeatureProbe | 17/17 PASS，exit 0 |
| AdversarialProbe | exit 0，旧 NO_PRICE/UNCERTAIN 预期保持 |

旧计算/校验、低价 100 正向解析、原价/优惠/运费/销量/月供等排除、同行混排、历史去重及商品名门控未见回归。修复范围未进入 PriceParser、PriceSemanticCache、迁移、状态球或服务 OCR 流程，源码差异与回归结果一致。

## 6. 真机与残余风险

- **M3 真机证据（独立设备同事，最终以其报告为准）**：截至本报告完成时 docs/qa/evidence/D-v0.4.1-m3/ 已有升级安装、普通680原位、低价100与 680→100 状态时间线等实机材料。只读看到时间线为：680/2333分钟原位 attached → 切价后撤罩 active_price 清空 → 100确认重挂；因设备用户保存的工资排班不是 QA 基线，100对应343分钟而非88分钟，不能用88分钟误判。该证据支持关键低价/切换链路正在实机工作，但视觉贴合、完整生命周期与最终清理仍由设备报告收口。
- **残余视觉风险1：极窄水平压缩。** T03 为避免越框，将水平比例降到约0.393；更窄真实 token 会进一步压缩（API允许最低0.001，垂直字号保持12px）。数学上不溢出，但真实屏幕可能明显窄/难读，应由 M3 判断是否可接受或改安全旁注。
- **残余视觉风险2：合成像素不等于厂商字体。** 红价/深色/渐变/低对比 JVM 拟合已通过，但真实抗锯齿、字重阈值（细合成样曾被归 MEDIUM）、圆角徽章（当前 cornerRadiusPx 仍恒为0）与厂商字体差异仍需真机截图结论。
- **真机未闭环项**：不明确页真实状态球/详情与数据库无写入、权限拒绝/撤销全分支、滚动多商品、隐藏/暂停/锁屏/FLAG_SECURE恢复、重启后不复活旧样式、实际 ML Kit 低价时序和性能，继续以 D-v0.4.1-m3 最终设备报告及功能计划 NOT_RUN/BLOCKED 项为准。

## 7. 签收建议

功能技术条件方面，v0.4.1 固定包的字节可复现性、JUnit、旧探针和三项缺陷回归已闭环，**建议功能侧通过并交项目经理汇总最终验收**；若 M3 真机报告确认高饱和红价/原位样式无底价露出、无重影、极窄压缩可读、低价680↔100及生命周期通过，则无功能阻塞项。若真机发现视觉或极窄可读性问题，应登记新缺陷而不推翻已在固定包上通过的 JVM 事实。
