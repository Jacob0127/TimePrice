# TimePrice 功能验收回归报告 R4（v0.1.3 最终候选）

- 负责人：独立功能测试
- 候选：D:\ideaCode\TimePrice\artifacts\TimePrice-v0.1.3-debug.apk
- 大小 / SHA-256：57,072,430 字节 / d5761619a6bcc5a18845f0be5a4d106c4ada5a0ec814d01102eb8c044082465b（测试前后一致）
- 生产源码提交：3bb79df2c76eb76afea38a0d4414699f0f1e044d；交付提交：9357a989f2e24e4d8f20afc48b165a6c24d3cad0；main=origin/main
- 证据：docs/qa/evidence/F-v0.1.3/；未修改生产、旧报告或旧证据，未提交 Git，大型构建中间物已清理。
- 范围：独立 clean 重建、历史独立夹具原样回归、真实 OCR 块与商品名回归、BUG-D-206 对应纯状态/源码审阅、APK 进入确认。未操作真机，真实授权/锁屏/FLAG_SECURE/历史落库与第三方购物App仍由设备 R4/剩余环境边界决定。

## 1. 最终功能结论

功能侧建议通过本轮候选，可提交项目验收评审。所有实际可独立执行的功能检查均通过，原功能缺陷 BUG-F-001..009 的已定义复现全部关闭；BUG-F-004 源码静态通过，真实系统授权/撤销与新历史落库须与设备同事 R4 证据交叉，不能由本报告单独写成真机通过。

- 独立 clean 重建 APK 与交付包字节完全一致：57,072,430字节、d5761619…82465b；BUG-F-008 保持关闭。
- 独立 FunctionalHarness 44/44、AdversarialProbe 全符合、RegressionProbeR2 80/80、R3FixtureProbe 8/8；新增 R4StateProbe 16/16（纯状态组件，不是设备实测）。
- BUG-F-009 在真实OCR证据的实际1280×800尺寸下关闭：41/45均PRICE680且productName=静音保温杯；48 UNCERTAIN/null；显式会员价+商品名返回168+静音保温杯。
- 原86项计划口径：27 PASS / 0 FAIL / 59 BLOCKED / 0 NOT_RUN。59项包含本轮按指示未执行的设备/UI/真实历史运行项目，不能写成全部功能已真机通过；专项夹具结果另计。

## 2. 固定包与可复现构建

证据：hash-size.txt、apksigner-verify.txt、aapt2-badging.txt、aapt2-permissions.txt、aapt2-manifest-tree.txt、isolated-rebuild-test.log、junit-summary.txt、rebuild-hash.txt、static-review.txt。

- apksigner：Verifies，APK Signature Scheme v2=true，1个 Android Debug RSA2048签名者，证书SHA-256 a17a5fbc…327285；与旧候选相同。
- aapt2：com.timeprice.app，versionCode=4，versionName=0.1.3，targetSdk36，label时价，launcher MainActivity；542归档条目，classes.dex..classes14.dex、随包MLKit模型、四ABI OCR库均在。
- 权限与v0.1.2相同：SYSTEM_ALERT_WINDOW、FOREGROUND_SERVICE、FOREGROUND_SERVICE_MEDIA_PROJECTION、POST_NOTIFICATIONS、PACKAGE_USAGE_STATS、AndroidX动态接收器内部权限；无INTERNET/ACCESS_NETWORK_STATE/存储/通讯录/录音。
- 从git archive 3bb79df导出53文件到全新docs/qa/verification/rebuild-R4-3bb79df，以JDK21、ANDROID_HOME D:\SDK、原Gradle wrapper执行 :app:testDebugUnitTest :app:assembleDebug --offline --no-daemon；44任务全部实际执行，BUILD SUCCESSFUL约1分9秒。
- 重建产物57,072,430字节，SHA-256 d5761619a6bcc5a18845f0be5a4d106c4ada5a0ec814d01102eb8c044082465b，与冻结交付包完全一致；独立确认工程师A/B可复现结果。
- 工程师JUnit 67项、0失败、0跳过：SettingsValidator5、WorkTimeCalculator7、HistoryWriteGate4、PriceDebouncer4、PriceParserRegressionR1 7、PriceParserRegressionR2 16、PriceParser11、LockStateTracker2、LumaChangeDetector5、OwnAppVisibility1、ProtectedFrameDetector5。此为工程师自测记录，不作为下列独立夹具结果。

## 3. 独立夹具实际结果（链接隔离重建产物）

