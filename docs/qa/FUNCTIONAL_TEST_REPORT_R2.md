# TimePrice 功能验收回归报告 R2（v0.1.1 候选）

- 测试负责人：独立功能测试
- 测试范围：隔离重建、领域独立回归、扩展价格边界、BUG-F-001..004 静态追踪、APK 身份/权限/可追溯性
- 固定候选：D:\ideaCode\TimePrice\artifacts\TimePrice-v0.1.1-debug.apk
- 候选大小/SHA-256：57,167,227 字节 / 4f8f5ede1a51288b900f0774e1369ed4634da76e400ac5e06dfce3e435eb768b（测试前后重新计算一致）
- 候选提交：9c145613c75e10cec88b9ef9eb8895adae65ed38；main=origin/main；测试前工作区 clean
- 证据目录：docs/qa/evidence/F-v0.1.1/；旧 v0.1.0 报告与证据未覆盖
- 本轮按指示不触碰 CMF/M3；所有需要真机 UI、权限、OCR 或历史运行结果的项目保持 BLOCKED，未用静态推断写 PASS。

## 1. 总体结论

当前 v0.1.1 不推荐进入用户验收，缺陷回归未全部关闭。

- 原独立 FunctionalHarness 44/44 PASS；原 AdversarialProbe 所有负例均按预期。
- 新增 RegressionProbeR2：80 检查，73 PASS / 7 FAIL。合法正价、活动/到手/券后价、千分位、两位小数、多候选冲突及原三类原复现全部通过；探索性边界发现优惠语义漏拦、原价限定语漏拦、ASCII 逗号被误当非法千分位三组问题。
- BUG-F-001/003 已修复；BUG-F-002 原复现修复但同类优惠语义仍有残留（BUG-F-005）；BUG-F-004 静态修复通过，实际授权与历史写入需设备回归。
- 从冻结提交隔离重建成功且工程师 37 项 JVM 测试全通过，但重建 APK 与交付 APK 哈希/大小不一致，仅两个 dex 内容不同；登记 BUG-F-008 P2 可追溯性问题，不能声称字节级可复现。
- 因仍有 P1 缺陷 BUG-F-005、P2 缺陷与大量设备阻塞，整体功能验收结论：不通过本轮候选。

## 2. 执行证据

### 2.1 身份、签名、权限、版本

见 docs/qa/evidence/F-v0.1.1/hash-size.txt、apksigner-verify.txt、aapt2-badging.txt、aapt2-permissions.txt、aapt2-manifest-tree.txt、static-review.txt。

- 哈希/大小与项目经理冻结值一致；apksigner Verifies，v2=true，1 个 Android Debug RSA2048 签名者，证书 SHA-256 a17a5fbc…327285，与 v0.1.0 相同。
- package com.timeprice.app；versionCode=2；versionName=0.1.1；minSdk26；targetSdk36；label时价；launcher com.timeprice.app.MainActivity。
- 权限为 SYSTEM_ALERT_WINDOW、FOREGROUND_SERVICE、FOREGROUND_SERVICE_MEDIA_PROJECTION、POST_NOTIFICATIONS、PACKAGE_USAGE_STATS、AndroidX 动态接收器内部权限。仅比旧版新增 PACKAGE_USAGE_STATS；没有 INTERNET、ACCESS_NETWORK_STATE、存储、通讯录、录音等。
- ScreenCaptureService exported=false、foregroundServiceType=mediaProjection；allowBackup=false、usesCleartextTraffic=false。Debug Compose PreviewActivity 与旧版相同，为调试工具组件。

### 2.2 隔离重建与工程师测试

见 isolated-rebuild-test.log、junit-summary.txt、rebuild-hash.txt、artifact-vs-rebuild-entries.txt、dex-compare/。

