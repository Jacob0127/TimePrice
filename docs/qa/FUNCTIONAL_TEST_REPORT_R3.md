# TimePrice 功能验收回归报告 R3（v0.1.2 最终候选）

- 负责人：独立功能测试
- 固定候选：D:\ideaCode\TimePrice\artifacts\TimePrice-v0.1.2-debug.apk
- 大小 / SHA-256：57,055,987 字节 / 1ed08305db7e376a6da4b8f292118c2dcae7eb633a50be687cd6e6b37cc7a0ac（前后重算一致）
- 生产源码提交：42613522dde7cbb1046667652d7f763a27b6aca6；交付提交：7daf85a81a22ff0a312b959940ee0fba05e743e0；main=origin/main
- 新证据：docs/qa/evidence/F-v0.1.2/；旧报告、旧证据、生产代码未改动；未提交 Git。
- 范围：隔离 clean 重建、原三套独立夹具、真实 OCR 块解析回归、自身前台/商品名/会员价源码与 APK 静态确认。未操作设备；真实 UI/权限/OCR 运行仍由设备同事 R3 报告给出，不能由本报告代替。

## 1. 结论

核心价格解析、金额边界、冲突处理与构建可复现性已修复，工程候选质量明显收敛；但本轮按任务指定的真实 OCR 商品名回归在证据的实际分辨率下未达到预期，新增 BUG-F-009（P2）。因此当前不建议直接进入最终项目验收：需修复该 P2，或由产品/项目经理明确接受“横屏下商品名可为空（未知）”并调整验收要求；同时须结合设备同事 R3 的实际授权/OCR/生命周期结果。

- 隔离 clean 重建 APK 与交付包 **字节完全一致**，BUG-F-008 已关闭。
- 工程师 53 项 JVM 测试全通过；独立 FunctionalHarness **44/44**、原 AdversarialProbe 全符合、RegressionProbeR2 **80/80**。
- 原功能缺陷 BUG-F-001..003、005..008 全部由独立夹具关闭；BUG-F-004 源码静态通过，真实授权/撤销/新历史写入需设备 R3 交叉。
- R3 真实 OCR 块探针 **8 项：5 PASS / 3 FAIL**。价格和冲突判断正确；商品名在证据 PNG 实际 1280×800 下为 null，而非要求的“静音保温杯”。这 3 个 FAIL 归并为同一根因 BUG-F-009，不夸大为多个独立缺陷。
- 原86项验收计划在新候选上：**27 PASS / 0 FAIL / 59 BLOCKED / 0 NOT_RUN**；另计 R3 专项探针 5/3。真机项未测仍阻塞。

## 2. 身份、签名、权限与重建

证据：hash-size.txt、apksigner-verify.txt、aapt2-badging.txt、aapt2-permissions.txt、aapt2-manifest-tree.txt、isolated-rebuild-test.log、junit-summary.txt、rebuild-hash.txt、static-review.txt、apk-content-markers.txt、source-trace.txt。

- apksigner：Verifies，v2=true，1个 Android Debug RSA2048签名者，证书SHA-256 a17a5fbc…327285，与旧候选相同。
- aapt2：com.timeprice.app，versionCode=3，versionName=0.1.2，minSdk26/targetSdk36，label时价，launcher MainActivity；541归档条目，包含四ABI MLKit OCR库与随包模型。
- 权限：SYSTEM_ALERT_WINDOW、FOREGROUND_SERVICE、FOREGROUND_SERVICE_MEDIA_PROJECTION、POST_NOTIFICATIONS、PACKAGE_USAGE_STATS、AndroidX内部动态接收器权限；无 INTERNET、ACCESS_NETWORK_STATE、存储、通讯录、录音等。较 v0.1.1 未增加新权限。
- 从 git archive 4261352 导出47文件到全新 docs/qa/verification/rebuild-R3-4261352；原工具链 JDK21、ANDROID_HOME D:\SDK、Gradle wrapper执行 :app:testDebugUnitTest :app:assembleDebug --offline --no-daemon。44任务全部实际执行，BUILD SUCCESSFUL约1分13秒，无旧构建目录/产物复用。
- 重建 APK：57,055,987 字节，SHA-256 1ed08305db7e376a6da4b8f292118c2dcae7eb633a50be687cd6e6b37cc7a0ac，与冻结交付包完全一致；BUG-F-008 可复现性关闭。
- 工程师 JUnit 53项、0失败、0跳过：SettingsValidator5、WorkTimeCalculator7、PriceDebouncer4、PriceParserRegressionR1 7、PriceParserRegressionR2 15、PriceParser11、LumaChangeDetector3、OwnAppVisibility1。此结果仅作工程自测记录。