证据：harness-compile.txt（最终编译JAVAC 0）、domain-harness-output.txt、parser-adversarial-output.txt、extended-boundary-output.txt、r3-fixture-probe-output.txt、r4-state-probe-output.txt。

| 独立夹具 | 实际结果 | 覆盖 |
| --- | --- | --- |
| FunctionalHarness（原样） | 44/44 PASS，退出0 | 工资、校验、显示边界、去抖、性能、原价格缺陷 |
| AdversarialProbe（原样） | 全部符合预期，退出0 | 原负向后缀、负号/优惠/畸形token、冲突 |
| RegressionProbeR2（原样） | 80/80 PASS，退出0 | 合法正价/千分位/两位小数、多候选；优惠了/优惠金额/减免、原价只需、ASCII逗号均修复 |
| R3FixtureProbe（原样） | 8/8 PASS，退出0 | 真实OCR行41/45/48、会员价、原价+到手价、实际1280×800商品名 |
| R4StateProbe（新增） | 16/16 PASS，退出0 | HistoryWriteGate、LockStateTracker、ProtectedFrameDetector、Luma majorPageChange纯状态 |

R3FixtureProbe实际输出摘要：

- 1280×800真实41：PRICE 680，productName=静音保温杯，score90，raw=¥680。
- 1280×800真实45：PRICE 680，productName=静音保温杯，score90，raw=¥680。
- 1280×800真实48：UNCERTAIN，price=null，score90，raw=￥199 / ￥168，reason多个难以区分主价格。
- 单会员价合并“会员价：¥168”及分行标签/￥168：均PRICE168。
- 显式会员价+“商品名称：静音保温杯”1280×800：PRICE168，productName=静音保温杯。
- 原价￥299+到手价/￥680分行与“原价¥800 到手价¥680”同行：均PRICE680；分行显式商品名也正确。

BUG-F-009关闭：PriceParser.findProductName新增宽度相关搜索半径与水平gap限制，1280×800半径230.4，覆盖标题与价格中心距约211.5；独立实际尺寸夹具已证实。价格仍正确、不再误用“到手价:”，且现在能取到真实商品名。旧证据与源均未修改。

## 4. BUG-D-206 对应静态与纯探针审阅

此节为源码审计与纯组件测试，不冒充MediaProjection/真机历史写入结果。

### 4.1 采样前遮罩

ScreenCaptureService.processFrame在LumaChangeDetector.sample之前调用maskOverlay(bitmap,overlayBounds)。maskOverlay先把位图顶部STATUS_BAR_MASK_FRACTION涂黑，再按屏幕/位图比例将已知悬浮卡bounds（含4px余量）涂黑；之后才采样、ProtectedFrameDetector观察、Luma observeDetailed及OCR。故自身卡片文案/按钮/透明度或状态栏时间变化不会作为页面指纹。此前R3的设备问题属运行态，由设备R4最终验证。

### 4.2 HistoryWriteGate

公开纯类HistoryWriteGate只有 recordedRevision/recordedIdentity 与shouldRecord/reset。独立R4StateProbe实测：

- revision0 identityA首次true，随后同对连续两次false。
- 同revision新identity→true一次，重复false。
- 新revision同identity→true一次，重复false。
- reset后同对再次true。
- 同revision A→B→A每次身份变化均true（真实切换商品身份允许新记录）。

服务静态集成：仅historyEnabled且确认PRICE分支才调用；identity=PriceDebouncer.keyOf(outcome)+"|"+productName；same pair不重复写。pageRevision在启动/自身前台返回/恢复等真实代际变化递增；processFrame仅当changeDetails.majorPageChange时递增；identity变化单独重新开门。Luma实测单点小变化CHANGED但非major，大面积布局变化major=true。源码与探针一致支持“同revision+identity不重复，真实majorPageChange或identity变化才写”。实际SQLite行数与状态栏/悬浮操作后的设备行为待设备R4证据。

### 4.3 相邻隐私状态组件（额外纯检查）

- LockStateTracker：初始interactive true/locked false；屏灭→blocked；屏亮仍locked（不把亮屏当解锁）；USER_PRESENT→clear；系统probe覆盖状态。服务注册SCREEN_OFF/ON/USER_PRESENT广播并周期查询Power/Keyguard；真实锁屏行为需设备R4。
- ProtectedFrameDetector：连续1/2个near-black不停止，第3个才shouldStop；亮帧重置计数；正常暗UI mean20不误报。服务在授权帧遮罩后观察，命中停止/提示；FLAG_SECURE真机表现需设备R4。

