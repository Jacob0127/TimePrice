# 时价 v0.4.0 默认真实原位覆盖与低价/歧义识别候选交付说明

- 日期：2026-12-24（东八区）。
- 性质：**工程师候选交付**；固定 APK 已生成，待独立功能、设备与隐私测试按固定哈希签收。本文件不把 JVM 或静态构建写成真机视觉验收。
- 版本：0.4.0 / versionCode 9；包名 `com.timeprice.app`；minSdk 26，targetSdk 36。
- 固定候选：[artifacts/TimePrice-v0.4.0-debug.apk](../artifacts/TimePrice-v0.4.0-debug.apk)，大小 **57,221,968 字节**。
- SHA-256：**2055ac32844a2da008e3e99b27a5c92170c8c2a6f6078e6c13661fd545609e2a**。
- 同目录固定校验文件：`artifacts/TimePrice-v0.4.0-debug.sha256`。
- 签名：Android Debug RSA 2048；apksigner v2 通过，1 个 signer，证书 SHA-256 `a17a5fbcd68fd9495ff1976c90890126f4d41fd9835d0023bd67fd4365327285`。
- 权限（aapt2）：`SYSTEM_ALERT_WINDOW`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PROJECTION`、`POST_NOTIFICATIONS`、`PACKAGE_USAGE_STATS` 与 AndroidX 内部动态接收器权限；**无 INTERNET、ACCESS_NETWORK_STATE 或存储权限**。`BIND_ACCESSIBILITY_SERVICE` 仅作为独立服务的系统绑定声明，由用户在系统设置主动开启“时价价格读取”，应用不会自行授予。
- 固定 APK 对应功能源码提交：`8be89a1`（在 `00bca77`、`33249f1`、`ab7512f` 基础上完成）；本说明与固定包随后形成独立交付提交，不改变 APK 构建输入。
- 旧 v0.1.0–v0.3.0 APK、哈希文件和历史证据均未覆盖；v0.3.0 仍为 57,400,768 字节、SHA-256 `c79884e68955233d1d77eb3ee0f4357e72d61d7b1565ad99e484d42d78648fc1`。

## 低价页漏识别与更新死锁：根因和修复

“到手价：¥100”本身不是一个阈值问题：冷路径 `PriceParser`/`PriceSemanticClassifier` 原本就能把它解析为明确正价 `100`。本轮定位到的是多条真实业务链路叠加造成的漏读/更新失败：

1. **无障碍拆节点丢标签。** v0.3 `PriceAccessibilityReader` 只保留同时含“价格关键词 + 数字”的节点；若页面把“到手价：”与“¥100”放在兄弟节点，纯标签会被丢掉。若“原价：”等负向标签也被丢掉，多个裸 `¥金额` 会得到相近分数或错误语义。v0.4 新增纯领域装配器 `AccessibilityPriceLineAssembler`：只把同基线、紧凑横向间距、互为最近且一对一的“价格标签 + 金额/币符数值”合并；原价标签与金额合并后仍被负向规则排除；远距标签不关联，裸数字独立存在时不晋升为价格。
2. **覆盖后无法重测导致死锁。** v0.3 一旦实色覆盖生效，`processFrame` 在无障碍分支直接返回，不再运行 OCR 测量金额。`LivePricePolicy.canReuseAmountAnchor` 又只比较数字位数：`680↔100` 同三位但宽度不同会被错误复用旧框，`100→680` 可能裁切/漏底；`680↔1999` 位数变化时旧框被撤下后，又没有裸帧 OCR 重测通道，形成“永远遮住/无法更新”。v0.4 用 `needsAccessibilityRemeasure` 明确：任何新价格先撤旧罩、清旧锚点与样式，下一帧从露出的真实金额重新测量宽度和样式，再重新覆盖；同价只跟随节点位移。
3. **紧裁区域丢失语义导致低价缓存低命中。** `VerifiedPriceProbe` 现改为在完整已确认语义行区域复读，避免只裁到裸 `¥100` 而拿不到强标签；匹配仍要求强语义、归一化金额、标签原文、位置、设置版本和 TTL 全部一致，裸数字和裸币值仍被拒绝。
4. **默认旁注时误清全部缓存。** v0.3 在未启原位覆盖时每个帧都调用 `invalidatePriceMemory`，使刚写入的缓存下一帧即被清空。v0.4 只在“实色覆盖刚被撤下”时失效，旁注模式保留有界可信缓存，不通过关闭缓存规避问题。
5. **TTL 窗口残留旧价格。** 新确认价格写入语义映射时，`VerifiedPriceCache.discardOtherPrices` 会清除其它金额的旧映射；`680→100→680` 中回切 680 必须重新经当前语义与页面上下文确认，不能命中旧 680。
6. **无障碍快照无视年龄。** 新增 `AccessibilitySnapshotPolicy`：快照必须晚于服务连接且不超过 2.5 秒；读取器以 1 秒周期刷新同页公开价格节点，同时仍遵守 TTL。事件缺失时旧 680 不会永久驻留。

## 不明确页的正式 AMBIGUOUS 状态

`PriceOutcome` 新增结构化 `decision`（`CONFIRMED / AMBIGUOUS / NO_PRICE`）与 `ambiguousCandidates: List<PriceCandidate>`；候选保留金额、标签（活动价/会员价等）、原文和屏幕位置。`UNCERTAIN` 保留为兼容旧测试的解析枚举值，但正式决策与状态均为 `AMBIGUOUS`。

- `活动价：¥199`、`会员价：¥168` 与排除的 `原价：¥299` 经解析输出两个候选 199/168，不输出单价。
- `LiveRecognitionState.AMBIGUOUS` 状态球显示“多个价格待确认”；点按在球内展开“检测到活动价 ¥199、会员价 ¥168，无法确定实付价”，不再跳转首页。
- 第一次发现歧义待确认时立即撤下旧实色覆盖；两次一致确认后清空 `activePrice/activeProduct/activeWorkMinutes`，不选任一价格、不覆盖任一候选、不计算工时、不写历史。切回单一可信售价后状态清除并正常恢复识别。

## 默认原位覆盖、旧偏好迁移与首次授权引导

- `AppPreferences.preferInPlaceOverlay` 默认 `true`；`AppPreferenceMigration` 将无版本/v3 偏好一次性迁移为 v4 且首选原位覆盖，保留原有工资、排班、历史、悬浮球位置等设置；v4 阶段用户显式关闭可保留。
- 首页显示“原位覆盖（默认）”或“旁注回退（价格读取未授权）”；设置主区域显示“原位覆盖原金额（默认）”开关及说明，不再把原位能力描述为藏在深处的可选功能。
- 首次开启自动识别时，先说明原位覆盖与权限边界，再弹独立“让原位覆盖持续识别新价格”说明页：明确为在工时遮住 ¥680 等原金额后继续发现 680→100 变化，需要用户到系统设置主动开启“时价价格读取”；说明只读取公开价格文字、不点击、不读取输入/密码/聊天、不上传，可随时关闭。用户可“去系统开启”或“先用旁注”；返回后无论是否授权都继续悬浮窗/MediaProjection 系统授权。
- 未获无障碍授权时，服务计算 `preferInPlace && hasExposedPrice` 才允许实色覆盖；否则自动使用不遮挡原价的旁注，并在首页/通知/状态中如实标注“旁注回退（价格读取未授权）”。应用没有任何自行授予或写入安全设置无障碍权限的代码。

## 贴合原价视觉（当前页内存会话）

新增纯领域 `PriceVisualStyleAnalyzer` 与 Android 适配 `PriceVisualStyleExtractor`：仅从刚授权、刚确认金额的当前帧读取金额邻域的小块像素到临时 `IntArray`，不保存整屏或截图、不落盘、不上传、不新增网络权限。

- **背景**：量化主色 + 边缘带估计，区分纯色、近似纯色、水平/垂直简单渐变；背景不够均匀时不画色差补丁，转为自适应实色块。
- **前景**：按与背景模型的颜色距离和抗锯齿权重拟合笔画主色，支持浅底深字、深底浅字、红价等，不固定黑/白。
- **字号、墨迹高度与基线**：在金额 token 内计算前景墨迹包围盒，以数字墨迹高度估算字号（约 `inkHeight / 0.72`），记录基线偏移。
- **字重/宽度/字体**：按墨迹密度与平均笔画宽度选择常规/中等/粗体；按 token 宽度比与字符数选择常规/窄体，映射到系统 `sans-serif` / `sans-serif-medium` / `sans-serif-condensed`。
- **紧凑文案**：原位与状态球使用 `9时58分`、`38时53分`、`48分`、`10时`、`1.25天`；详情仍保留完整“约 X 小时 Y 分/工作日”。`InlinePriceTextFitter` 优先在相同占位宽度与原字高内排版，必要时缩小到可读下限并轻微水平缩放，不截断。
- **完整遮挡与安全降级**：实色/渐变背景始终 `alpha=1`，覆盖完整金额 token（含货币符号、数字与抗锯齿边缘），保留“到手价：”等标签。复杂照片背景、对比度低于可读标准、字符像素不足或置信度过低时改为与主色接近的自适应实色块，并记录降级原因（进程内日志/模型字段），不宣称所有页面都不可辨。低对比时自适应前景调整到至少 4.5:1 对比。
- **生命周期**：样式只存在服务进程字段与当前 `OverlayController` 结果中；价格变化、页面级失效、歧义、隐藏、暂停、停止、锁屏、安全页、自身前台或无障碍撤回均清理/恢复原价，不持久化旧样式。点击原位工时打开按需详情，收起回到原位；位数/价格变化重新测量框和样式。

## 本地测试与可复现构建证据

固定源码提交 `8be89a1` 的 `git archive --format=zip` 分别解压到全新目录 `.temp/clean-v040-A`、`.temp/clean-v040-B`，环境 `JAVA_HOME=D:\jdk\jdk21`、`ANDROID_HOME=D:\SDK`，命令均为：

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug --offline --no-daemon --console=plain
```