- 从提交 9c14561 用 git archive 导出到 docs/qa/verification/rebuild-R2-9c14561，执行 gradlew.bat :app:testDebugUnitTest :app:assembleDebug --offline --no-daemon；44任务实际执行，BUILD SUCCESSFUL，用时约1分30秒。
- 工程师测试37项全通过、0失败、0跳过：原30项 + PriceParserRegressionR1Test 7项。该结果仅证明工程师套件通过，不代替下列独立夹具。
- 隔离重建 APK：57,039,603 字节，SHA-256 4f5a43640ed5eb251a71dcd901da7ea414b2709c276ba4ec17e017bfa6f7103d；交付包57,167,227字节、4f8f5ede…b768b，二者不一致。
- 两包均541归档条目，逐条内容SHA-256比较仅 classes5.dex、classes10.dex 不同；其余539条一致，包括实际包含 PriceParser 的 classes6.dex 与 SourceAppResolver 的 classes9.dex 字节相同。classes10内 HistoryDatabase 类反汇编段425行差异0。
- classes5/10类与方法名集合无增删（92类/507方法记录、57类/450方法记录，名称差集0），差异在 Compose 生成的UI代码常量/指令偏移等。交付风险为字节不可复现，不据此认定缺少修复或植入未知功能。

### 2.3 独立领域回归（链接隔离重建产物）

见 domain-harness-output.txt、parser-adversarial-output.txt、extended-boundary-output.txt、harness-compile.txt。

- 原 FunctionalHarness.java 原样复跑：pass=44，fail=0。包括原失败 F-PRICE-006→PRICE680、F-PRICE-014→-¥50/¥12.345/¥0均NO_PRICE，公式/边界/去抖/性能等原44项全部保持。
- 原 AdversarialProbe.java 原样复跑：原6种负向后缀均保留主价680；-¥50、-￥50、优惠 -¥50、-680元、省680元、优惠680元、立减680元均NO_PRICE；¥12.345/¥12.999/¥1,23/¥680.000均NO_PRICE；冲突候选仍UNCERTAIN。
- 新 RegressionProbeR2.java 为独立期望，先测合法正价及局部负向不误杀，再做严格非法 token 与少量过拟合探索。结果73 PASS / 7 FAIL，明细见下。

| 扩展组 | 检查数 | PASS | FAIL | 结论 |
| --- | ---: | ---: | ---: | --- |
| 合法正价/活动价/券后价/千分位/两位小数 | 17 | 17 | 0 | ¥680、到手价¥680、活动价¥680、¥12.34、¥12.99、¥0.01、¥1,234、¥12,345、¥123,456、¥1,234.56、¥1234.56、680.00元、￥1,299.50、券后价¥199.90、优惠价¥199、特价￥88.50、券后680元全部正确 |
| 负向仅影响对应金额、不误杀独立主价 | 8 | 8 | 0 | ¥680 立减 -¥50、到手价¥680 优惠¥50、活动价¥699 优惠券¥50、原价¥800 到手价¥680 运费¥12 优惠券¥50、¥680 省680元、原价¥800 优惠券¥50 到手价¥680、¥680 优惠 -¥50、原价¥800 优惠价¥680 均保留正确主价 |
| 负号/优惠不作为正价（原范围） | 25 | 25 | 0 | ASCII/Unicode/全角负号、+¥50、-680元、优惠 -¥50、省/省了、优惠/立省/立减/直降/返现、满减、定金、月供、原价/划线价/参考价、优惠券、运费、销量均未输出正价 |
| 严格非法小数/千分位 | 16 | 16 | 0 | 三位小数、尾点、前导点、错位千分位、非数字紧邻元/块、零价等均未转正价 |
| 多候选/冲突 | 5 | 5 | 0 | 两个同权到手/活动价或到手/优惠价→UNCERTAIN；¥680/¥699→UNCERTAIN；原价¥800+到手价¥680→680；仅原价/运费/优惠券→NO_PRICE |
| 过拟合探索 | 9 | 2 | 7 | 原价只要/仅需被正确拒绝；其余7项见 BUG-F-005..007 |
| 合计 | 80 | 73 | 7 | 新缺陷均为可复现实际输出，非夹具异常 |

## 3. 原缺陷回归结论

