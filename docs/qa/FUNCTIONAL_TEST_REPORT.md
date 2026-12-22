# TimePrice 功能验收测试报告（v0.1.0 候选初版）

- 测试负责人：独立功能测试
- 报告状态：初版已完成，缺陷待修复与回归；不推荐进入验收
- 报告日期：2026-12-22（设备/主机时区 Asia/Shanghai）
- 被测 APK：D:\ideaCode\TimePrice\artifacts\TimePrice-v0.1.0-debug.apk
- APK 大小：57,023,187 字节
- APK SHA-256：3cd63e0c55cb852a23046a3bf5adad1373926e0d8257ace0bbcc6d5d9ee4a05c
- 生产源码提交：0b05f1e74160eb952b171518207d5c7268fa0743
- 候选文档提交 / 测试启动时 HEAD：773fd845d50fbcf34d0f3bd6e2d496bf2df16c19
- 工作区：测试前 clean；本报告只新增 docs/qa/verification、docs/qa/evidence 与本报告，未修改 app、构建配置、冻结 APK 或 README/计划。
- 结果口径：PASS 仅指该用例的全部验收要求已有本次固定版本的直接证据；BLOCKED 表示仍有必要部分因环境原因未执行或缺少执行条件，不能算通过。领域通过但 UI/实时服务部分被阻塞的用例保留 BLOCKED，并在明细中注明领域部分 PASS。

## 1. 执行结果汇总

| 类别 | 用例总数 | PASS | FAIL | BLOCKED | NOT_RUN |
| --- | ---: | ---: | ---: | ---: | ---: |
| 输入校验 F-VALID | 9 | 1 | 0 | 8 | 0 |
| 工资计算 F-CALC | 10 | 1 | 0 | 9 | 0 |
| 工作制度 F-SCHED | 5 | 0 | 0 | 5 | 0 |
| 页面与状态 F-UI | 7 | 0 | 0 | 7 | 0 |
| 本地数据 F-DATA | 4 | 0 | 0 | 4 | 0 |
| 价格解析 F-PRICE | 15 | 13 | 2 | 0 | 0 |
| 识别协调 F-REC | 18 | 4 | 0 | 14 | 0 |
| 历史记录 F-HIST | 8 | 0 | 1 | 7 | 0 |
| APK 与交付 F-APK | 10 | 8 | 0 | 2 | 0 |
| 合计 | 86 | 27 | 3 | 56 | 0 |

结论：截至本初版，27 项通过、3 项失败、56 项阻塞、0 项未标记。存在 P1 缺陷与大量未完成的设备/实时验收，未达到“所有测试用例通过”的验收门。需工程师修复 BUG-F 并出新候选包，恢复稳定设备后补测与回归。

## 2. 已实际执行的独立证据

### 2.1 固定包核验与隔离重建

- 重新计算 APK 哈希/大小与项目经理冻结值逐字一致；apksigner 返回 Verifies，APK Signature Scheme v2=true，1 个 Android Debug RSA 2048 签名者。见 docs/qa/evidence/F-APK-001/hash-size.txt、apksigner-verify.txt、aapt2-badging.txt、aapt2-permissions.txt、aapt2-manifest-tree.txt、source-trace.txt。
- 包名 com.timeprice.app，versionCode=1 / versionName=0.1.0，minSdk=26，targetSdk=36，应用标签“时价”，含图标与可启动 MainActivity。
- 声明权限仅 SYSTEM_ALERT_WINDOW、FOREGROUND_SERVICE、FOREGROUND_SERVICE_MEDIA_PROJECTION、POST_NOTIFICATIONS 及 AndroidX 自动生成的 DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION；没有 INTERNET、ACCESS_NETWORK_STATE、使用情况、存储、通讯录等权限。
- ScreenCaptureService exported=false 且 foregroundServiceType=mediaProjection。Debug 构建另含 Compose tooling 的 PreviewActivity exported=true，属调试工具组件，不持有敏感采集；不据此判敏感服务泄露。usesCleartextTraffic=false、allowBackup=false。
- 从 0b05f1e 用 git archive 导出干净源码到 docs/qa/verification/rebuild-0b05f1e，设置 JDK21/ANDROID_HOME 后串行执行 gradlew.bat :app:testDebugUnitTest :app:assembleDebug --offline --no-daemon。44 个任务实际执行，BUILD SUCCESSFUL；重建 APK 大小 57,023,187、SHA-256 与交付包完全相同。见 docs/qa/evidence/F-APK-005/isolated-rebuild-test.log、rebuild-hash.txt、junit-summary.txt。
- 工程师自带 30 个 JVM 测试全部通过（SettingsValidator 5、WorkTimeCalculator 7、PriceDebouncer 4、PriceParser 11、Luma 3）。此结果仅证明重建与工程师自测，本报告的 PASS/FAIL 来自其下独立夹具与检查。
- APK 归档实际包含 libmlkit_google_ocr_pipeline.so（arm64-v8a、armeabi-v7a、x86、x86_64）及 assets/mlkit-google-ocr-models 中文识别模型；OcrEngine.kt 构造真实 ML Kit ChineseTextRecognizerOptions 并调用 recognizer.process(InputImage.fromBitmap)。生产源未发现固定价格输出/假 OcrEngine/网络客户端。静态确认真实随包 OCR；运行时准确率仍因设备阻塞标记未验证。