## 5. 源码与APK进入确认

- 隔离重建APK与交付包哈希/大小完全一致，故隔离编译出的类与字符串即交付APK内容。
- APK dex实际检出HistoryWriteGate/shouldRecord、ProtectedFrameDetector、LockStateTracker/onScreenOff、OwnAppVisibility、observeDetailed/majorPageChange等标记；未检出旧“当前屏幕”、fakeocr/FakeOcr。见apk-content-markers.txt。
- 生产源扫描未发现假OcrEngine、固定输出价格、旧来源占位；OcrEngine仍真实调用本地ML Kit，APK仍含随包模型与四ABI库。
- 源码提交3bb79df到交付9357a98之间app/构建配置无差异；delivery仅文档/artifact/QA记录。source-trace.txt。

## 6. 功能缺陷最终状态

| 缺陷 | 最终状态 | 证据/边界 |
| --- | --- | --- |
| BUG-F-001 P1 负向后缀误杀主价 | 已关闭 | 44、原对抗、80、R3探针均保持正确 |
| BUG-F-002 P1 优惠/负号金额当正价 | 已关闭 | 原复现与优惠语义扩展80/80均拒绝 |
| BUG-F-003 P2 畸形token前缀截断 | 已关闭 | 严格非法小数/千分位拒绝，合法值保留 |
| BUG-F-004 P2 历史来源占位 | 源码静态通过；需设备R4交叉 | 真实AppOps+UsageStats+PackageManager，只在历史开启确认写入前查询；未授权“来源未授权”；旧库v1→v2迁移R2设备已证实；R4实际授权/撤销/新历史由设备同事完成，功能报告不冒写运行PASS |
| BUG-F-005 P1 优惠语义变体漏拦 | 已关闭 | 优惠了/优惠金额/减免全部NO_PRICE，80/80 |
| BUG-F-006 P2 原价只需限定语 | 已关闭 | 原价只需680元NO_PRICE，80/80 |
| BUG-F-007 P2 ASCII逗号误拒主价 | 已关闭 | 标点主价恢复，畸形千分位仍拒绝，80/80 |
| BUG-F-008 P2 交付不可字节复现 | 已关闭 | 全新隔离重建哈希/大小完全一致 |
| BUG-F-009 P2 横屏真实商品名缺失 | 已关闭 | 1280×800真实41/45与显式会员价均取静音保温杯，R3FixtureProbe8/8 |

功能侧未发现新开放缺陷。设备侧 R3 的BUG-D-201/202/203对应修复已有R3功能/静态依据，R4设备报告应给实际真机交叉；BUG-D-204/205/206及来源授权等由设备同事最终验证，不在本报告伪写PASS。

## 7. 原86项计划状态与未覆盖边界

| 类别 | 总数 | PASS | FAIL | BLOCKED | NOT_RUN |
| --- | ---: | ---: | ---: | ---: | ---: |
| F-VALID | 9 | 0 | 0 | 9 | 0 |
| F-CALC | 10 | 1 | 0 | 9 | 0 |
| F-SCHED | 5 | 0 | 0 | 5 | 0 |
| F-UI | 7 | 0 | 0 | 7 | 0 |
| F-DATA | 4 | 0 | 0 | 4 | 0 |
| F-PRICE | 15 | 15 | 0 | 0 | 0 |
| F-REC | 18 | 4 | 0 | 14 | 0 |
| F-HIST | 8 | 0 | 0 | 8 | 0 |
| F-APK | 10 | 7 | 0 | 3 | 0 |
| 合计 | 86 | 27 | 0 | 59 | 0 |

专项另计：R3FixtureProbe 8/8 PASS、R4StateProbe 16/16 PASS。仍阻塞/有限制：本轮未重新操作真机的表单/导航/持久化、实际MediaProjection、真实历史授权/新增删除、真实FLAG_SECURE/锁屏；真实淘宝/京东/拼多多/抖音/唯品会均未验证，不能把1280×800真实OCR夹具等同于线上App准确率。Debug签名候选用于测试，不是商店发布包。

## 8. 验收建议

功能回归建议通过并提交项目经理进行项目验收：可独立验证的构建、计算、解析、去重门控、真实OCR夹具、原缺陷回归均实际通过，未发现新的功能失败。最终用户交付前，项目经理仍需合并设备同事R4对授权/锁屏/受保护页/历史落库与真实运行链路的结论，并保留第三方购物App未实测的范围说明；本报告不替代这些设备证据。

