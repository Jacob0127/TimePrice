# 时价 TIMEPRICE v0.1.5 — R5 真机 ML Kit 标签容错与历史名称原位补全（当前权威版本）

> 当前候选为 v0.1.5。v0.1.4及更早的冻结APK、提交、哈希与文档全部保留不覆盖。

## 交付清单

- 候选 APK：artifacts/TimePrice-v0.1.5-debug.apk
- 版本：versionCode 6 / versionName 0.1.5；包名 com.timeprice.app
- 大小：57,072,430 字节
- SHA-256：9f01850a4c18f10dd3163634a005dd6ab04c8f3ad7a0cea716d679f8783e04e8
- 最终确定源码提交：11132893b940131f9b17edbffc41b996f5b63993
- 本轮仅改商品名标签容错、去抖名称identity、同页历史原位更新、测试/版本/文档；未改D-204/205/206安全、锁屏、遮罩与稳定页单条策略。
- 签名：Android Debug RSA2048，apksigner v2通过，证书SHA-256 a17a5fbcd68fd9495ff1976c90890126d4d41fd9835d0023bd67fd4365327285。
- 冻结v0.1.4：57,072,430字节 / 4ecc8d56b77228507a677cf9a438666e3a5b20f3c58512e659d61ae5e818513a；v0.1.3及更早未覆盖。

## R5 真机问题

v0.1.4真实ML Kit：普通680首次确认 active_product为空、历史row1 product_name为空；干扰页后段才补成静音保温杯并新增row2；低价100页把标签识别成“商品各祢:静音保温杯”，active_product与row3保存了带错别字标签前缀的整串。根因：显式标签正则仅接受精确“商品名称/商品名/品名”，且去抖key仅含价格，空名已提交后可信名到来不能再次提交/更新。

## 修复映射

### 1. ML Kit标签OCR变体容错

- 价格上方/极近同排（既有位置限制）的显式标签扩展为：以“商品”开头、后接0–4个名称混淆字（名/称/各/祢/你）并带冒号，或“品名”带冒号。
- “商品各祢:静音保温杯”“商品各称：静音保温杯”“商品称:静音保温杯”等直接取冒号后的值并清理前导冒号/空格/间隔点，输出干净“静音保温杯”；拆块标签Only模式同步支持这些变体，继续同行右侧/下一行重建。
- 噪声过滤补充“商品+短非标签前缀+冒号”形态，非名称标签（如“商品推荐:…”）不会作为商品名；正常商品名与下方控件排除规则保持。

### 2. 同价空名→可信名补全

- PriceDebouncer.keyOf在PRICE结果中纳入规范化productName：无名key保持兼容的price:680，有名为price:680|name:静音保温杯。可信名称须连续两次观察相同才提交；无名与有名交替会重置pending。
- 已确认可信名后，后续单次/连续OCR漏读名称不会降级：PriceDebouncer检测到已提交同名key时忽略blank-name结果，active_product不会被清空。
- HistoryWriteGate新增decide(pageRevision, priceKey, productName) -> IGNORE/INSERT/UPDATE_NAME。首次空名可INSERT一行；同页同价后续非空可信名返回UPDATE_NAME；重复同名或后续空名IGNORE；同页确认价格变化或真实页面代际变化仍INSERT新行。
- Service维护当前历史行ID。INSERT时记录repository.addHistory返回id；UPDATE_NAME调用HistoryDatabase/AppRepository.updateHistoryProductName原位更新该行product_name并刷新历史StateFlow，不新增第二条。无行ID/用户已删除行时不伪造重复记录。已有非空名称也可被后续连续确认的可信名称原位纠正，仍不增行。
- 首次名称为空但后段补全时：active_product更新为静音保温杯，当前历史行原空名被更新为静音保温杯，行数保持一页一条；D-206持续稳定不重复保持。

## R5 回归与验证

- 新增/增强测试：PriceParserRegressionR4ProductNameTest共10项（原7 + 混淆标签内联/拆块/非标签商品前缀3）；PriceDebouncerTest 5项（新增两次可信名补全且不降级）；HistoryWriteGateTest 7项（新增空名原位更新、价格/页面变化仍新增、名称原位纠正不重复）。最终clean A构建 JUnit 81项 / 0失败 / 0跳过，原74项保留。证据 R5_JUNIT_SUMMARY.txt。
- 最终clean A类复跑独立QA探针（源只读）：R5ProductNameProbe pass=5 fail=0；R4StateProbe pass=16 fail=0；R3FixtureProbe pass=8 fail=0；RegressionProbeR2 pass=80 fail=0；FunctionalHarness pass=44 fail=0；AdversarialProbe无FAIL。证据 R5_PRODUCT_NAME_PROBE_OUTPUT.txt、R5_STATE_PROBE_OUTPUT.txt、R5_FIXTURE_PROBE_OUTPUT.txt、R5_REGRESSION_PROBE_OUTPUT.txt、R5_FUNCTIONAL_HARNESS_OUTPUT.txt、R5_ADVERSARIAL_OUTPUT.txt。
- 提交1113289的git archive导出到两份不同路径全新副本A/B，固定JDK21/SDK36.1/Gradle9.4.1/同一debug keystore，离线无守护进程clean构建；A 1m08s、B 1m，各44任务，均57072430字节 / 9f01850a4c18f10dd3163634a005dd6ab04c8f3ad7a0cea716d679f8783e04e8。交付APK直接复制A。证据 R5_CLEAN_BUILD_A/B.log、R5_REPRODUCIBILITY.txt、R5_APK_HASH/VERIFY/BADGING。历史日志原编号见 docs/HISTORY_ATTRIBUTION_MAP.md。
- apksigner v2通过；aapt2确认versionCode6/0.1.5；权限未新增，无INTERNET。

## R5 验证边界

- 工程师证据为JVM/独立探针/静态/双clean构建；真实ML Kit最终输出仍是验收依据。真实设备需在固定v0.1.5确认普通/干扰/低价页首次空名后是否在合理时间补全、历史是否原位更新为干净静音保温杯且行数不增。
- 若真实ML Kit一直无法识别可信名称，允许最终为空并显示“识别到的商品”，但不得保存任何标签/控件/场景前缀；不能将RapidOCR或JUnit结果冒充真机通过。
- 本轮不改D-204/205/206安全/锁屏/历史稳定页门控；独立设备仍需确认这些v0.1.3/R4通过项未回退。

---

# （历史交付）时价 TIMEPRICE v0.1.4 — R4 真机 ML Kit 商品名提取修复

> 当前候选为 v0.1.4。v0.1.3、v0.1.2、v0.1.1、v0.1.0 的冻结 APK、提交、哈希与文档全部保留不覆盖。

## 交付清单

- 候选 APK：artifacts/TimePrice-v0.1.4-debug.apk
- 版本：versionCode 5 / versionName 0.1.4；包名 com.timeprice.app
- 大小：57,072,430 字节
- SHA-256：4ecc8d56b77228507a677cf9a438666e3a5b20f3c58512e659d61ae5e818513a
- 最终确定源码提交：5182445d7fa7eb6dba424805139d89113d671bea
- 本轮仅修改商品名提取、新增R4回归测试与版本/文档；相对v0.1.3源码3bb79df，D-204/205/206与所有安全、锁屏、历史门控代码未改。
- 签名：Android Debug RSA2048，apksigner v2通过，证书SHA-256 a17a5fbcd68fd9495ff1976c90890126d4d41fd9835d0023bd67fd4365327285。
- 冻结v0.1.3：57,072,430字节 / d5761619a6bcc5a18845f0be5a4d106c4ada5a0ec814d01102eb8c044082465b；v0.1.2及更早哈希见R4_APK_HASH.txt，全部未覆盖。