### 2.2 独立领域验收夹具

- 代码：docs/qa/verification/FunctionalHarness.java、AdversarialProbe.java。
- 方法：直接调用冻结候选已编译的领域类，输入与预期由本计划独立手算；夹具自身的首次编译问题与手算笔误在开发夹具过程中修正，未计入产品缺陷；最终执行输出才作为证据。
- 命令输出：docs/qa/evidence/domain-harness-output.txt，最终 42 个断言/记录 PASS、2 个用例 FAIL（F-PRICE-006、F-PRICE-014）。工程师测试相同类，但本夹具额外覆盖独立小数手算、阈值 60/1440/1441、千分位、叠加干扰、重叠候选、-¥50、三位小数、1000 块压力和 100 次确定性状态序列。
- 对抗输出：docs/qa/evidence/parser-adversarial-output.txt，进一步证明负向后缀污染范围与负数/优惠金额误报，并保留能正确处理的反例（包邮、立减680元、状态栏等）。

### 2.3 CMF 真机实测与环境阻塞

- 设备：J30Z30CQ611150000077（CMF / comtek_premium / Android 17 API37 / 物理 1200×1920，初始 user_rotation=1 横屏）。所有 adb 命令显式 serial；未触碰 M3。
- 对固定 APK 执行 uninstall 后重新 install，Success；logcat 清空后冷启动返回 Status ok、COLD、TotalTime 2576ms，截图与 UI 树显示首次引导“时价 TIMEPRICE / 先认识一下你的时间 / 关于你 / 必填 / 计算方式 / 按月薪换算 / 直接填时薪”。该干净卸载重装记录支持 F-VALID-001 与 F-APK-008。见 docs/qa/evidence/device/10-clean-*.txt/.png/.xml。
- 此前同设备曾出现首次启动带旧数据 ¥17.48 与后续意外出现试算 3000；随后干净重测显示正确首次引导，且发生不明写入，标记 INVALID/ENV_CONFLICT，不据此判应用缺陷。
- 尝试转竖屏继续录入后，系统宿主 com.rokol.business.pad/.ui.main.MainActivity 反复抢占前台，时价进程仍存活但被置于后台冻结，uiautomator 导出退出 137/Broken pipe。项目经理核查认定是平板自带 business.pad 环境干扰，不是同事或产品缺陷。只读记录 docs/qa/evidence/device/ENV_FOCUS_EVIDENCE.txt 显示 topResumedActivity=com.rokol.business.pad/.ui.main.MainActivity。详见 device/README.md。
- 因无法稳定在前台完成输入/点击，所有依赖录入、切页、保存、重启、多进程、MediaProjection 授权/投影、悬浮窗交互与真实第三方 OCR 的行为均保持 BLOCKED；未用源码推断代替 UI PASS。

## 3. 正式缺陷清单

### BUG-F-001（P1）：合法售价与运费/优惠/销量文案在同一 OCR 行时被错误丢弃