## 3. 独立历史夹具回归（链接隔离重建产物）

证据：harness-compile.txt、domain-harness-output.txt、parser-adversarial-output.txt、extended-boundary-output.txt。

| 套件 | 实际结果 | 说明 |
| --- | --- | --- |
| FunctionalHarness（原样） | 44/44 PASS，退出0 | 工资/校验/去抖/性能原44项全通过；F-PRICE-006、F-PRICE-014均保持通过 |
| AdversarialProbe（原样） | 20行均符合预期，退出0 | 原负向后缀保留主价、负号/优惠/畸形token拒绝、冲突仍UNCERTAIN |
| RegressionProbeR2（原样） | 80/80 PASS，退出0 | 先前7个失败样例全部通过：优惠了680元/优惠金额680元/减免680元、原价只需680元、三个ASCII逗号标点场景；合法正价、会员/活动/券后语义、多候选仍正确 |

这些夹具使用 QA 自有独立输入和预期；工程师53项测试通过不作为上述结果来源。

## 4. R3 真实 OCR 块专项回归

独立探针：docs/qa/verification/R3FixtureProbe.java；实际输出：r3-fixture-probe-output.txt。程序直接读取设备同事 D-v0.1.1 的真实 OCR JSON，重建 OcrBlock 文本与像素 Bounds；未复制工程师测试代码。41/45/48对应 PNG 实际均为1280×800，悬浮窗旧位置(0,0)，遮罩取 Bounds(0,0,410,330)。不修改原 OCR 证据。

| 检查 | 输入/尺寸 | 预期 | 实际 | 状态 |
| --- | --- | --- | --- | --- |
| 41 真实普通商品 | 31行真实OCR，1280×800，遮罩 | PRICE680，productName静音保温杯 | PRICE680，productName=null，score80，raw=¥680 | FAIL |
| 45 真实混合干扰 | 19行真实OCR，1280×800，遮罩 | PRICE680，productName静音保温杯 | PRICE680，productName=null，score80，raw=¥680 | FAIL |
| 48 真实价格并列 | 25行真实OCR，1280×800，遮罩；活动199/会员168/原价299 | UNCERTAIN，price=null | UNCERTAIN，price=null，score80，raw=￥199 / ￥168 | PASS |
| 单会员价-合并文本 | 会员价：¥168 | PRICE168 | PRICE168 | PASS |
| 单会员价-标签与金额分行 | 会员价： / ￥168，1280×800 | PRICE168 | PRICE168 | PASS |
| 单会员价-带显式商品名（补充） | 商品名称：静音保温杯；会员专享价：￥168，1280×800 | PRICE168且productName静音保温杯 | PRICE168，productName=null | FAIL（与BUG-F-009同根因，非另立缺陷） |
| 原价+到手价分行 | 原价￥299、到手价：、￥680、商品名，1280×800 | PRICE680 | PRICE680 | PASS |
| 原价+到手价同行 | 原价¥800 到手价¥680 | PRICE680 | PRICE680 | PASS |
| 对照观察（不计入实际PNG验收） | 41/45/48按1280×1920解析 | 41/45应保温杯，48 UNCERTAIN | 41/45 PRICE680、productName静音保温杯、score90；48 UNCERTAIN | OBSERVE |