| 构建 | 结果 | 实际执行任务 | 测试 |
| --- | --- | --- | --- |
| 隔离 clean A | BUILD SUCCESSFUL（1m44s） | 44 executed | **170 tests，0 failures，0 errors，0 skipped** |
| 隔离 clean B | BUILD SUCCESSFUL（1m31s） | 44 executed | **170 tests，0 failures，0 errors，0 skipped** |

两次重建 APK 均为 57,221,968 字节且 SHA-256 均为 `2055ac32844a2da008e3e99b27a5c92170c8c2a6f6078e6c13661fd545609e2a`；固定候选复制自 A。当前工作区增量 build 因 Gradle 增量元数据哈希不同，不作为交付包。

既有 138 项计算、历史、去重、白名单/负例、自适应采样、锁屏/保护页、缓存等回归全部保留并继续通过；新增 32 项：

- `AccessibilityPriceSemanticsTest`（8）：拆标签/金额/币符装配、远距不配对、裸数字拒绝、低价 100、规范换价重测、紧裁裸币值拒绝、快照年龄与覆盖撤罩静态链路。
- `AmbiguousPriceStateTest`（5）：正式 AMBIGUOUS 决策、199/168 候选与位置、原价 299 排除、状态球详情/展开、撤罩且无计算/历史、单页恢复。
- `AppPreferenceMigrationTest`（5）：新装默认、v3 升级迁移、v4 显式偏好保留、仓库持久化与服务授权条件、首次说明/系统设置入口且无自行授权。
- `PriceVisualStyleTest`（8）：浅底深字/深底浅字、字重/字宽、字号/基线、水平渐变双色、低对比降级与 4.5:1 可读对比、复杂照片安全降级、像素不足降级、紧凑格式/文字拟合、内存提取与不透明渲染静态链路。
- `LowPriceCacheRegressionTest`（6）：低价 100 与负向 680 不混淆、旧缓存不命中低价、回切 680 清旧值、紧裁缓存强语义、歧义不入缓存、快照年龄。