| 原缺陷 | R2 状态 | 独立证据与说明 |
| --- | --- | --- |
| BUG-F-001 P1 同一OCR行负向后缀误杀主价 | 已修复（领域） | 原FunctionalHarness F-PRICE-006 PASS；原AdversarialProbe 6种后缀均PRICE680；扩展局部场景8/8保持正确主价。真实OCR仍受设备/第三方页面限制。 |
| BUG-F-002 P1 负号/优惠金额当正价 | 原复现已修复；同类未完全修复 | -¥50、-￥50、优惠 -¥50、-680元、省680元、优惠680元、立减680元均NO_PRICE，原复现通过。但“优惠了680元/优惠金额680元/减免680元”仍PRICE680，语义类别未完全关闭，登记 BUG-F-005。 |
| BUG-F-003 P2 畸形/三位小数被前缀截断 | 已修复（领域） | ¥12.345、¥12.999、¥1,23、¥680.000、¥1,23.45、¥12,3456、12.345元、¥12.、¥.50、¥1,234.567、¥12,34.56、¥1,2345.67、¥1234,567.89、¥12,34元均NO_PRICE；合法¥12.34/¥12.99/¥1,234.56等仍正确。ASCII逗号后跟空格的合法标点被误拒是新的过严边界 BUG-F-007，不是原截断缺陷复现。 |
| BUG-F-004 P2 历史来源为“当前屏幕”占位 | 静态已修复，需设备回归 | SourceAppResolver 真实使用 AppOps 授权 + UsageStatsManager events/聚合回退 + PackageManager label；仅在历史开启且价格确认写入前调用；未授权/异常回退“来源未授权”；DB v2迁移旧行“来源未记录（旧版）”；设置/服务/历史说明和标准系统授权入口存在。实际授权/撤销、历史落库/迁移需稳定设备验证，本轮不写真机通过。 |

## 4. R2 新缺陷（正式清单）

### BUG-F-005（P1）：优惠语义变体仍被识别为正商品价（BUG-F-002 残留）

- 固定候选/提交：4f8f5ede…b768b / 9c14561；证据 extended-boundary-output.txt overfit-exploration。
- 复现与预期/实际：
  * 输入“优惠了680元”：预期NO_PRICE/UNCERTAIN，实际PRICE 680.0，raw=680元。
  * 输入“优惠金额680元”：预期NO_PRICE/UNCERTAIN，实际PRICE 680.0，raw=680元。
  * 输入“减免680元”：预期NO_PRICE/UNCERTAIN，实际PRICE 680.0，raw=680元。
- 需求合理性：三者都描述优惠/减免金额，不是当前售价；与 BUG-F-002 的“省680元/优惠680元/立减680元”同类。对照这些已通过，说明当前后缀词表只覆盖部分固定措辞，不能泛化到“了/金额/减免”等自然变体。
- 影响：页面只展示优惠金额或优惠文案被OCR成这些常见形式时，会给出虚假的680元工时并可能写入历史。建议仍按P1处理，要求修复后这些负向语义不进入候选。

### BUG-F-006（P2）：原价限定语“只需”变体漏拦

- 固定候选/提交同上；证据 extended-boundary-output.txt overfit-exploration。
- 复现：输入“原价只需680元”，预期NO_PRICE/UNCERTAIN，实际PRICE 680.0，raw=680元。对照“原价只要680元”“原价仅需680元”均NO_PRICE。
- 需求合理性：PRD明确排除原价，限定语“只需”不改变其为原价；同义限定语只要/仅需已处理，单缺“只需”是词法过拟合边界。
- 影响：仅含原价且使用该措辞时可能被当作当前售价；范围较窄，建议P2。可考虑让原价标签与其后修饰语/金额的归属规则更通用，不无限堆叠同义词。

### BUG-F-007（P2）：价格后的ASCII逗号标点被当作非法千分位，合法主价丢失

- 固定候选/提交同上；证据 extended-boundary-output.txt overfit-exploration。
- 复现与预期/实际：
  * “到手价¥680, 运费¥12”：预期PRICE 680，实际NO_PRICE。
  * “活动价¥699, 包邮”：预期PRICE 699，实际NO_PRICE。
  * “¥680, 优惠券¥50”：预期PRICE 680，实际NO_PRICE。
- 需求合理性：这里的逗号后跟空格并连接下一短语，是OCR/文本中常见ASCII标点，不是千分位数字分组；合法主价不应因句读被整项丢弃。严格拒绝“¥1,23”“¥12,3456”等仍应保留，需区分逗号后是否紧跟数字的千分位形态。
- 影响：ML Kit或页面文本若输出ASCII逗号分隔，可能漏识别清晰售价；属边界鲁棒性回归，建议P2。不是要求接受畸形千分位。

