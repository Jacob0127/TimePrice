# 时价 v0.4.0 独立功能测试报告（初版）

- 被测固定包：artifacts/TimePrice-v0.4.0-debug.apk，57,221,968 字节，SHA-256 2055ac32844a2da008e3e99b27a5c92170c8c2a6f6078e6c13661fd545609e2a。
- 功能源码提交：8be89a17b700f776cc930d62174862513e32fe98b；交付提交：9ea3eeff978841e06331deaf9fa32ae17b97e1bd。两提交之间只新增固定 APK、校验文件和实现说明。
- 测试依据：FUNCTIONAL_TEST_PLAN_V040.md、V040_INPLACE_STYLE_FEEDBACK.md、既有 R1–R6 回归基线以及固定包实现说明。
- 范围：本报告为独立功能与领域验证；真实设备操作由 qa_device_v040 负责，仅交叉引用 docs/qa/evidence/D-v0.4.0/。未改生产源码、旧证据或提交 Git。

## 1. 结论

**v0.4.0 固定候选的功能领域回归不通过，当前不建议项目经理签收或交付用户验收。** 固定 APK 可复现、旧计算/解析/历史逻辑无回归，低价拆节点、不明确候选、默认迁移、缓存清除等主体修复按当前独立用例工作；但新增样式/排版逻辑存在 3 项可复现失败，其中常见白底高饱和橙红价被错误降级改色，属于直接命中本轮“红价/高饱和价贴合”目标的 P1 缺陷。

PM 在初版探针 34 PASS/2 FAIL 后已转工程师修复；功能侧在最终定稿探针追加了常见白底 #FF5000 价色样例，随后固定为 **34 PASS/3 FAIL**。第三项 V04b 不是偶发波动，已用隔离 clean build 的类重跑复现，应纳入 v0.4.1 修复范围。

真实设备侧在 ADB 中断前仅有迁移、首次原位说明和无障碍未授权旁注回退的中间证据；授权后原位更新、歧义实机状态球、样式观感、680↔100、锁屏/保护页恢复等未完成。它们维持 BLOCKED/NOT_RUN，不能写成真机 PASS，也不能把中断中间态当作最终 FAIL。

## 2. 制品与可复现构建

| 检查 | 结果 | 证据 |
| --- | --- | --- |
| 固定包 hash/大小/版本 | PASS：57,221,968 字节，SHA-256 与交付一致；com.timeprice.app，0.4.0 / versionCode 9 | aapt2-badging.txt、apksigner-verify.txt、functional-evidence-summary.txt |
| 签名 | PASS：v2 验证通过，1 signer，Android Debug RSA；证书 SHA-256 a17a5fb…285 | apksigner-verify.txt |
| 权限 | PASS：无 INTERNET、ACCESS_NETWORK_STATE、外部存储；保留原悬浮窗/前台投影/通知/使用情况权限与可选绑定无障碍服务 | aapt2-permissions.txt、manifest 静态审查 |
| 隔离 clean build | PASS：git archive 8be89a1 到全新临时目录；离线执行 testDebugUnitTest + assembleDebug；44 tasks executed，BUILD SUCCESSFUL in 1m32s | clean-build-8be89a1.log |
| 独立构建 JUnit | PASS：23 suites，170 tests，0 failures，0 errors，0 skipped | junit-summary.txt |
| 重建 APK 对照 | PASS：57,221,968 字节，SHA-256 与固定包完全相同，byte_equal=True | clean-rebuild-hash.txt |
| 防特例/隐私静态检索 | 未发现 QA 夹具名/固定 680/100/199/168 演示输出、网络调用或截图写入路径；现有 QA 噪声词用于商品名排除而非价格特例 | 生产 rg 审查、functional-evidence-summary.txt |

## 3. 独立领域探针结果

### 3.1 通过部分（34 项）

探针为 docs/qa/evidence/F-v0.4.0/IndependentV040Probe.java，由功能 QA 独立编写，编译运行于隔离 clean build 的 8be89a1 类。完整输出见 independent-v040-probe-output.txt。