结论：R3 已消除原“到手价:”被当商品名和冲突选199的问题；¥680/¥168/UNCERTAIN均正确。但任务明确要求真实41/45返回静音保温杯，在证据实际1280×800下未实现。设备同事 R2 报告也明确 M3夹具为1280×800横屏，因此不能以1280×1920对照通过替代实际尺寸验收。

## 5. R3 新缺陷

### BUG-F-009（P2）：横屏1280×800真实OCR布局中显式商品名未关联，productName为null

- 固定候选/提交：1ed08305…c7a0ac / 4261352；证据 r3-fixture-probe-output.txt、D-v0.1.1 41/45 OCR JSON及PNG。
- 复现：读取41或45全部真实OCR行，调用 PriceParser.parse(blocks,1280,800,Bounds(0,0,410,330))。两例均PRICE680，但productName=null；显式行“商品名称：静音保温杯”确实存在。相同块用1280×1920则返回静音保温杯，说明并非OCR缺字，而是屏幕尺寸相关搜索窗口。
- 源码原因证据：PriceParser.findProductName 的 maxDistance=max(160,height*0.16)。height=800时上限160；显式商品名中心y≈168，实际价格中心y≈379，相差≈211>160，被跳过。height=1920时上限307，能包含；显式会员价补充输入同样因距离约172>160返回null。独立探针只确认该行为，未修改生产代码。
- 预期/实际：按 R3 任务，41/45应PRICE680且productName=静音保温杯；实际价格正确但商品名为空。原问题“到手价:”被当商品名已消失，因此不夸大为错误数据，当前是真实商品名缺失。
- 影响：横屏/较小逻辑高度设备上，历史记录商品名会缺失；价格与工时不受影响，且不会再写价格标签冒充商品名。建议P2。若产品认为null/未知可接受，应正式豁免并调整任务预期；否则应放宽显式商品名关联窗口或按垂直间距而非仅中心距判断，并保留噪声过滤。

## 6. 修复源码与交付 APK 确认

- 自身前台屏蔽：TimePriceApplication注册ActivityLifecycleCallbacks，onActivityStarted/Stopped维护OwnAppVisibility计数StateFlow；ScreenCaptureService收集visible，并在启动完成、帧到达、processFrame、恢复、重新显示时检查；自身前台时进入blocked，清空旧价/重置去抖与画面检测、卡片显示等待其他应用；离开后重新两次确认。另在已授权UsageStats时用SourceAppResolver.isOwnPackageForeground辅助判断。机制真实，无占位/假数据。
- 会员价：PriceParser的priceKeywordRegex/positiveLabelOnly新增会员专享价、会员优惠价、会员价、超级会员价、VIP/SVIP系列、粉丝价、专享价、尊享价等；独立单会员价两场景PRICE168，并列时UNCERTAIN。会员价为当前候选而非原价干扰。
- 商品名：findProductName新增“商品名称/商品名/品名”显式优先与isPlausibleName过滤，价格标签、自身UI词、金额单位不再成为商品名。1280×1920对照通过，但实际1280×800存在BUG-F-009。
- 边界：RIGHT_BOUNDARY区分逗号后数字与标点；negativeSuffix扩展优惠形态与只需限定语。独立80/80证明有效。
- 交付追溯：隔离重建与交付哈希/大小完全一致，故隔离编译类、字符串与交付APK一致。APK dex标记检出OwnAppVisibility/onActivityStarted及会员专享价/会员价/商品名称；未检出旧“当前屏幕”/fakeocr等。生产源扫描无固定价格/假OcrEngine/旧占位。真实MLKit模型与四ABI库仍在包内。

## 7. 缺陷关闭矩阵