## R4 真机问题与根因

R4真实设备（v0.1.3）历史出现 (11,'混合千扰',680,598)、(12,'低价高品',100,88)，active_product='低价高品'，而夹具页面实际商品名为“静音保温杯”。RapidOCR JSON探针此前通过，但真实ML Kit的分块/误读不同；旧findProductName以最近通用文本为主，允许扫描价格下方，并且只匹配同块显式“标签+值”，因此价格下方被误读的按钮/控件文字可能入选。

## 修复映射（BUG-D-203 / BUG-F-009）

1. 位置限制为主：
   - 新增isNamePositionAllowed：候选必须明显位于价格上方（candidate.centerY ≤ price.centerY − max(24,height×0.04)），或极近同排（|centerY差| ≤ max(16,height×0.025)）。
   - 所有价格下方候选（包括显式标签、通用标题、按钮、场景说明、推荐）均不具资格；真实v0.1.3误读位置约y547对price379会被直接排除，不依赖枚举误读词。
   - 仍保留合理纵搜半径maxOf(160,height×0.16,width×0.18)与横向邻接max(120,width×0.22)，保留横屏1280×800真实41/45关联。
2. 显式名称优先并支持跨块重建：
   - 同块“商品名称：静音保温杯/商品名：/品名：”优先，值清洗前导冒号、间隔点、破折号与空格。
   - 标签块规范化后仅为“商品名称/商品名/品名”（可带冒号、可无值）时，取同一行右侧最近可信块，或下一紧邻行的值；要求相邻、合理横向距离、值为可信文本且下一行值仍位于价格上方。
   - 优先级：同块显式 > 跨块显式 > 通用标题；显式标签自身也必须满足价格上方/极近同排。若ML Kit把标签和值拆成“商品名称”“静音保温杯”，组合返回“静音保温杯”。
   - 无法可靠取得名称时返回null，历史显示泛化“识别到的商品”；不再保存下方控件或场景文字。
3. 辅助过滤：
   - noiseName补充v0.1.3真实误读“低价高品”“混合千扰”及场景前缀模式“场景…·/•”，但位置规则是主保护；正常商品名不因普通场景词被广泛过滤。
   - 控件/按钮/时长/货币/价格标签等原有过滤保留。

## R4 回归与验证

- 新增PriceParserRegressionR4ProductNameTest 7项：显式标签与值同行拆块、下一行拆块、前导冒号/空格清洗、价格下方“低价高品/混合千扰”被忽略、上方显式名称优先于下方误读、价格下方显式标签无效、极近同排generic标题仍可用。
- 最终clean A构建JUnit：74项 / 0失败 / 0跳过。原67项全部保留且未削弱；新增7项。证据 R4_JUNIT_SUMMARY.txt。
- 用最终clean A编译类复跑独立QA探针（源只读）：R3FixtureProbe pass=8 fail=0（真实RapidOCR 1280×800 41/45仍PRICE680+静音保温杯，48 UNCERTAIN，会员价168显式名通过）；RegressionProbeR2 pass=80 fail=0；FunctionalHarness pass=44 fail=0；AdversarialProbe无FAIL。证据 R4_FIXTURE_PROBE_OUTPUT.txt、R4_REGRESSION_PROBE_OUTPUT.txt、R4_FUNCTIONAL_HARNESS_OUTPUT.txt、R4_ADVERSARIAL_OUTPUT.txt。
- 从提交5182445的git archive导出到两份不同路径全新副本A/B，固定JDK21/SDK36.1/Gradle9.4.1/同一debug keystore，离线无守护进程clean构建；A 1m20s、B 1m04s，各44任务，均57072430字节 / 4ecc8d56b77228507a677cf9a438666e3a5b20f3c58512e659d61ae5e818513a。交付APK直接复制A。证据 R4_CLEAN_BUILD_A/B.log、R4_REPRODUCIBILITY.txt、R4_APK_HASH/VERIFY/BADGING。
- apksigner v2通过；aapt2确认versionCode5/0.1.4；权限无新增，仍无INTERNET/ACCESS_NETWORK_STATE。

## R4 验证边界

- 工程师证据为JVM/独立RapidOCR探针/静态/两次clean构建；真实ML Kit最终输出仍是验收依据，不能把RapidOCR 8/8当成真机ML Kit通过。
- v0.1.4目标是真实设备普通/干扰/低价页的prefs active_product与历史product_name为“静音保温杯”，或当ML Kit名称无法可靠读取时为null而非按钮/场景文字。最终需独立设备在固定v0.1.4上验证。
- R4只改商品名提取，不重写D-204受保护帧停止、D-205锁屏/灭屏隐藏、D-206遮罩/历史门控或D-201/202自身/会员价逻辑；这些v0.1.3真机已通过项应保持，并在R4回归中确认未回退。

---

# （历史交付）时价 TIMEPRICE v0.1.3 — R3 隐私、受保护帧、横屏商品名与历史去重交付

> 当前候选为 v0.1.3。v0.1.2、v0.1.1、v0.1.0 的冻结 APK、提交、哈希和文档历史全部保留不覆盖。

## 交付清单

- 候选 APK：artifacts/TimePrice-v0.1.3-debug.apk
- 版本：versionCode 4 / versionName 0.1.3；包名 com.timeprice.app
- 大小：57,072,430 字节
- SHA-256：d5761619a6bcc5a18845f0be5a4d106c4ada5a0ec814d01102eb8c044082465b
- 最终确定源码提交：3bb79df2c76eb76afea38a0d4414699f0f1e044d（前序4520698为D-204/205/F-009，3bb79df补全D-206；最终构建只用3bb79df的git archive）。
- 签名：Android Debug RSA 2048，apksigner v2通过，证书SHA-256 a17a5fbcd68fd9495ff1976c90890126d4d41fd9835d0023bd67fd4365327285。
- 冻结v0.1.2：57,055,987字节 / 1ed08305db7e376a6da4b8f292118c2dcae7eb633a50be687cd6e6b37cc7a0ac；v0.1.1：57,167,227 / 4f8f5ede…b768b；v0.1.0：57,023,187 / 3cd63e0c…a05c。全部未覆盖。

## R3 修复映射

### BUG-D-204（P1）FLAG_SECURE/近全黑受保护页面未停止

- 新增 recognition/ProtectedFrameDetector.kt：对已授权投影帧（先遮掉自身卡片与顶部状态栏）采样48×72亮度，计算均值、方差、最大亮度、明亮像素比例、邻接边缘比例。
- 可疑近全黑条件：meanLuma≤6.0、brightFraction≤0.02、edgeFraction≤0.03。允许稀疏状态栏图标；正常浅色空白页mean≈248不触发，正常深色UI有足够均值/文本边缘不触发。
- 单次可疑不停止：服务清旧价并显示“画面信息不足，正在确认页面是否可识别”，跳过OCR；信息恢复则连续计数清零。必须连续3次采样可疑才确认，默认约4.5秒，避免暗色过渡帧误判。
- 第3次确认：capturePaused=true，清lastPrice/activePrice/activeProduct/activeWorkMinutes，重置detector/debouncer/protected计数，调用releaseCapture(stopProjection=true)释放MediaProjection/VirtualDisplay/ImageReader并注销回调，不再OCR/提交/写历史。状态ERROR、foregroundAlive=true；保留前台警示服务与通知但无投影。
- 卡片显示“当前页面不允许截屏，已停止识别 / 检测到受保护画面，未读取任何内容 / 请切换到正常购物页面后重新开启”；通知标题“时价已停止识别”、正文原因、仅停止动作。正常页面切换不会自动恢复；用户回应用显式点“重新开启识别”并重新走系统同意才创建新会话。通知/服务页停止可完全释放警示服务。
- 不对FLAG_SECURE做绕过或读取尝试。真实QA截图65/66遮罩卡片后检测统计：mean=0.9690、variance=66.96、max=246、brightFraction=0.00318、edgeFraction=0.00383；第1/2次shouldStop=false，第3次true。证据 R3_SECURE_SCREENSHOT_ANALYSIS.txt、ProtectedFrameDetectorTest。