- 关联用例：F-PRICE-006。固定候选 SHA-256：3cd63e0c55cb852a23046a3bf5adad1373926e0d8257ace0bbcc6d5d9ee4a05c。
- 复现：以 1080×2400 屏幕、单行 Bounds(100,700,800,770) 调用 PriceParser.parse，输入“¥680 运费¥12 优惠券¥50”。实际 NO_PRICE、price=null、reason=没有找到明确且可信的当前售价。
- 扩展复现：同一边界下“到手价¥680 运费¥12”“¥680 已售1000+”“¥680 优惠券¥50”“¥680 领券”“¥680 满300减50”均实际 NO_PRICE。反例：“到手价¥680”和“运费¥12”为两个独立 OcrBlock 时返回 PRICE 680；“¥680 包邮”返回 PRICE 680。
- 预期：同一 OCR 行同时出现明确售价与独立的负向信息时，应只剔除负向金额，当前售价仍应返回 PRICE 680。至少不得因后续运费/券/销量文案丢弃前面的明确主价。
- 影响：OCR 将价格与附近标签合并成一行时，核心换算不显示；真实购物页面常见相邻价格、运费、券、销量，存在漏识别。
- 证据：domain-harness-output.txt 的 F-PRICE-006；parser-adversarial-output.txt 的 valid-price-with-negative-suffix、same-page-separate-blocks。建议检查 ownNegative 对 afterClause/beforeClause 的整句判定，避免一个负向分词污染同块内其他候选。

### BUG-F-002（P1）：带负号或“省/优惠”语义的优惠金额被识别为正商品价格

- 关联用例：F-PRICE-014。同一固定候选。
- 复现：同一主区域夹具输入 -¥50，实际 PRICE、price=50.0、score=55、raw=¥50；-￥50 与“优惠 -¥50”同样返回 PRICE 50.0。
- 扩展复现：-680元 实际 PRICE 680.0；“省680元”实际 PRICE 680.0；“优惠680元”实际 PRICE 680.0。可正确处理反例：“立减680元”返回 NO_PRICE。
- 预期：负号/立省/优惠等减价金额不得作为正商品售价；这些夹具应 NO_PRICE 或 UNCERTAIN，不输出可换算的正价。
- 影响：商品页优惠券/省钱标签若被 OCR 成上述形式，会显示与实际售价无关的工作时间，可能进入确认流程与历史。
- 证据：parser-adversarial-output.txt 的 discount-not-price 全部行。

### BUG-F-003（P2）：畸形或超过两位小数的金额被静默截断成另一个价格

- 关联用例：F-PRICE-014。同一固定候选。
- 复现：¥12.345 实际 PRICE 12.34、raw=¥12.34；¥12.999 实际 PRICE 12.99；¥1,23 实际 PRICE 1.0、raw=¥1；¥680.000 实际 PRICE 680.0。作为对照 ¥0 返回 NO_PRICE。
- 预期：人民币金额仅接受合法最多两位小数和正确千分位；对于额外小数位/畸形分组，应按明确舍入规则或拒绝，不能把前缀当完整金额静默接受。
- 影响：异常 OCR 或排版标点会产生偏差价格，风险低于负数误报但应防止。
- 证据：domain-harness-output.txt F-PRICE-014；parser-adversarial-output.txt numeric-token-boundary。

### BUG-F-004（P2）：历史记录的来源应用字段始终为占位“当前屏幕”

- 关联用例：F-HIST-002。同一固定候选。
- 静态证据：app/src/main/java/com/timeprice/app/service/ScreenCaptureService.kt 构造 HistoryRecord 时 sourceApp = "当前屏幕"；docs/engineering/IMPLEMENTATION.md 也明确“来源暂时写当前屏幕，未读取前台包名”。独立夹具不涉及 Android 服务，未伪称已查询运行中历史。
- 预期：README 要求历史保存来源应用，应记录可区分来源的信息；恒定的“当前屏幕”不能区分淘宝、京东、抖音等来源。若产品决定首版不做，应形成范围豁免并修正需求/文案，当前仍以正式承诺为验收基线。
- 影响：识别筛选和价格换算不受影响；用户回看历史时缺少来源维度，数据语义与产品说明不一致。证据：source-trace、源码冻结提交及实现说明。

## 4. 逐用例结果

### 4.1 首次设置、输入校验与设置