| 缺陷 | 当前状态 | R3 证据 |
| --- | --- | --- |
| BUG-F-001 P1 负向后缀误杀主价 | 已关闭 | FunctionalHarness44、AdversarialProbe、RegressionProbeR2 |
| BUG-F-002 P1 优惠/负号金额当正价 | 已关闭 | 原复现+RegressionProbeR2 80/80，含优惠了/金额/减免；R3未发现同类残留 |
| BUG-F-003 P2 畸形token前缀截断 | 已关闭 | 严格非法输入全部拒绝，合法小数/千分位保留 |
| BUG-F-004 P2 历史来源占位 | 静态已修复；设备R3待交叉 | SourceAppResolver真实AppOps/UsageStats/PackageManager，只在确认+历史开启写库前调用，未授权“来源未授权”，DBv2迁移合理；设备R2已实测旧库v1→v2迁移，但授权/撤销/新历史写入明确留待R3，本轮不写运行PASS |
| BUG-F-005 P1 优惠语义变体 | 已关闭 | RegressionProbeR2三项均NO_PRICE，80/80 |
| BUG-F-006 P2 原价只需 | 已关闭 | 原价只需680元NO_PRICE，80/80 |
| BUG-F-007 P2 ASCII逗号误拒 | 已关闭 | 三个标点主价场景PRICE680/699/680，畸形千分位仍拒绝，80/80 |
| BUG-F-008 P2 不可字节复现 | 已关闭 | 全新隔离clean重建57,055,987字节/哈希与交付完全一致 |
| BUG-F-009 P2 横屏商品名缺失 | 新发现，开放 | 实际1280×800夹具41/45 PRICE680但productName=null；1280×1920对照正确 |

设备同事 R2 的 BUG-D-201（自身前台误报）、BUG-D-202（冲突选199）、BUG-D-203（价格标签冒充商品名）在 R3 功能/静态层已有对应修复：自身保护真实代码进入APK、冲突独立UNCERTAIN、标签不再成为商品名；实际真机回归结果以设备同事 R3 报告为准。BUG-D-204/205等生命周期/隐私项不在功能范围，仍由设备报告判断。

## 8. 原86项计划状态（v0.1.2）

| 类别 | 总数 | PASS | FAIL | BLOCKED | NOT_RUN | 说明 |
| --- | ---: | ---: | ---: | ---: | ---: | --- |
| F-VALID | 9 | 0 | 0 | 9 | 0 | 领域校验通过，v0.1.2未真机操作 |
| F-CALC | 10 | 1 | 0 | 9 | 0 | 006纯领域PASS，其余UI/实时部分未测 |
| F-SCHED | 5 | 0 | 0 | 5 | 0 | 领域通过，设备未测 |
| F-UI | 7 | 0 | 0 | 7 | 0 | 未测 |
| F-DATA | 4 | 0 | 0 | 4 | 0 | 未测 |
| F-PRICE | 15 | 15 | 0 | 0 | 0 | 独立领域全部通过 |
| F-REC | 18 | 4 | 0 | 14 | 0 | 001/003/004/017纯状态机通过，其余需设备 |
| F-HIST | 8 | 0 | 0 | 8 | 0 | 静态修复，实际历史授权/写入/删除需设备R3 |
| F-APK | 10 | 7 | 0 | 3 | 0 | 001-007静态/重建通过；008-010需真机运行证据 |
| 合计 | 86 | 27 | 0 | 59 | 0 | R3专项真实OCR探针另计：5 PASS/3 FAIL |

## 9. 验收建议

价格、工资、边界、会员价冲突、来源代码、自身保护代码与可复现交付均已达到可验证的良好状态，原先所有功能 P0/P1 已关闭。当前唯一新开放的功能项是 P2 BUG-F-009：实际横屏1280×800下商品名缺失。若项目验收要求包含任务所写的“productName=静音保温杯”，则暂不建议进入最终项目验收，应修复或由产品明确接受null并豁免；真实淘宝/京东/拼多多/抖音/唯品会页面、授权/锁屏/安全页等仍为设备环境阻塞，不能声称已全部实测通过。