- **可访问树低价语义 A01–A08**：纯标签“到手价：”+“¥100”局部合成为唯一 PRICE 100；同屏拆节点“原价：”+“¥680”时排除原价并保留100；仅原价、裸整数100、远距标签+裸100、错基线均不晋升为价格；远距“到手价：”不与“¥100”融合；三节点“到手价：”+“¥”+“100”可正确合成100。
- **不明确页 M01–M03/M05**：活动价199/会员价168成为正式 AMBIGUOUS 状态，原价299排除；候选保留 value=199/168、label=活动价/会员价、对应 bounds；状态球/详情为“多个价格待确认”并列出“活动价 ¥199、会员价 ¥168，无法确定实付价”；拆节点仍保留双候选；从歧义切单值需两次一致确认后恢复100。
- **抖动门控 M04**：歧义已提交后单帧/单次只见168随即恢复歧义，不提交任意售价；只有持续转为单一可信价才进入 M05 的正常确认。
- **默认与迁移 P01–P04**：AppPreferences 新对象 preferInPlaceOverlay=true；版本3旧偏好迁移到版本4并默认true；v4 显式 false 保留；无版本且缺值也迁移为true。AppRepository 持久化接线另经只读源码核对，设备侧初始迁移证据见第5节。
- **缓存/快照 C01–C03、S01**：680确认后转100得到100且fromCache=false；remember100清除旧680；回切680必须全新确认而非命中旧项；新680上下文预热后可命中；紧裁仅“¥100”不被分类为强候选且不命中缓存；快照年龄含未来、早于连接、等边界和+T+1失效。
- **撤罩重测 O01**：价格不同 needsAccessibilityRemeasure=true，同价=false；同价且同一可访问行内仍可复用已测金额框。
- **正常样式/格式 V01–V07、V09–V11、T01–T02**：浅底深字、深底浅字、深红价、水平渐变、窄字宽可从合成 RGBA 中提取；字高→textSize、基线偏移、前景/背景主色合理；复杂背景与像素不足会安全降级且 alpha 均为 FF；简单细/粗笔画分别不是粗体/为粗体；普通“9时58分”在140×48框内完整拟合；紧凑格式 48分/9时58分/38时53分/10时/1时与完整详情均正确。

### 3.2 失败部分（3 项）

| 探针编号 | 级别 | 输入与独立预期 | 实际结果 | 根因线索/关联 |
| --- | --- | --- | --- | --- |
| V04b-common-bright-red-price-style-retained | **P1** | 纯白背景、清晰粗体数字、前景 #FF5000（常见橙红促销价），38px墨迹高度、无抗锯齿噪声；应保留高饱和前景并给 SOLID/高置信，而非把清晰红价判为拟合失败 | ADAPTIVE_FALLBACK，confidence=0.16019，fallbackReason=“样式拟合置信度低”；输出前景约 #CF4905，与 #FF5000 欧氏距离49.73，明显被调暗 | PriceVisualStyleAnalyzer 将 contrast 置信斜坡设为 (contrast-2)/8，而 MIN_STYLE_CONFIDENCE=0.32，等于要求对比≥约4.56；白底 #FF5000 的大号价格对比约3.0虽满足 MIN_READABLE_CONTRAST=3.0，仍被判定低置信并 ensureContrast 改色。直接违背 R4 对红价/高饱和样式优先拟合的目标。 |
| V08-low-contrast-degrades-to-readable-4.5 | P2 | #777777背景+近灰低对比字；允许安全降级，但实现说明承诺低对比自适应前景至少4.5:1 | 已正确降级 opaque，但前景/背景对比仅4.29915:1，未到承诺4.5:1；大字号仍可读 | foreground 缺失路径调 fallbackStyle(token, reason, dominant…)，用 idealForegroundBackground 直接选近白；对中等亮度 #777 对比不足4.5，未走 ensureContrast。 |
| T03-inline-fit-extreme-narrow-never-overflows | P1 | 完整“38时53分”，可用宽20px、高30px、最低可读12px；应保证完整字串不越框/不截断，或返回明确安全降级策略 | 返回12px、horizontalScale=0.72，按探针同一宽度模型估算36.63px，仍远超20px | InlinePriceTextFitter 在所需比例低于0.86后仍把 rawScale 夹在0.72，未检查该下限是否真能容纳文本；OverlayController 同样夹在0.72，maxLines=1的固定cover可能裁切或溢出。 |

对应证据：independent-v040-probe-output.txt、IndependentV040Probe.java、独立 compile 输出。三项是 v0.4.0 新建样式/排版代码缺陷，不归咎于旧计算或 OCR。

### 3.3 既有 R1–R6 回归

为适配 v0.4 给 PriceOutcome 增加 decision/candidates 后的 Java 全参构造签名，仅在临时副本更新 QA 探针的构造调用；未改原 QA 文件或生产代码，预期值不变。全部针对隔离 clean build 类执行：