| 用例 | 状态 | 实际执行结果与证据 |
| --- | --- | --- |
| F-VALID-001 | PASS | CMF 卸载后重装固定 APK，冷启动 2576ms，截图/UI 树显示时价首次引导；见 device/10-clean-install.txt、10-clean-first-launch.txt、10-clean-onboarding.png/.xml、device/README.md。 |
| F-VALID-002 | BLOCKED | 独立验证器在空月薪/工时/月天数/未选制度均产生错误且 isValid=false（domain-harness）；CMF 不能稳定完成空表单点击保存的 UI 观察。 |
| F-VALID-003 | BLOCKED | 领域夹具验证月薪 0/-1、工时 0/-0.5、天数 0/-1 全部拒绝（domain-harness F-VALID-003）；对应 UI 错误文案未在稳定设备上执行。 |
| F-VALID-004 | BLOCKED | 领域拒绝 abc、12abc、NaN、Infinity、-、标点、1e309 等，未崩溃；UI 输入过滤/提示未真机覆盖。 |
| F-VALID-005 | BLOCKED | 领域接受正小数、前后空格、中文逗号并从时薪 68.18 得到有限值；科学计数 1e1 领域可解析，UI 键盘不提供该格式；界面未执行。 |
| F-VALID-006 | BLOCKED | 校验失败返回无 settings 的错误对象，不可变旧设置示例保持 12000；真机保存非法值后的持久化保留未执行。 |
| F-VALID-007 | BLOCKED | 手动试算 UI 全流程不可执行，未声称真机验证价格字段空/负/非数字。 |
| F-VALID-008 | BLOCKED | 未在稳定前台完成软键盘小数输入/失焦/收起。 |
| F-VALID-009 | BLOCKED | 领域验证时薪模式无月薪、时薪 88.5 可保存且零时薪/缺制度失败；首次时薪模式 UI 完整流程未执行。 |

### 4.2 工资计算、工作制度与设置

| 用例 | 状态 | 实际执行结果与证据 |
| --- | --- | --- |
| F-CALC-001 | BLOCKED | 领域部分 PASS：时薪 68.181818…、598.4 分钟→约 9 小时 58 分钟→约 1.25 工作日，金额 ¥68.18；首页/手动试算 UI 部分阻塞。 |
| F-CALC-002 | BLOCKED | 领域部分 PASS：100 元 88 分钟→约 1 小时 28 分钟→约 0.18 工作日；UI 未执行。 |
| F-CALC-003 | BLOCKED | 领域部分 PASS：9876.54/21.5/7.75 得到 ¥59.27、¥520.25→约 8 小时 47 分钟/约 1.13 工作日，无显示毛刺；界面未执行。 |
| F-CALC-004 | BLOCKED | 领域部分 PASS：时薪模式 85.5 得 ¥85.50、342 元→240 分钟、约 0.53 工作日；月薪改成干扰值仍 240 分钟；真机设置未执行。 |
| F-CALC-005 | BLOCKED | 领域部分 PASS（实际格式与计划字面量不同）：59→约59分钟；60→约1小时；90→约1小时30分钟；1440→约24小时；1441→约24小时1分钟且约3工作日、超24h。零分钟/末尾零省略属语义等价，未作为缺陷；真机五例未执行。 |
| F-CALC-006 | PASS | 纯领域边界：68.18 元时薪下 10 元 raw=8.800234…→约9分钟；1 元→约1分钟；0.4 元→不足1分钟；规则 HALF_UP 可复现。见 domain-harness-output.txt。 |
| F-CALC-007 | BLOCKED | 领域部分 PASS：时薪/价格 1e9→raw=60、约1小时、有限；0.30000000000000004 元价→不足1分钟无 NaN/溢出。UI 未抽查。 |
| F-CALC-008 | BLOCKED | 领域部分 PASS：同价 680 在新旧时薪下分别 598 分钟/359 分钟；实际 StateFlow 到首页/悬浮卡片即时刷新 UI 未执行。 |
| F-CALC-009 | BLOCKED | 领域校验支持两模式/规则，真机来回切换、保存、重启未执行。 |
| F-CALC-010 | BLOCKED | 真机重复点击/返回/日志稳定性未执行。 |
| F-SCHED-001 | BLOCKED | 领域枚举含双休/单休/大小周/上四休三/自定义；较早有效引导 UI 树显示这些标签，但完整选择并保存/重启的持久化未执行。 |
| F-SCHED-002 | BLOCKED | 领域部分 PASS：双休选 19.5 天保留并时薪 12000/(19.5*8)=76.923…；真机手工修改后保存重开阻塞。 |
| F-SCHED-003 | BLOCKED | 领域部分 PASS：单休23、大小周24、上四休三17、自定义18.25 均在独立输入后保留并参与公式；真机全套未执行。 |
| F-SCHED-004 | BLOCKED | 领域部分 PASS：自定义22.75保留，时薪65.934…；界面未执行。 |
| F-SCHED-005 | BLOCKED | 模型预设：双休21.75/单休26/大小周23.83/上四休三17.33/自定义null，验算手填值优先；实际点击预设是否自动填入、手改是否可见保留未真机确认。 |