### BUG-D-205（P1）锁屏/灭屏仍显示卡片并运行识别

- 服务动态注册ACTION_SCREEN_OFF/ACTION_SCREEN_ON/ACTION_USER_PRESENT，使用ContextCompat.RECEIVER_NOT_EXPORTED，onDestroy注销。
- 新增纯状态LockStateTracker：SCREEN_OFF立即interactive=false,locked=true；SCREEN_ON只恢复interactive，仍保守保持locked直到USER_PRESENT或系统探针；updateFromSystem用于PowerManager.isInteractive与KeyguardManager.isDeviceLocked/isKeyguardLocked。帧循环每250ms防御性查询；暂停/恢复/隐藏/显示等动作也先核对锁屏，不能借通知动作绕过。
- 锁屏/灭屏立即：deviceLockedBlocked=true，清lastPrice/active数据、重置变化/去抖/受保护帧计数，overlay.detach完全移出锁屏，保存先前状态/消息/卡片是否可见；不处理OCR、不复制识别、不写历史。前台服务和MediaProjection可保留但帧循环只close帧并定期探针；若系统onStop则走既有释放。
- 运行中锁屏：状态暂置PAUSED，通知标题“时价已暂停 · 屏幕已锁定”，正文“屏幕已锁定 · 识别已暂停，悬浮卡片已隐藏”，仅停止动作。解锁且会话仍有效：自动恢复RUNNING、重置去抖并重新确认，卡片回原位置（WindowManager params位置保留），不沿用旧价；若自身应用前台仍进入自身屏蔽，若原先隐藏则保持隐藏。
- 手动暂停前锁屏：解锁后仍PAUSED并显示暂停卡，不自动扫描。受保护ERROR前锁屏：解锁后仍ERROR警示，不自动重启投影。锁屏期间用户停止：正常释放服务/卡片/通知。
- 纯状态回归：LockStateTrackerTest 2项，覆盖灭屏、仅亮屏、用户呈现、系统探针；服务路径由编译/静态与待独立设备回归确认。

### BUG-D-206（P2）稳定页面历史每约18秒重复新增

- 根因1：v0.1.2在Luma指纹之后才遮罩悬浮卡，卡片“识别中→结果”改变采样图触发页面变化循环。R3将遮罩提前到指纹与受保护检测之前；maskOverlay同时黑掉顶部4.5%状态栏区域（时间、电量、通知图标不属于商品），避免状态栏分钟变化重置检测；OCR也不再读取该条带。
- 根因2：旧去重只比较15秒，小于约18秒重确认周期。删除时间窗；新增domain/history/HistoryWriteGate.kt，以(pageRevision, 确认价格+商品名identity)门控：同一页面代际且同键无限期只记一次；确认价格或商品名改变时允许新记录。
- LumaChangeDetector新增observeDetailed：返回meanDifference/changedFraction；小范围单点/数字变化仍是CHANGED用于重新确认，但majorPageChange需mean≥3.0或changedFraction≥0.18。只有大范围布局变化才推进pageRevision，因此不同商品同价/无商品名可在真实换页后各记一次，稳定页面的局部动画不刷历史。
- 离开时价自身回到外部页面、手动暂停后显式继续视为新确认会话并推进代际；自动锁屏解锁不推进，同页不重复。授权/撤销UsageStats只改变后续记录source，不会单独解除历史门控。
- 纯回归：HistoryWriteGateTest 4项（无限重复抑制、同页价格/商品变化、真实新页同价空名称、reset新会话）；LumaChangeDetectorTest新增2项major/minor分类。真实静止页DB增长需设备回归，工程师不冒充已实测。

### BUG-F-009（P2）横屏1280×800显式商品名漏关联

- findProductName纵向半径由max(160,height*.16)改为maxOf(160,height*.16,width*.18)：竖屏1080×2400仍384px，横屏1280×800为230px，覆盖真实约212px间距。
- 增加横向邻接约束max(120,width*.22)，避免跨列误抓；继续显式“商品名称/商品名/品名”优先、标签/UI/时长/货币噪声过滤与无障碍合理头部区域。
- 真实QA R3探针8/8：1280×800的41/45 PRICE680且productName静音保温杯，48 UNCERTAIN；会员专享价168带显式名称返回168+静音保温杯；原价+到手价规则保持。证据 R3_FIXTURE_PROBE_OUTPUT.txt。

## R3 验证结果

- 最终clean A/B：各67项JUnit、0失败、0跳过。分解：SettingsValidator5、WorkTimeCalculator7、HistoryWriteGate4、PriceDebouncer4、PriceParserRegressionR1 7、PriceParserRegressionR2 16、PriceParser11、LockStateTracker2、LumaChangeDetector5、OwnAppVisibility1、ProtectedFrameDetector5。证据 R3_JUNIT_SUMMARY.txt。
- 用最终clean A编译类复跑独立QA源（未改QA文件）：R3FixtureProbe pass=8 fail=0；RegressionProbeR2 pass=80 fail=0；FunctionalHarness pass=44 fail=0；AdversarialProbe无FAIL。证据 R3_FIXTURE_PROBE_OUTPUT.txt、R3_REGRESSION_PROBE_OUTPUT.txt、R3_FUNCTIONAL_HARNESS_OUTPUT.txt、R3_ADVERSARIAL_OUTPUT.txt。
- 真实QA受保护截图检测证据 R3_SECURE_SCREENSHOT_ANALYSIS.txt；合成阈值/反例见 ProtectedFrameDetectorTest。
- 两次隔离clean：提交3bb79df的git archive导出到两个不同路径；固定JDK21/SDK36.1/Gradle9.4.1/同一debug keystore，离线无守护进程。A成功1m10s、B成功1m13s，各44任务；均57072430字节 / d5761619a6bcc5a18845f0be5a4d106c4ada5a0ec814d01102eb8c044082465b。交付APK直接复制A。证据 R3_CLEAN_BUILD_A/B.log、R3_REPRODUCIBILITY.txt、R3_APK_HASH/VERIFY/BADGING。
- apksigner v2验证通过；versionCode4/0.1.3；权限仍为悬浮窗、前台服务、媒体投影前台服务、通知、使用情况访问与AndroidX内部权限，无INTERNET/ACCESS_NETWORK_STATE。

## R3 验证边界与新增风险

- 按分工工程师完成JUnit/独立夹具/真实截图检测/静态/两次clean构建，未在最终v0.1.3上做手动真机长测。D-204/205的锁屏广播、MediaProjection停止/释放、卡片detach与重连、ERROR警示卡及D-206实际历史行数需独立设备测试回归；不能以单元测试代替真机PASS。
- ProtectedFrameDetector阈值针对“遮罩后近全黑低信息量”；正常深色/浅色页有单测反例，但极端纯黑无内容普通页面可能与受保护页不可区分，设计选择连续3次后保守停止并提示，避免绕过或误报价格。
- 不同OEM对动态非导出系统广播、KeyguardManager行为、锁屏时MediaProjection是否自动onStop可能有差异；帧循环250ms系统探针是广播的防御补充，系统onStop仍优先释放。
- 历史去重major阈值对极大面积动画/整屏轮播可能视为换页；这是保守的页面代际策略。真实页面应实测不同商品同价、返回列表、状态栏分钟变化、手动暂停/锁屏解锁等路径。
- v0.1.2真实设备确认的自身前台屏蔽、会员价UNCERTAIN、来源授权/撤销/历史增删继续保留；R3修改只针对上述新缺陷，未删除既有断言。