静态验收：`apksigner verify --verbose --print-certs` 通过 v2；`aapt2 dump badging` 为 `com.timeprice.app`、versionCode 9、versionName 0.4.0、minSdk 26、targetSdk 36；`aapt2 dump permissions` 与 manifest xmltree 均无 INTERNET/ACCESS_NETWORK_STATE/存储权限。

## 获授权设备 P03 自测范围

本轮仅对项目经理明确授权的 `P03D205093812428`（iPlay80，800×1280，density160）执行显式 `-s` 操作；未操作 J30/M3。写操作前已核对项目经理备份与设备原文件哈希一致：`timeprice.db = b1620ed3ecb4fa54beb0ad358ffd6c3b142747d046b663d82ae83c33467efa68`，`timeprice_preferences.xml = 324e2ed3d4f409661632f0a5322ab947feeee9e95e375b98b055535dea1fa857`。

已完成的真机自测：

1. 固定包以 `adb install -r` 增量安装，版本确认 0.4.0 / versionCode 9，未卸载、未清数据、未覆盖旧 APK。
2. 首次启动后旧 v0.3 偏好原值（月薪 5000、每日 12h、大小周 23.83、历史关闭等）全部保留，新增 `prefer_in_place_overlay=true`、`preference_version=4` 迁移结果；首页可访问文本显示“金额标注 · 旁注回退（价格读取未授权）”。
3. 在固定包上点击首次自动识别开关，uiautomator 实际读到独立说明页标题“让原位覆盖持续识别新价格”、关于遮住 ¥680 后继续发现 ¥680→¥100 的说明、隐私范围与“先用旁注 / 去系统开启”两按钮；应用没有自动授予无障碍。
4. 自测结束 force-stop 后用原始备份逐字节恢复用户 `shared_prefs/timeprice_preferences.xml` 与 `databases/timeprice.db`，设备端 SHA-256 与上述备份一致；撤销临时亮屏设置。设备当前保留升级后的 v0.4 APK 与用户原始数据，供 QA 后续测试。