### 4.3 页面、本地数据与历史

| 用例 | 状态 | 实际执行结果与证据 |
| --- | --- | --- |
| F-UI-001 | BLOCKED | 首次引导初始静态呈现可见，但进入首页核对品牌、事实值、服务状态与入口的真机导航未执行；CMF business.pad 抢占见 device/README.md。 |
| F-UI-002 | BLOCKED | 从首页到工资/历史/设置再返回的导航与输入保留未执行，不将源码路由当实测。 |
| F-UI-003 | BLOCKED | 首次表单只见到初始字段；工资设置、服务页、设置页全部控件未完成稳定 UI 截图核对。 |
| F-UI-004 | BLOCKED | 未授权/取消/暂停/异常状态的真实设备 UI 文案未执行。 |
| F-UI-005 | BLOCKED | 多尺寸、大字体、横竖屏/分屏可用性只发生环境抢占，未取得稳定完整界面截图，不判缺陷也不判通过。 |
| F-UI-006 | BLOCKED | 静态无账号登录/购买墙且首次引导无登录；未完成全程逐屏 UI 浏览。 |
| F-UI-007 | BLOCKED | 文案/占位/无障碍/TalkBack 真机核对未执行；原错误截图属并发污染已作废。 |
| F-DATA-001 | BLOCKED | 未在 UI 完成合法保存、强制结束进程并重开核对；领域可序列化设计不能代替真实持久化。 |
| F-DATA-002 | BLOCKED | 已执行卸载/重装与清数据后首次引导可见，但保存多项后的清除应用数据/历史消失未执行完整流程。 |
| F-DATA-003 | BLOCKED | 未真机只读核对保存后的本地文件字段、多次更新与重启最新值。 |
| F-DATA-004 | BLOCKED | 修改单字段保存后其余字段/单位保留及重启/重算未执行。源码 SharedPreferences 设计仅作静态审查。 |
| F-HIST-001 | BLOCKED | 静态默认 historyEnabled=false 且服务仅在开启后写库；未在稳定 UI 完成全新安装不切开关/试算/确认识别的端到端验证。 |
| F-HIST-002 | FAIL | 同一冻结源码将每条历史sourceApp恒定写“当前屏幕”，不能记录实际来源应用；行为要求不满足（BUG-F-004）。价格/工时/时间写入及 UI 行展示仍因设备阻塞未端到端实测。 |
| F-HIST-003 | BLOCKED | 去抖领域不提交抖动确认已 PASS；与真实历史表集成、UI 行数未执行。 |
| F-HIST-004 | BLOCKED | 历史开关关闭阻止新增、保留旧记录、重开新增未做真机/仓储集成。 |
| F-HIST-005 | BLOCKED | 逐条删除/全部删除/取消确认与空状态未执行。 |
| F-HIST-006 | BLOCKED | 重启保留/清数据消失/文案不等于购买未执行。 |
| F-HIST-007 | BLOCKED | 静态无网络权限/无上传代码/无截图落盘；设备真实历史文件内容、运行期文件变化与隐私删除证据未执行，不能整项 PASS。 |
| F-HIST-008 | BLOCKED | 1000 条最终展示/滚动/清空性能未执行。 |

### 4.4 价格解析与筛选（全部独立 JVM 执行）