---

# （历史交付）时价 TIMEPRICE v0.1.2 — R2 修复、自身屏蔽与可复现构建交付

> 当前候选为 v0.1.2。v0.1.1 与 v0.1.0 的 APK、哈希、提交和记录均保留不覆盖；下方 v0.1.1/R1 与 v0.1.0 记录作为历史交付证据。

## v0.1.2 交付清单

- 新候选：artifacts/TimePrice-v0.1.2-debug.apk
- 版本：versionCode 3 / versionName 0.1.2；applicationId 与 namespace：com.timeprice.app
- 大小：57,055,987 字节
- SHA-256：1ed08305db7e376a6da4b8f292118c2dcae7eb633a50be687cd6e6b37cc7a0ac
- 最终确定源码提交：42613522dde7cbb1046667652d7f763a27b6aca6。该提交包含 R2 全部生产修复、15 项 R2 解析回归、OwnAppVisibility 状态测试和 versionCode/Name 升级；最终交付提交只在此基础上加入 APK 与文档/证据，可用 git diff 42613522dde7cbb1046667652d7f763a27b6aca6..HEAD -- app 核对生产源码无变化。
- 构建来源：提交 4261352 的 git archive 全新隔离副本 A 的 clean 构建产物，直接复制，不用工作区增量输出。
- 签名：Android Debug RSA 2048，apksigner v2 验证通过；证书 SHA-256 a17a5fbcd68fd9495ff1976c90890126d4d41fd9835d0023bd67fd4365327285。
- 冻结 v0.1.1：57,167,227 字节，SHA-256 4f8f5ede1a51288b900f0774e1369ed4634da76e400ac5e06dfce3e435eb768b，提交 9c14561；未覆盖、未删除。
- 冻结 v0.1.0：57,023,187 字节，SHA-256 3cd63e0c55cb852a23046a3bf5adad1373926e0d8257ace0bbcc6d5d9ee4a05c，提交 0b05f1e/773fd84；未覆盖、未删除。

## R2 修复映射

### 1. P1 优惠语义词形（优惠了 / 优惠金额 / 减免）

- PriceParser 的负向核心扩展为结构化局部语义：优惠 后可带 了/掉/去了/掉了/金额/额度/力度/幅度/券；优惠券 后可带 金额/面额/额度；因此“优惠了680元”“优惠金额680元”“优惠掉了680元”“优惠券金额680元”等不成为正价。
- 减免 支持“减免680元”“减免了680元”“减免金额680元”“减免额度680元”“减免掉680元”；减 支持 减免/了/掉/少/去 等形态，如“减了680元”“减掉680元”；保留直降/降价/立减/满减/省/返现等规则。
- 负向核心后允许常见连接限定语：约/大约/为/是/低至/仅需/仅售/仅要/仅/只需/只要，如“优惠金额为680元”。
- 合法销售价词不被误判：优惠价、优惠价为、优惠价只需、券后价、券后680元、活动价、到手价（包括“到手价只需680元”）仍识别为当前售价。
- 独立优惠只作用于自己的金额，例如“¥680 优惠了50元”“到手价¥680 优惠金额¥50”“活动价¥699 减免¥50”仍保留主价680/699；“原价¥800 优惠价¥680”选680。

### 2. P1 原价/划线/市场/专柜/吊牌/参考 + 限定语

- 负向标签后的限定语包含 只需、仅售、仅要、只要、仅需、低至、约、大约、为、是、仅 等，只修饰紧邻的负向金额。
- “原价只需680元”“原价只要680元”“原价仅需680元”，以及划线价/市场价/专柜价/吊牌价/参考价/参考价格与限定语的组合均排除，不进入正价候选。
- 限定语只附着于局部前缀：“原价只需800元 到手价680元”“划线价低至900元 活动价¥680”正确保留680；两个独立 OCR block 同样选680。正价词“到手价只需680元”“活动价仅需680元”仍可使用。

### 3. P1 ASCII 逗号标点与非法千分位边界

- 三个金额正则统一使用 RIGHT_BOUNDARY = (?!\d|\.|,\d)：金额后紧跟数字、点、或“逗号后立即跟数字”时拒绝；逗号后跟空白、非数字或行尾时视为标点分隔。
- “到手价¥680, 运费¥12”“活动价¥699, 包邮”“¥680, 优惠券¥50”“¥680,运费¥12”“¥680,”“¥12.34, 运费¥12”“680元, 包邮”均保留前置合法金额。
- 真正畸形分组仍整项拒绝：¥1,23、¥12,34元、¥680,12、¥680,1234、¥1,234,56、¥1,23,456、¥12,34.56、¥1234,567.89 等。
- 合法千分位继续识别：¥1,234、¥12,345、¥123,456、¥1,234.56、¥1,234,567.89、¥680,000、¥1,234.56, 包邮、到手价¥1,234.56, 运费¥12。两个逗号分隔正价“¥680, ¥699”仍返回 UNCERTAIN。

### 4. P1 真实设备：自身首页被 OCR 成商品价格（BUG-D-002 类）

- 新增 recognition/OwnAppVisibility.kt：TimePriceApplication 注册 ActivityLifecycleCallbacks，以 started activity 计数维护自身可见性 StateFlow，不需要任何敏感权限，覆盖首页、设置页、通知返回自身等。
- ScreenCaptureService 是主保护：自身任一 Activity started 时进入 ownForegroundBlocked，立即清空 activePrice/activeProduct/activeWorkMinutes、重置帧变化检测与去抖，不复制/不 OCR 帧，不提交价格、不写历史。前台服务与通知继续运行，通知/服务页显示“时价在前台，已暂停识别；打开购物或测试页面后自动开始”，悬浮卡显示“打开购物或测试页面后开始识别”。
- Activity onStop 切到其他应用时立即解除屏蔽，重置去抖并恢复扫描。手动静音/暂停、隐藏卡片、通知返回、从暂停恢复以及显示卡片分支都重新检查自身前台，避免在自身界面错误恢复 OCR。
- 已授权的 UsageStats 作为补充：SourceAppResolver.foregroundPackageIfAuthorized / isOwnPackageForeground 明确返回自身包名时也进入屏蔽；未授权时立即返回 null，不参与基本保护。自身保护不要求授予使用情况访问，也不要求历史开关开启。
- 新增 OwnAppVisibilityTest 验证重叠 Activity 的 started 计数与重复 stop 不下溢；服务层逻辑由编译、静态路径核对及独立设备回归验证，工程师未在本轮设备上伪称已实测。

### 5. P1 真实夹具商品名被标签污染

- findProductName 不再只取最近的任意行，而是先扫描邻近文本：优先提取“商品名称/商品名/品名：值”，值需为可信文本；否则才使用通用候选。
- 过滤纯价格/促销标签（到手价:、活动价：、会员价：、券后价、预估到手价、价格等）、货币碎片（¥/￥）、短词/UI词（暂停、换工作日等）、工作时常量文本（约9小时52分钟、折算工作日）、夹具/控件/导航噪声、负向语义与价格行。无可信名称时返回空，不再把“到手价:”写入 active_product/历史。
- 真实夹具 OCR 布局测试保留 PRICE 680，并得到 productName=静音保温杯；历史/卡片可使用该真实名称。
- 会员价/会员专享价/VIP价等标签也纳入 positiveLabelOnly，不会成为商品名。

### 6. P1 真实设备：场景 D 活动价199与会员价168并列误选