**尚未在真机完成、必须由独立测试签收的部分**：低价页 v0.3/v0.4 实际 ML Kit 时序对照、680→100 与 100→680 原位更新、歧义页运行时状态球展开、真实样式拟合的截图观感/无重影/无裁切量测、未授权/授权切换与锁屏/受保护页恢复。JVM 与静态结果不能替代这些真机用途；本候选不宣称通过 U-V04-01..06 真机验收。

## 已知边界与待真机验证风险

- 样式提取是启发式像素拟合，不保证所有第三方购物页的私有字体/阴影/描边/图片价都能无差异复刻；低置信会安全降级为自适应实色块，可能出现可见色块但不漏底价。
- 当前纯 JVM 图像测试使用合成像素；真实反锯齿、抗锯齿边缘、渐变方向、圆角徽章、深色模式、系统字体缩放与小字体仍需在固定设备截图逐项核对。
- 原位覆盖后换价采用“先撤旧罩 → 露帧 OCR 重测 → 重新覆盖”的可靠性路径，换价时可能短暂露出原价；这是为避免永久遮死/错位而作的准确性取舍。
- 无障碍节点装配依赖公开节点的可见文本与屏幕矩形；WebView、自绘价格、图片价或禁用无障碍的页面会回退旁注，不能保证全部页面原位更新。
- P03 只在最终包上完成迁移、首页状态与首次说明页真机信号；完整功能、性能和视觉签收由独立 QA/设备流程继续执行。