| 用例 | 状态 | 实际执行结果与证据 |
| --- | --- | --- |
| F-PRICE-001 | PASS | 六种必选形态 ¥680、￥680、680元、价格：680、到手价：680、活动价：680 均 PRICE 680。 |
| F-PRICE-002 | PASS | ¥59.90→59.9；￥ 88.80→88.8；1299.00元→1299；¥1,299.50→1299.5。 |
| F-PRICE-003 | PASS | 原价¥680、划线价¥680、市场原价¥680 均未输出 PRICE。 |
| F-PRICE-004 | PASS | 运费、优惠券、领券立减20、满300减50、已售680件、评论680、商品编号680123、状态栏12:30/68% 均未误作正价。 |
| F-PRICE-005 | PASS | 同行原价¥800+到手价¥680→680；原价¥900+活动价¥699→699。 |
| F-PRICE-006 | FAIL | 同行有效主价+运费/优惠/销量等后缀实际 NO_PRICE，同内容拆成独立块却正确；BUG-F-001。 |
| F-PRICE-007 | PASS | 两独立同可信候选¥680/¥520 与同块双候选均 UNCERTAIN、price=null，不任意选。 |
| F-PRICE-008 | PASS | 空文本、纯导航/年份/数量/无金额文案均不产 PRICE。 |
| F-PRICE-009 | PASS | $680、US$680、HK$680、680美元 均不误输出人民币价。 |
| F-PRICE-010 | PASS | ¥ 680、到手价：\n￥ 680 元、价格¥680.00 可规范解析；夹具无崩溃。 |
| F-PRICE-011 | PASS | 到手价¥680 证据分80、普通¥599 分55，正确选高证据680；拒绝负向干扰的独立场景见其他用例。 |
| F-PRICE-012 | PASS | 悬浮窗旧文案区域被遮罩后与实际¥888→888；仅有悬浮窗文案区域→不输出价格。 |
| F-PRICE-013 | PASS | 商品标题“轻量缓震通勤跑鞋 男女同款”与到手价399 返回price399、productName标题。 |
| F-PRICE-014 | FAIL | -¥50/-￥50/优惠 -¥50→正价50；-680元/省680元/优惠680元→正价680（BUG-F-002）；¥12.345→12.34、¥12.999→12.99、¥1,23→1（BUG-F-003）；¥0 正确拒绝。 |
| F-PRICE-015 | PASS | 1000 混合块选择唯一¥249 耗时约38–46ms（多次运行），两次输出相同、无异常；未作不限设备SLA，仅证该夹具无明显性能缺陷。 |

### 4.5 连续确认、变化重查与识别协调

| 用例 | 状态 | 实际执行结果与证据 |
| --- | --- | --- |
| F-REC-001 | PASS | 状态机首次 A=680：committed=null、pending=true；不提交，符合连续两次门。 |
| F-REC-002 | BLOCKED | 状态机部分 PASS：第二个连续 A 提交一次680；真实悬浮/UI 交叉更新未执行。 |
| F-REC-003 | PASS | 纯状态机：A,B,A,B 无提交、committedKey为空；第五次连续 B 提交520，紧接着重复 B 不再提交；符合计划规定参数化时序验证范围。 |
| F-REC-004 | PASS | 状态机：已确认680后单次520不提交，回到680仍保留 confirmedKey，不错误闪动/记录；计划中的悬浮录屏为条件性附加证据，未做不影响纯时序结论。 |
| F-REC-005 | BLOCKED | 状态机部分 PASS：确认680后首次 NO_PRICE 不提交、第二次提交 NO_PRICE，再单次520不提交；实际卡片显示“暂未识别到价格”未设备实测。 |
| F-REC-006 | BLOCKED | 独立重算：680 在新时薪下359分钟、旧598分钟，只依赖已确认价格；StateFlow→真实悬浮/UI 即时换值未执行（设备环境）。 |
| F-REC-007 | BLOCKED | Luma 单元部分 PASS：FIRST/SAME/局部变化 CHANGED/reset FIRST；未对真实服务执行注入假 OcrEngine 的 OCR 调用计数与扫描日志，不能凭源码手断给全项 PASS。 |
| F-REC-008 | BLOCKED | 源码发现默认1500ms、合法间隔等与暂停逻辑，但无运行时时间戳/配置节奏实测。 |
| F-REC-009 | BLOCKED | 源码有失败退避上限逻辑，未实际注入连续异常并量测重试间隔/恢复。 |
| F-REC-010 | BLOCKED | 状态机 reset 后需两次新观测 PASS；暂停/隐藏期间真实服务不提交/不入历史、恢复UI未实测。 |
| F-REC-011 | BLOCKED | 迟到回调/取消会话需并发或真实生命周期验证；静态 generation 检查不等同实测，设备阻塞。 |
| F-REC-012 | BLOCKED | 未在可运行服务注入 OCR 异常；无超时实测。 |
| F-REC-013 | BLOCKED | 未执行旋转/画幅变化/前台恢复真实服务测试；Luma.reset 单元仅部分。 |
| F-REC-014 | BLOCKED | 状态机部分 PASS：连续两次 UNCERTAIN 会提交 UNCERTAIN；实际无价页面切换、两次确认后卡片未知未执行。 |
| F-REC-015 | BLOCKED | 无受控页面/真实服务滚动/换规格及重新采样时机实测。 |
| F-REC-016 | BLOCKED | 状态机部分 PASS：稳定第三个 A 不再提交；服务队列/历史数量/重复UI闪烁未实测。 |
| F-REC-017 | PASS | 同一 A,B,A,B 状态序列重复100次，全部前四观测无提交且第五次 B 提交520，结果一致。 |
| F-REC-018 | BLOCKED | 静态确认真实 ML Kit 本地中文依赖、四种 ABI so、随包模型、生产无硬编码假价；未完成断网/无Play服务真机实际 OCR 输出，不以静态代替运行 PASS。 |