- priceKeywordRegex 与 positiveLabelOnly 扩展会员/专享当前价标签：会员价、会员专享价、会员优惠价、超级会员价、VIP价、VIP专享价、VIP会员价、SVIP价、SVIP专享价、SVIP会员价、粉丝价、专享价、尊享价、黑卡价；允许其后接只需/仅需/只要/低至等限定语。大小写不敏感。
- 真实场景 D OCR 布局：活动价￥199 与会员价￥168 获得同级交易证据，原价￥299继续被排除。两者分差小于冲突阈值15（即使一个获得附近商品名加分也不足15），最终返回 UNCERTAIN/price=null，不提交、不换算、不显示错误工时、不写历史；卡片走“暂未识别到价格”。
- 单独明确的会员价168可作为当前售价；保留“原价¥800 到手价¥680”选择680、“活动价¥699 包邮/活动价¥699, 包邮”单候选699。

## R2 回归与证据

- PriceParserRegressionR2Test 共15项：原9项（词形/原价限定语/逗号/分组/冲突）+商品名3项（真实夹具、标签过滤、显式名称优先）+会员价竞争3项（真实场景D、会员价合法候选、同权冲突与原价不竞争）。原 R1 7项及原30项断言全部保留，无删除或削弱。
- OwnAppVisibilityTest 1项。最终 JUnit：53项 / 0失败 / 0跳过，详见 R2_JUNIT_SUMMARY.txt。
- 用最终 clean A 编译的领域类复跑独立 QA 夹具（源文件只读，不改 docs/qa）：RegressionProbeR2 pass=80 fail=0；FunctionalHarness pass=44 fail=0；AdversarialProbe无 FAIL。详见 R2_REGRESSION_PROBE_OUTPUT.txt、R2_FUNCTIONAL_HARNESS_OUTPUT.txt、R2_ADVERSARIAL_OUTPUT.txt。

## 可追溯性与可复现构建结论

v0.1.1 交付包为工作区多轮增量输出（57,167,227字节 / 4f8f5ede…）；QA 从9c14561全新隔离源码 clean 重建为57,039,603字节 / 4f5a4364…。541个ZIP条目相同，仅classes5.dex、classes10.dex不同；QA baksmali方法清单长度一致，类/方法集合相同，差异集中在DEX字节编码/调试元数据，不是源码能力、资源、OCR模型或签名。

R2 控制实验：早期阶段提交1d63f6c在两个不同绝对路径clean构建已得到相同哈希（57,039,603 / f244ae9a…），证明固定环境下绝对路径不是原因。加入自身屏蔽、商品名与会员价最终修复后，最终提交4261352再次从git archive导出到两个全新不同路径A/B，固定JDK21、SDK36.1/build-tools36.1.0、Gradle wrapper9.4.1与同一debug keystore，离线无守护进程clean构建；两次各执行44任务，均成功，产物均57,055,987字节、SHA-256均1ed08305…a0ac。v0.1.2交付包直接来自最终clean A，未重打包或修改DEX/ZIP。

固定命令：

    git archive --format=zip --output source.zip 42613522dde7cbb1046667652d7f763a27b6aca6
    # 解压到全新空目录；JAVA_HOME=D:\jdk\jdk21；ANDROID_HOME=ANDROID_SDK_ROOT=D:\SDK
    .\gradlew.bat :app:testDebugUnitTest :app:assembleDebug --offline --no-daemon --console=plain
    Get-FileHash app\build\outputs\apk\debug\app-debug.apk -Algorithm SHA256

最终 clean 记录：R2_REPRODUCIBILITY.txt、R2_CLEAN_BUILD_A.log（58s）、R2_CLEAN_BUILD_B.log（1m）、R2_APK_HASH.txt、R2_APK_VERIFY.txt、R2_APK_BADGING.txt。可复现边界：同工具链、依赖缓存、debug keystore；跨机器或重新生成 debug key 会改变签名块，不保证同一SHA。

## v0.1.2 验证边界

- 工程师本轮以单元、独立夹具、静态与实际两次 clean 构建为主；未新增手动真机长测。自身前台屏蔽、会员价冲突与商品名在真实设备上的最终回归由独立设备测试确认；本轮产出应视为待 QA 回归的固定候选，不能将工程师领域证据写成真机 PASS。
- R1 的来源应用与首次说明代码随源码保留，v0.1.2 未重做其真机回归；README 所列真实购物应用识别边界、debug签名与系统限制保持不变。

---

# （历史交付）时价 TIMEPRICE v0.1.1 — R1 修复交付

> 本节及同目录 R1 证据为当前交付依据。其后的 v0.1.0 记录保留作工程历史；其中“来源应用暂记当前屏幕”“首次开启直接跳授权页”等旧状态已被 v0.1.1 取代。旧候选 APK、旧提交始终保留，不覆盖。

## 交付清单（v0.1.1 R1）

- 新候选：`artifacts/TimePrice-v0.1.1-debug.apk`
- 版本：versionCode 2 / versionName 0.1.1，applicationId 与 namespace 均为 `com.timeprice.app`
- 大小：57,167,227 字节
- SHA-256：`4f8f5ede1a51288b900f0774e1369ed4634da76e400ac5e06dfce3e435eb768b`
- 签名：Android Debug RSA 2048，apksigner v2 验证通过，证书 SHA-256 与 v0.1.0 相同。
- 冻结旧候选：`artifacts/TimePrice-v0.1.0-debug.apk`，大小 57,023,187 字节，SHA-256 `3cd63e0c55cb852a23046a3bf5adad1373926e0d8257ace0bbcc6d5d9ee4a05c`；候选源码提交 `0b05f1e74160eb952b171518207d5c7268fa0743`，后续文档提交 `773fd845d50fbcf34d0f3bd6e2d496bf2df16c19`。
- 独立 QA 的文件、测试报告与证据均未由工程师修改或删除；工程师仅在自有的 docs/engineering/ 下补充回归输出。

## R1 缺陷修复映射

### BUG-F-001（P1）同块主价被独立负向文案或金额误杀

重写 `domain/parser/PriceParser.kt` 的候选提取与上下文判断：

- 不再把整块文本的负向词用于抹掉块内所有金额。先为每个金额记录独立数字区间、完整匹配前缀/后缀和属性，再由候选各自的局部上下文评分。
- 负向语义只在负向标签/符号紧贴该金额前缀时归属该金额；例如运费后的 ¥12、优惠券后的 ¥50 属于各自金额，不会把前面的 ¥680 或“到手价¥680”标记为负向。
- 同行后续的“已售1000+”“领券”“满300减50”“包邮”是独立尾随文字，不再污染先前合法主价。
- “原价¥800 到手价¥680 运费¥12 优惠券¥50”只保留到手价 680；独立 block 的“原价/运费”邻接规则继续保留。
- 回归断言：¥680 运费¥12 优惠券¥50、到手价¥680 运费¥12、¥680 已售1000+、¥680 优惠券¥50、¥680 领券、¥680 满300减50、包邮及无空格变体均返回 PRICE 680。

### BUG-F-002（P1）负号或优惠语义被当作正售价

- 对每个数字前的紧邻前缀做局部判断：保留原价/划线价/参考价、运费/邮费、优惠券/优惠、满减/满/减、立减/直降、省/返现、月供/每期/定金、销量/评价/编号等语义。
- 负号（含全角、Unicode 减号与常见破折号）或加号紧邻金额/货币符号时，整个金额拒绝，不进入候选、评分、确认或历史。
- 仅靠货币符号或“元”不能绕过负向语义：-¥50、-￥50、优惠 -¥50、-680元、省680元、优惠680元、立返/返现、满300元减50元均返回 NO_PRICE；独立 ¥680、到手价、活动价、券后价保持正价。
- 回归用例另涵盖“¥680 立减 -¥50”：前一个明确售价仍保留 680，后面的负号优惠不会误当售价，也不会抹掉前价。