| 探针 | 结果 | 证据 |
| --- | --- | --- |
| FunctionalHarness | 44/44 PASS，exit 0 | old-FunctionalHarness-output.txt |
| RegressionProbeR2 | 80/80 PASS，exit 0 | old-RegressionProbeR2-output.txt |
| R3FixtureProbe | 8/8 PASS，exit 0 | old-R3FixtureProbe-output.txt |
| R4StateProbe | 16/16 PASS，exit 0 | old-R4StateProbe-output.txt |
| R5ProductNameProbe | 5/5 PASS，exit 0 | old-R5ProductNameProbe-output.txt |
| R6FeatureProbe | 17/17 PASS，exit 0 | old-R6FeatureProbe-output.txt |
| AdversarialProbe | exit 0；原预期 NO_PRICE/UNCERTAIN 保持 | old-AdversarialProbe-output.txt |

旧计算/校验、价格负例、优惠/原价/销量排除、历史去重与商品名门控未发现回归。

## 4. 计划用例映射与未完成范围

本次是固定候选功能回归初版，不把未执行的计划行按“领域部分通过”批量改写为 PASS：

- **已实质完成并 PASS 的领域行**：V040-FUNC-006/007（低价值正反例核心）、008–010（缓存/切换/位数核心）、012–014（紧裁负例、上下文、稳定核心）、020–023/026（隐藏部分为JVM）、029–030 的纯偏好逻辑、034/036/037 的领域策略、039–046 的正常输入、047 的畸形输入安全部分、049 的几何策略、051/054/066 的纯逻辑部分、069–070 回归、073 制品/报告纪律部分。最终报告应继续以实际探针覆盖为准，不将这些映射扩张为整行自动全通过。
- **明确 FAIL**：V040-FUNC-041（常见高饱和红价被降级改色）、045/046（低对比降级未达4.5）、050（极窄 fit 仍越框）。
- **BLOCKED**：依赖授权 P03 完整运行的 V040-FUNC-015–016、024–028、032–035、048–049、052–058、059–068 等。固定包已安装且设备同事完成部分步骤，但 ADB 中断，不能用中间截图代替最终真机验收。
- **NOT_RUN**：真实线上购物应用、跨厂商字体/密度矩阵、长时间性能/电量、更多复杂徽章圆角（源码中 cornerRadiusPx 始终为0，当前未配置独立像素期望）等。不得写为通过。

## 5. 实际 APK 与设备交叉引用（非最终设备签收）

设备证据目录 docs/qa/evidence/D-v0.4.0/ 当时由 qa_device_v040 负责；功能侧未操作设备、未修改其证据。可引用的中断前中间事实见 INTERIM_DEVICE_LINK_LOSS.md：

- P03 安装固定 hash/版本成功，冷启迁移写入 prefer_in_place_overlay=true、preference_version=4，原工资/排班/历史/状态球配置保留；首次启用出现 v0.4 原位说明页；选“先用旁注”后普通680以完整底价+不遮挡旁注显示38时53分，且状态明确价格读取未授权。这些是该设备上的初步 PASS 观察，但正式签收应由设备报告收口。
- 随后运行中临时启用自有无障碍后，ADB 多次丢失；09截图记录的是低价页尚在中间识别的状态，不能认定为最终漏读或最终通过。
- 授权的原位680、680→100/100→680、不明确页真实状态球/详情、样式截图量测、无重影、默认授权流程完整拒绝分支、锁屏/受保护页、重启恢复等仍未完成；本报告不为它们签 PASS。

## 6. 新缺陷与建议

- **BUG-F-040（P1）**：常见白底高饱和橙红价被误判低置信并改色降级；关联 V040-FUNC-041/058，证据 V04b。
- **BUG-F-041（P2）**：低对比 fallback 仅4.299:1，未达到声明的4.5:1；关联 V040-FUNC-045/046，证据 V08。
- **BUG-F-042（P1）**：极窄金额 token 下“完整不截断/不越框”不成立；关联 V040-FUNC-050，证据 T03。

建议工程师在 v0.4.1 修复后仍保留新固定 APK/提交/哈希，独立重跑三类反例、170项 JUnit、旧 R1–R6 探针及本报告独立探针，并由设备同事完成 P03 全量真机与视觉验收。当前 v0.4.0 不满足 P0/P1 全闭环条件，不建议项目经理验收。