### 4.6 APK、构建与交付静态检查

| 用例 | 状态 | 实际执行结果与证据 |
| --- | --- | --- |
| F-APK-001 | PASS | 文件/大小/SHA-256一致，apksigner Verifies v2、1 signer；提交追溯记录见 F-APK-001。 |
| F-APK-002 | PASS | package com.timeprice.app、versionName0.1.0/code1、min26/target36、label时价、图标及launcher可解析。 |
| F-APK-003 | PASS | 权限最小集符合用途；无 INTERNET/网络状态/读取存储/通讯录/短信等。AndroidX自生成权限已解释。 |
| F-APK-004 | PASS | 合并清单：MainActivity launcher exported=true 合理；ScreenCaptureService exported=false 且 mediaProjection；MLKit组件false；无明文流量。Debug Compose PreviewActivity exported=true仅工具组件，已记录，无敏感数据。 |
| F-APK-005 | PASS | 从冻结提交导出隔离源码，真实执行44任务，JUnit 30/0/0/0，重建APK与候选字节哈希完全相同。 |
| F-APK-006 | PASS | 生产源搜索未发现固定价/假引擎/调试后门；APK实际打包真实 MLKit模型与OCR native。运行时真实输出另列F-REC-018阻塞。 |
| F-APK-007 | PASS | 无网络权限、无 URL/OkHttp/Socket/远程客户端/账号后端，应用流程无注册/付款门槛；本地优先静态成立。运行期抓包未做且无INTERNET权限。 |
| F-APK-008 | PASS | 干净卸载重装后的 CMF 冷启动 Status ok/COLD/2576ms，显示首设，未在本次冷启动段见应用崩溃；后续 business.pad 抢占为环境事件。 |
| F-APK-009 | BLOCKED | 静态包名/label/icon/version已核对，安装Success；同签名升级保留设置、重装等设备操作未完成，不能整项 PASS。 |
| F-APK-010 | BLOCKED | 依赖/资产/四ABI so/模型静态齐全且无运行期下载设计；飞行模式或无Play服务的首次OCR实际执行阻塞。 |

## 5. 非缺陷观察与验收待决事项

1. 显示格式：计划 V5b/V5e 的字面量示例写“1小时0分钟/3.00工作日”，实际为“约1小时/约3个工作日”。值、阈值和单位正确且更简洁，本报告语义验收通过；若产品坚持固定尾零格式，应另作体验要求调整，不应混同计算错误。
2. Debug 签名只适合测试候选，不是上架发布包；本轮按候选 debug APK 验收，不声称生产发布合格。
3. 来源应用未实现已列 BUG-F-004（P2）；如产品明确把该字段延后，需要正式变更需求与界面说明，测试才能调整用例。
4. 本轮未证明淘宝/京东/拼多多/抖音/唯品会线上页面的真实识别率；仅证明了规则夹具与打包真实模型。真实页面/登录/动态布局应在设备恢复后单列并保留限制。

## 6. 下一轮回归入口

- 工程师修复 BUG-F-001..004 后递增候选版本/文件名，更新实现与修复记录，重新给出固定 hash/commit。
- 测试优先重跑独立 FunctionalHarness 的 F-PRICE-006/014、AdversarialProbe 全部负例、原 30 工程师单测与完整 JVM/静态检查，再验证未受影响领域。
- 恢复稳定独立设备后补测阻塞的 UI、历史、持久化、协调器真实服务、权限/OCR；全部适用用例实际 PASS 后再出具最终功能验收意见。本初版结论仅为不通过当前候选，不代表项目终止。