### BUG-F-003（P2）非法小数/千分位被前缀截断

- 金额正则改为严格完整 token：最多两位小数；千分位只能是 1–3 位首位加若干“逗号+恰好三位”；数字后使用否定前瞻拒绝紧邻数字、点或逗号，元后缀前同样约束。
- 无法合法消费的 token 不再回退到更短前缀；¥12.345、¥12.999、¥1,23、¥680.000、到手价¥12.345、12.345元、¥1,23.45、¥12,3456 等全部不被转为正价。
- 合法边界继续接受：¥12.34、¥12.99、¥1,234、¥680.00、¥1,234.56、￥ 680 元、券后价¥199.90。
- 对混合行“非法金额 + 运费/优惠券/领券”也断言不产生正价；零金额仍被拒绝。

### BUG-F-004（P2）历史来源应用为占位

- 新增 `recognition/SourceAppResolver.kt`，使用标准 Android UsageStatsManager 与本包 AppOps 授权，不依赖私有接口。
- 仅当用户已开启识别记录、一个价格已连续确认并准备写入历史时，才在 IO 协程查询来源：先查最近 10 分钟 UsageEvents 的最后 ACTIVITY_RESUMED（API26–28 用 MOVE_TO_FOREGROUND），若该 ROM 无事件再回退到 24 小时聚合的 lastTimeUsed 最新项。
- 包名经 PackageManager 转应用标签；当前包可见性限制或未安装导致无法解析时回退到真实包名，不编造应用名。来源记录最大 60 字符；应用实现不采集其他使用统计、不使用网络上传。
- 未授予使用情况访问、AppOps 非 MODE_ALLOWED、查询异常或无可用结果时，统一保存明确文案“来源未授权”。历史模型缺省值也已是“来源未授权”。
- 数据库升级至 v2；v1 时所有旧记录来源都是不可恢复的占位值，升级时全部标为“来源未记录（旧版）”，不会冒充真实应用，也不会继续写入旧文案。
- Manifest 新增 PACKAGE_USAGE_STATS（特殊访问，不保证自动授予，也不通过运行时权限弹窗申请）；设置页和识别服务页均解释“仅历史写入读取前台应用名、不是截屏前提”，并新增跳转系统标准 ACTION_USAGE_ACCESS_SETTINGS 的入口（testTag：settings_usage_access、service_usage_access）。
- 未授权不影响手动试算、自动识别和价格换算；历史页明确提示新记录来源会显示“来源未授权”。
- 测试方法见同目录 `QA_SOURCE_APP_TEST_GUIDE.md`（adb appops 授予/撤销仅用于测试设备）。

### BUG-D-001（P1，本轮 R1 追加）首次启用前缺少应用内说明

- 新增 `AppPreferences.permissionDisclosureAccepted`（默认 false，本地保存），首次点击首页或服务页的“开启自动识别”只显示应用内 AlertDialog，不改识别状态、不置“等待授权”、不启动服务、不打开系统权限页。
- 说明标题“开启自动识别前，请先了解”，明确列出：悬浮窗用于显示可拖动工时卡片；屏幕捕获只在系统随后同意后用于本机 OCR，不保存/不上传，不读取购物账号；通知用于暂停/停止；拒绝任何权限仍可设置工资、排班和手动试算。
- “暂不开启”/返回键/点外部只关闭说明框，偏好保持未确认，不改 autoRecognition、不置 WAITING、不进入任何系统授权页；下一次点击仍会再次看到说明。
- “了解，继续”（testTag disclosure_continue）才记录已说明，然后才走原悬浮窗→通知→系统 MediaProjection 同意流程。确认后再次点击启用不会重复弹出本应用说明框；系统每次会话所需的授权弹窗仍由 Android 平台决定。
- 弹窗与控件 testTag：permission_disclosure_dialog、disclosure_cancel、disclosure_continue。未完成首次引导时无法启用识别，也不会出现该框。

## 测试、静态证据与最终构建

最终命令（JDK 21、Android SDK D:\SDK、Gradle 9.4.1、AGP 9.2.0）：

    gradle.bat :app:testDebugUnitTest :app:assembleDebug --console=plain
    apksigner.bat verify --verbose --print-certs artifacts\TimePrice-v0.1.1-debug.apk
    aapt2.exe dump permissions artifacts\TimePrice-v0.1.1-debug.apk
    aapt2.exe dump badging artifacts\TimePrice-v0.1.1-debug.apk

最终结果：BUILD SUCCESSFUL；37 项 JUnit / 0 失败 / 0 跳过。原 30 项断言全部保留且未删减：WorkTimeCalculator 7、SettingsValidator 5、PriceParser 11、PriceDebouncer 4、Luma 3；新增 PriceParserRegressionR1Test 7，覆盖每条 R1 正常、负向、非法 token、混合候选与边界回归。证据：R1_JUNIT_SUMMARY.txt。

此外，将独立 QA 原有 FunctionalHarness.java、AdversarialProbe.java 原样编译到临时目录并直接链接本轮新编译类（未改 QA 源/证据）：

- FunctionalHarness：pass=44，fail=0；原失败 F-PRICE-006、F-PRICE-014 均 PASS，包括 1000 block 性能/确定性回归。证据：R1_DOMAIN_HARNESS_OUTPUT.txt。
- AdversarialProbe：所有 valid-price-with-negative-suffix 返回主价 680；所有 discount-not-price 与 numeric-token-boundary 均 NO_PRICE/null；重复价与裁剪高候选仍 UNCERTAIN。证据：R1_ADVERSARIAL_OUTPUT.txt。

APK 证据：R1_APK_VERIFY.txt、R1_APK_BADGING.txt。最终包声明权限仅 SYSTEM_ALERT_WINDOW、FOREGROUND_SERVICE、FOREGROUND_SERVICE_MEDIA_PROJECTION、POST_NOTIFICATIONS、PACKAGE_USAGE_STATS 与 AndroidX 内部动态接收器权限；没有 INTERNET、ACCESS_NETWORK_STATE、无障碍、存储或录音。versionCode=2，versionName=0.1.1，minSdk26，targetSdk36。生产源码已不再出现旧历史占位；sourceApp 赋值只来自 SourceAppResolver（另可读取数据库已有来源）。

## 本轮未验证项与限制

- 按项目经理 R1 指示，本轮暂停手动真机长测；v0.1.1 未在设备上安装运行。编译、37 项 JVM、独立领域夹具、签名、权限/版本静态检查已完成；v0.1.1 的 UI 交互、实际 UsageStats 授权/撤销、真实来源标签、Database upgrade、首次说明框取消与继续需由独立测试/项目经理在合适设备回归，不能写成真机 PASS。
- SourceAppResolver 对当前前台的定义基于 Android 标准活跃/resumed 事件及聚合回退；多窗口/分屏并行前台、厂商 ROM 不发事件、未知包标签时可能只能返回真实包名或明确的“来源未授权”。不保证所有 OEM 相同。
- 使用情况访问是特殊 AppOps 权限，用户需到系统“使用情况访问”授权；测试用 appops 命令仅辅助验证，应用自身没有自动授权或绕过的代码。
- 真实购物应用 OCR 准确率和旧版已列硬件/系统限制未由本轮改变；README 中的自动识别能力边界仍适用。v0.1.1 仍是 debug 签名测试候选，不是商店发布包。
- 补丁源码提交/哈希将在本轮 git 提交后由项目经理通知与远端记录关联；本文件中的 APK 哈希是最终固定包，不是早先被替换的中间构建。

---


# （历史存档）时价 TIMEPRICE v0.1.0 工程实现与自测记录

## 交付物