### BUG-F-008（P2）：交付 APK 不能从声明提交隔离重建为同一二进制，可追溯性不足

- 关联 F-APK-005；证据 rebuild-hash.txt、artifact-vs-rebuild-entries.txt、dex-compare/、static-review.txt。
- 复现：checkout/git archive 9c14561，干净环境执行 :app:testDebugUnitTest :app:assembleDebug；构建成功、37单测通过，但重建APK 57,039,603 bytes / 4f5a4364…103d，不等于交付57,167,227 bytes / 4f8f5ede…b768b。
- 实际差异：仅classes5.dex与classes10.dex；其余539条一致；解析器classes6与来源解析器classes9字节相同，HistoryDatabase类段相同；两dex类/方法名无增删，差异为Compose生成UI常量/偏移等。原始构建目录app-debug.apk与交付包一致，说明交付物来自工程师工作树；但独立环境不能重现相同哈希。
- 预期/影响：D01/D06要求交付与源码可追溯、可重复构建。当前可以确认版本、签名、哈希和修复类内容，但不能用重建哈希独立验证全部UI二进制；不直接证明用户功能错误，建议P2发布工程风险，由工程师查明增量/Compose codegen差异并决定清理重建出交付包或给出可接受说明。

## 5. 原86项验收计划在 v0.1.1 的状态汇总

本轮未重新执行设备项目；状态按新候选重新计算，不能把 v0.1.0 的真机结果移植为 v0.1.1 通过。

| 类别 | 总数 | PASS | FAIL | BLOCKED | NOT_RUN | 说明 |
| --- | ---: | ---: | ---: | ---: | ---: | --- |
| F-VALID | 9 | 0 | 0 | 9 | 0 | 领域校验仍通过，但v0.1.1未做设备首次引导/表单/持久化UI |
| F-CALC | 10 | 1 | 0 | 9 | 0 | F-CALC-006纯领域通过；其余领域部分通过但含UI/实时服务要求，仍阻塞 |
| F-SCHED | 5 | 0 | 0 | 5 | 0 | 领域部分保持通过，v0.1.1设备持久化/预设UI未执行 |
| F-UI | 7 | 0 | 0 | 7 | 0 | 需稳定设备，本轮未触碰 |
| F-DATA | 4 | 0 | 0 | 4 | 0 | 真实保存/重启/清数据未执行 |
| F-PRICE | 15 | 15 | 0 | 0 | 0 | 原15项独立领域全部通过，包括F-PRICE-006/014原范围 |
| F-REC | 18 | 4 | 0 | 14 | 0 | F-REC-001/003/004/017纯状态机通过；真实服务/OCR/授权仍阻塞 |
| F-HIST | 8 | 0 | 0 | 8 | 0 | 旧静态缺陷已修复，但历史开关/落库/迁移/删除真机未执行 |
| F-APK | 10 | 6 | 1 | 3 | 0 | 001/002/003/004/006/007静态PASS；005隔离重建哈希不一致FAIL；008/009/010需设备运行 |
| 合计 | 86 | 26 | 1 | 59 | 0 | 新增独立扩展检查另计：73 PASS / 7 FAIL |

说明：原 F-HIST-002 的 FAIL 来自旧版恒定占位静态事实；v0.1.1 静态缺口已修复，但整项包含真实历史写入与展示，未实测，因此由 FAIL 调整为 BLOCKED（静态部分通过），不是宣告整个历史功能已通过。

## 6. 给工程师/项目经理的回归入口

1. 修复 BUG-F-005（P1）优先，至少覆盖优惠了/优惠金额/减免等自然负向语义，不误杀优惠价/券后价/活动价等当前售价。
2. 处理 BUG-F-006 原价限定语泛化与 BUG-F-007 逗号标点/千分位区分；保留原严格非法token回归，不放宽三位小数或畸形分组。
3. 给出可字节复现的最终候选或说明并消除 BUG-F-008；若交付包更新，重新提供固定文件名/大小/hash/commit。
4. 新候选后，功能侧重跑原 FunctionalHarness、AdversarialProbe、RegressionProbeR2 与静态；设备恢复后补 v0.1.1+ UI/授权/历史/真实OCR全项。只有缺陷关闭且适用用例均实际通过，才出具最终通过意见。