- 可安装包：`artifacts/TimePrice-v0.1.0-debug.apk`
- 候选源码/交付提交：`0b05f1e74160eb952b171518207d5c7268fa0743`（APK 由该提交对应的源码工作树构建；后续仅补充交付文档不会改变二进制，可用 `git diff 0b05f1e74160eb952b171518207d5c7268fa0743..HEAD -- app build.gradle.kts settings.gradle.kts gradle.properties` 核对）
- 版本：versionName 0.1.0 / versionCode 1；applicationId 与 namespace 均为 `com.timeprice.app`
- APK 大小：57,023,187 字节
- APK SHA-256：`3cd63e0c55cb852a23046a3bf5adad1373926e0d8257ace0bbcc6d5d9ee4a05c`
- 签名：Android Debug RSA 2048；apksigner 验证 APK Signature Scheme v2 通过
- 签名证书 SHA-256：`a17a5fbcd68fd9495ff1976c90890126f4d41fd9835d0023bd67fd4365327285`
- 此包是供独立测试使用的 debug 候选包，不是应用商店发布签名包。

## 已实现范围

### 领域与本地数据

- `domain/calculator/WorkTimeCalculator.kt`：以 BigDecimal（DECIMAL128）计算，规则先算时薪再算所需分钟与折算工作日：
  - 月薪模式：`时薪 = 月收入 ÷（每月工作天数 × 每日工时）`
  - 时薪模式：直接采用输入的时薪；每日工时和月工作天数用于折算工作日。
  - 月工时：`每月工作天数 × 每日工时`。
  - 分钟四舍五入到整数；不足 1 分钟显示“不足 1 分钟”；少于 60 分钟只显示分钟；达到 60 分钟显示小时和分钟（整数小时省略“0 分钟”）；超过 24 小时仍显示小时/分钟并在界面标注折算工作日。
  - 工作日保留两位小数（HALF_UP），正数但不足 0.01 时显示“不足 0.01 个工作日”。
- `SettingsValidator.kt`：首次所有必填项、数字有效性、零/负数、工时上限 24、小数工时、0<月工作天数≤31、月薪模式需月收入、时薪模式需时薪。制度在两种模式都选；币种固定 CNY。
- 制度预设：双休 21.75 天、单休 26 天、大小周 23.83 天、上四休三 17.33 天、自定义不自动覆盖。选择预设只填入建议值，之后可单独改成任意合法天数；保存保留最终天数和所选制度。
- `data/AppRepository.kt`：SharedPreferences 同步保存设置、偏好、识别状态及可选历史；不存储屏幕画面。切换设置后 StateFlow 立即传播，服务中下一次换算与已显示价格立即重算。
- `HistoryDatabase.kt`：本地 SQLite 表 `recognition_history`，保存商品名、价格、折算分钟、来源标识和时间；仅 historyEnabled 且价格确认后新增；支持逐条删除与全部清空。来源暂时写“当前屏幕”，因为第一版未申请使用情况访问权限去读取前台包名。
- 采用 SharedPreferences + SQLiteOpenHelper 满足本地保存/历史行为，未引入原 PRD 建议的 Room/DataStore 依赖；本构建中的业务状态由 Repository 的 StateFlow 统一提供。

### 价格识别与稳定性

- `domain/parser/PriceParser.kt` 为纯 Kotlin 解析器，输入 OCR 行文本和屏幕坐标：
  - 匹配 ¥、￥、CNY、RMB、数字+元/块，以及价格、到手价、活动价、券后价、秒杀价、直播价、折后价、促销价、现价、售价等关键词后的数字；支持小数和千分位。
  - 排除原价、划线价、市场价、参考价、运费、邮费、优惠券金额、满减、立减、月供/分期/定金/尾款、销量/评价、编号等上下文；相邻的“原价/运费”等独立标签可排除下一行金额。
  - 分值依据：货币/元符号 +30、主要屏幕区域 +25、到手/活动等交易关键词 +25、附近商品名 +10，最低阈值 50。
  - 不同价格最高分差小于 15 且有至少两个候选达到阈值时返回 UNCERTAIN，不任取一个。
  - 忽略位于悬浮窗区域或面积过半被悬浮窗遮住的文本。
- `PriceDebouncer.kt`：同一价格/状态连续两次相同才提交；新报价、短暂抖动或未确定读数会保持待确认直到再次相同。每页提交变化后要重新两次确认；相同稳定结果不会持续重复提交。
- `recognitions/OcrEngine.kt`：随包本地 ML Kit 中文文字识别 `com.google.mlkit:text-recognition-chinese:16.0.1`，把识别结果整理为带屏幕像素边界的行列表。没有远程 OCR、没有测试假价格。

### 截屏、悬浮窗与前台服务

- `service/ScreenCaptureService.kt` 为媒体投影前台服务，Manifest 声明 SYSTEM_ALERT_WINDOW、FOREGROUND_SERVICE、FOREGROUND_SERVICE_MEDIA_PROJECTION、POST_NOTIFICATIONS。合并清单用 aapt2 核对：没有 INTERNET、ACCESS_NETWORK_STATE、录音或使用情况访问权限。
- 入口只在用户主动点击开启后请求悬浮窗权限，再由 Activity 调起系统 MediaProjection 同意页；取消同意不会启动服务。Android 13+ 首次开启前请求通知权限，拒绝后仍允许尝试由系统管理的前台服务但会少通知入口。
- Android 14+ 每次开启都重新走系统同意页；服务在取得投影前调用带 mediaProjection 类型的 startForeground，并按系统要求先注册 MediaProjection.Callback 再创建 VirtualDisplay。授权失效、系统停止、取消、启动异常与用户停止均有独立状态反馈与资源释放。进程重新启动时不会复用旧 token，状态回到需要重新授权。
- ImageReader 只取最新帧，在内存中复制/必要时等比缩小至最长边 1600px；不落盘。前台服务在启动时开启通知渠道，通知只含状态/价格/工时文本，不含截图内容。
- 帧采样在独立 HandlerThread，识别在协程 Dispatchers.Default；lambda 阈值同时检查平均亮度和最大差。成功提交且画面不变时不调用 OCR；新页面或待确认才识别。识别间隔可配置 1/1.5/2/3 秒；失败指数退避上限 15 秒；非价格结果退避至少 2.5 秒。
- 为防悬浮窗自己的数字成为 OCR 的反馈源，悬浮窗布局完成后记录其在屏幕上的边界，处理帧时在副本上把该区域涂黑，再调用 ML Kit；解析器也按边界和遮挡比例防御性过滤。拖动后边界更新。
- 对流转：识别到价格且设置改变时重算已显示结果；暂停/恢复/隐藏/显示/停止通过服务动作完成。暂停/隐藏时不更新卡片；恢复或显示后清空旧值并重新确认。通知提供暂停/继续、隐藏/显示卡片、停止三项操作，悬浮卡片提供收起/展开、切换工时或工作日、暂停/继续、隐藏、关闭及标题区域拖动。

### UI

- `ui/TimePriceApp.kt` 与 `ui/screens/` 为 Compose Material 3 中文界面：暖纸底、深松绿主色、橙色强调。
- 首次引导和工资修改共用表单；错误字段就地提示；只允许数字/小数/逗号输入，提交仍走领域校验。
- 首页：品牌、当前时薪主卡、手动价格试算、识别开关/状态/悬浮窗状态、当前收入、每日工时、月工作天数、月工时、编辑入口、记录入口。
- 设置：工资入口、透明度滑块（35%–100%）、默认显示工时/工作日、识别间隔、历史开关、服务入口、隐私说明和版本。
- 识别记录：开关、空态、记录卡片、逐条删除、全部清空确认框、折合工时和当时设置说明。
- 识别服务页：悬浮窗/屏幕捕获/通知/前台服务状态，开启、暂停/继续、隐藏/显示卡片、停止；等待授权和异常可清除状态重试。
- 所有主要页面使用 testTag，便于 Compose 仪器测试；原生 Overlay 不经过 Compose。

## 构建与静态验证

环境：Windows，JDK 21.0.10 (`D:\jdk\jdk21` 或 Android Studio JBR)，Android SDK `D:\SDK`（platform android-36.1、build-tools 36.1.0），Gradle 9.4.1，AGP 9.2.0，Kotlin Compose 插件 2.2.10，Compose BOM 2026.02.01 / Material3 1.4.0。

执行的命令（PowerShell，设置 `JAVA_HOME`、`ANDROID_HOME`）：

    gradle.bat :app:testDebugUnitTest --console=plain
    gradle.bat :app:assembleDebug --console=plain
    apksigner.bat verify --verbose --print-certs app\build\outputs\apk\debug\app-debug.apk
    aapt2.exe dump permissions app\build\outputs\apk\debug\app-debug.apk

结果：

- `:app:compileDebugKotlin` 成功；`:app:testDebugUnitTest` 成功，30 tests / 0 failed；`:app:assembleDebug` 成功。
- 单元测试位置 `app/src/test/java/com/timeprice/app/`：
  - WorkTimeCalculatorTest：月薪示例/时薪模式/24 小时与分钟临界/小数工作日/极小值；7 项。
  - SettingsValidatorTest：首次必填、零负非法与上限、独立天数覆盖、时薪模式必填规则、预设值；5 项。
  - PriceParserTest：所有 PRD 正例、小数千分位、十类干扰、相邻标签、划线价与到手价、冲突不确定、状态栏低区域、悬浮遮挡、商品名；11 项。
  - PriceDebouncerTest：连续两次提交一次、一次误读不闪、NO_PRICE/UNCERTAIN 区分、页面重置；4 项。
  - LumaChangeDetectorTest：首帧、静止、局部变化、噪声、reset；3 项。
- 调试中由测试发现并已修复的问题：价格正则同一区间被货币与关键词多次匹配时错误去重、原价标签因空格切分漏排除、工作日测试预期算术错误。修复后完整测试重跑通过。
- apksigner 输出：Verifies；v2 true；1 signer；ABI 未打入原生 so 或由 MLKit AAR 自带；APK 57 MB 主要为随包中文 OCR 模型与 Compose/AndroidX 资源。
- aapt2：package com.timeprice.app，versionName 0.1.0，minSdk 26，targetSdk 36，application-label 时价；权限仅有上文四项及 AndroidX 自动生成的 DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION。

## 真机验证记录（工程师自测）

设备：M3，Android 17（API 37），型号 M3，物理屏幕 800×1280，密度 240，adb serial 为当时在线设备（不将序列写入构建）。

已做：

1. `adb install -r -t app-debug.apk`：Success。
2. 清除 logcat、force-stop 后冷启动 `com.timeprice.app/.MainActivity`：Status ok，进程存活，当前焦点为 MainActivity，无 crash buffer 记录。
3. 设备初始处于 Dozing + NotificationShade；唤醒解锁并保持常亮后重新截图：`screencap` 产生 800×1280 PNG（110,769 字节），暖纸背景、卡片和深色区域均有预期像素值，焦点为时价 Activity，日志未见应用 FATAL EXCEPTION 或 AndroidRuntime 崩溃。
4. 设备上还存在另一台 adb 设备（serial 以 J30Z 开头，CMF）；工程师安装只指定了 M3，不清楚其他聊天是否占用 CMF，未对其做任何写操作。

## 未验证项与已知限制（交付测试时如实查看）

- 工程师自测未在真机上走完：填写表单一键流程、悬浮窗授权页返回、MediaProjection 同意、真实 OCR 输出、卡片实际拖动/点击、通知动作、系统停止回调、长时间耗电与禁止截屏页面。这些是独立设备/隐私测试的重点；源码路径及 JVM 逻辑已有测试，但不能写成真机实测通过。
- 未在真实淘宝、京东、拼多多、抖音商城、唯品会页面做过 OCR 准确率/误报率测量；解析规则只由构造的 OCR 行/坐标夹具验证。真实页面可能多价格、价格分行/图片、动态直播、字体特效或布局更新，README 已限定不保证所有页面。上线前应采集 OCR 文本夹具（不保存截图）反复评估。
- ML Kit 随包中文模型在 M3 上可安装但工程师阶段尚未验证首次初始化耗时、实际识别输出与不同屏幕的兼容性；没有网络权限，模型随 APK 提供，不依赖下载。
- 全局拦截/禁止截屏：服务捕获到系统停止/异常会退出并提示，解析器不会绕过 FLAG_SECURE；但对“截图返回全黑而非抛异常”的页面，不会将其误当商品价格（无 OCR 文本），暂未针对黑帧增加单独的“禁止截屏”识别。
- 前台服务通知在 Android 13+ 如果用户拒绝通知权限，可能只出现在系统任务管理器/不会在通知栏显示；服务页会如实显示通知未允许。Android 15/16 的后台启动限制通过仅从可见 Activity 发起授权并启动来满足；未测试系统级极端回收/厂商省电策略。
- 卡片使用原生可点击 TextView；标题栏区域用于拖动（为了不抢底部操作按钮的点击），并非卡片任意空白处都能拖。拖动位置保存在偏好里，屏幕旋转/多窗口尺寸改变后的重新布局只做了 attach/render 时 clamp，没有独立旋转自动化测试。
- 金额显示整数小时会省略“0 分钟”，整数金额会去掉末尾 .00；与 README 示例一致，独立测试若要求严格固定格式请按验收口径描述预期。
- 历史记录去重窗口为 15 秒，同一价格和商品名在短时间因状态栏时间变化重复确认不会重复落库；超过窗口或价格/商品名变化会新增。
- 来源应用字段暂时标为“当前屏幕”，未通过 UsageStats 获取真实包名，避免多一个敏感权限；PRD 的来源应用字段意图仍可后续用用户授权用途补齐。
- 调试签名，不可直接作为商店发布签名；Gradle wrapper 从本机可用 9.4.1 工程复制，使用 `gradle.bat` 构建已验证。仓库无 CI、未生成 release AAB、未做混淆。
- 当前 `README.md` 仍保留方案阶段“尚未提供可安装的应用”的原文；按工程师职责没有修改产品经理/测试同事文件，由项目经理在验收后更新。

## 给功能与设备测试的接口

- 表单标签/TextInputs testTag：mode_monthly、mode_hourly、monthly_salary、hourly_rate、daily_hours、schedule_*、monthly_days、save_settings。
- 首页：home_screen、home_hourly_rate、home_service_status、recognition_switch、manual_price_input、manual_time_result、home_salary、home_daily_hours、home_monthly_days；底部导航 nav_home/nav_history/nav_settings。
- 识别页：service_screen、service_status、service_enable、service_pause_toggle、service_hide_toggle、service_stop。
- 设置：settings_screen、opacity_slider、opacity_value、display_time、display_days、interval_*、settings_history_switch。
- 记录：history_screen、history_switch。
- 应用冷启动重新开启（`adb shell am force-stop com.timeprice.app` 后再 am start）可重置旧会话状态；`pm clear` 可恢复首次引导。不要用 pm clear 清掉测试同事还需要复现的证据后再通知；记录版本/证据优先。

## 后续缺陷处理约定

独立测试把失败用例编号、复现步骤、预期/实际、日志或截图证据交给项目经理；工程师在同一仓库缺陷分支或 main 修复，重新跑受影响单测与完整 JVM 套件，递增 APK 文件名/版本并更新本文件或附修复记录，重新计算 SHA-256 后再交回归。当前固定候选哈希见文首，不得用重新构建的未记录二进制冒充同一固定包。

