# 时价 TIMEPRICE v0.1.0 设备、权限与隐私独立测试报告（最终 R1）

- 报告版本：R1（在阶段报告基础上纳入 M3 重连后的全部真实补测，替代此前阶段摘要）。
- 日期：2026-12-22（东八区）。
- 测试角色：设备、权限与隐私独立测试负责人，向项目经理汇报；不修改生产代码、不提交 Git。
- 固定被测物：artifacts/TimePrice-v0.1.0-debug.apk，大小 57,023,187 字节，SHA-256 3cd63e0c55cb852a23046a3bf5adad1373926e0d8257ace0bbcc6d5d9ee4a05c；实测一致，后续重装亦只使用该固定包。
- 候选源码提交：0b05f1e74160eb952b171518207d5c7268fa0743；文档提交：773fd845d50fbcf34d0f3bd6e2d496bf2df16c19。
- 设备：只使用 M3，序列号 J866Z20CQ61128000087，所有有效运行证据均来自显式 -s 的 M3；不采信任何 CMF 产品证据，不将共享设备/脏状态证据计入。
- 结论：**未通过验收，不建议提交用户验收。** 已确认一个产品缺陷（用途说明跳转前缺失）及一个不可在 M3 上解除的核心环境阻塞；其余核心链路未取得实测通过证据。

## 1. 最终状态汇总

| 状态 | 数量 | 说明 |
| --- | ---: | --- |
| PASS | 4 | DP-01、DP-02、DP-03、DP-48。 |
| FAIL | 1 | DP-07：BUG-D-001，首次开启前未在默认路径说明权限用途。 |
| BLOCKED | 56 | M3 平台禁用悬浮窗导致无法进入正常 MediaProjection/运行态；另有历史/设置等部分实测，但因核心运行段缺失，整项不记 PASS。 |
| NOT_RUN | 0 | 未执行项登记为 BLOCKED，不冒充通过，也不把阻塞写成已测失败。 |
| 合计 | 61 | 与独立测试计划的 61 项一一对应。 |

已确认缺陷：BUG-D-001（用途说明，建议 P2；对应计划用例 DP-07 原列 P1）。没有确认 P0 数据泄露、权限绕过、崩溃或旧价格残留。BLOCKED 不等于通过；静态观察、工程师单测、夹具结果均不能替代运行验证。

## 2. 环境事实与执行经过

1. M3 为 coolpad M3，Android 17/API 37，fingerprint coolpad/M3/M3:17/M3.261222.0S.AL/20261221:userdebug/release-keys，arm64-v8a，800×1280，density override 240。初始设备 Dozing+NotificationShade；仅唤醒、关闭 keyguard，并开启充电常亮以便测试。首次启动/首屏/各工具屏幕均在 M3。
2. 固定包和自有夹具安装 Success。初始未授权基线、首次引导/表单/工资回算等真实步骤见第 3 节。
3. 第一次点击自动识别开关后，系统焦点变成 com.android.settings/.Settings$OverlaySettingsActivity。M3 截图明确显示“无法使用此功能 / 由于此功能会导致您的手机速度变慢，因此系统已将其关闭”。这是 ROM 层禁用 overlay，不是没有调用 Settings，也不是时价绕过权限。
4. 该阶段之后 M3 从 ADB 消失（device not found）。没有再对 CMF 发出产品命令。PM 现场也确认只剩 CMF、emulator accel-check=6 无可用 hypervisor，不可快速形成替代模拟器。
5. 随后 M3 恢复；只读检查显示 uptime 约 3 分钟、ro.boot.bootreason=reboot，重连时产品和夹具路径均不存在，应为重启/恢复后测试包不在此用户数据中（未取得更早系统日志，不断言根因）。用同一个固定哈希候选与夹具重新安装并冷启成功，随后完成第 3 节后段所有补测；重连证据 13–17。
6. 再次从服务页点击开启，M3 仍进入同一 OverlaySettingsActivity 并显示同一“系统已关闭”文案（34）；返回才得到关键拒绝状态（35）。未使用 appops 强制授权、root、改 vendor 全局开关、无障碍读取等绕过方式；不用 CMF 代替 M3。
7. UIAutomator 环境故障：M3 上 uiautomator dump 进程被 Killed/RC137，logcat 栈指向 UiAutomation registerUiTestAutomationService RemoteException；换 /data/local/tmp、--compressed 同样失败。不影响时价进程。改以 M3 adb exec-out screencap + 项目 QA 本地 OCR（qa/device/ocr_image.py，仅在主机读取测试截图）及 dumpsys/appops/run-as 只读事实核对。未上传截图、未登录真实账号、未下单。

## 3. 实际完成的真实行为与证据

### 3.1 干净首次引导及空提交拒绝 — PASS（支持 A01）

- 清除/重装/重启后全新引导显示“时价 TIMEPRICE / 先认识一下你的时间 / 关于你 / 以下都是必填项 / 月收入 / 每天实际工作多久 / 工作制度”。run-as 列 shared_prefs 为空，非旧数据。
- 滚到保存按钮时金额/天数栏为空、排班提示“请选择最接近你的排班…”，点击“保存并开始使用”后仍在引导，无任何偏好落库。
- 同一屏实际出现四项错误：“请填写月收入”“请填写每日工作时间”“请选择工作制度”“请填写平均每月工作天数”。
- 有效证据：D01-clean-start.png/.txt/.json、17-reconnect-onboarding.png、18-onboarding-lower.png/.json、19-empty-submit-clean.png/.txt/.json；17–19 为重连后同一固定包复测。
- D02-empty-submit 为首次脏状态异常样本，明确 INVALID，不参与 PASS/FAIL；详见 INVALID.md。

### 3.2 手工填写、预设覆盖、保存、首页与手动试算 — 实测支撑（主责功能同事）

- M3 上真实点击/输入：月收入 12000；每日工时经清空后输入 8；选择“双休”后平均每月工作天数自动 21.75；手工覆盖 22；保存后进入首页。重连后再次完成同一流程（22–26），偏好核对：onboarding_complete=true、monthly_salary=12000.0、daily_hours=8.0、monthly_days=22.0、work_schedule=double_weekend、calc_mode=monthly、hourly_rate=68.18181818181819。
- 首页大号显示 ¥68.18/小时、按月薪与排班实时计算；自动识别未开启、悬浮卡片未显示（D04/26/29）。
- 手动试算输入 680，页面 OCR：“需要工作 约9小时58分钟”“相当于约1.25个工作日。按你的时薪¥68.18计算。” 与独立算式 12000/(22×8)=68.1818；680/68.1818=9.973h=9h58m；9.973/8=1.2466→约1.25一致。证据 29-home-full、30-manual-680.png/.txt/.json。
- 这是真实设备上对已实现路径的支持证据，不代替功能同事的边界/模式/历史完整性验收。

### 3.3 未授权基线与历史/设置/服务 UI — 真机实测事实

- 未授权：appops SYSTEM_ALERT_WINDOW “No operations Default mode”；POST_NOTIFICATIONS granted=false；dumpsys activity services 无 ScreenCaptureService；截图无浮动卡；首页未开启/未显示。证据 D04、D05-permission-baseline.txt、D05-permission-package.txt、D05-baseline-services.txt、33、36。
- 记录页默认：显示“保存识别记录 默认关闭；关闭期间不会保存新的识别”“还没有识别记录 打开上方开关后，才会保存识别到的价格”。app 数据目录初始仅 shared_prefs、databases/timeprice.db(-journal)、files/profileInstalled；无图片/截图文件。只读查询 DB：recognition_history 0 行。证据 27-history-default.png/.txt/.json、27-history-data-files.txt、27-timeprice-db.sqlite、27-history-db-count.txt。
- 历史开关操作：点击开关后偏好出现 history_enabled=true；再点变为 false；未出现应用崩溃日志。证据 28-history-toggle-on.png、28-history-pref-on.txt、28-history-pref-off.txt、28-history-toggle-crashscan.txt（空即未匹配 FATAL/ANR）。因无 OCR 成功记录，未验证“新增一条、逐条删除、全部删除”，DP-52/53 不整项 PASS。
- 设置页真实显示：工资与排班 68.18/小时·双休；透明度94%及35%–100%说明；默认显示方式工作多久/相当于几天班；画面检查间隔1/1.5/2/3秒及“静止跳过、连续确认两次”说明；保存识别记录；管理识别服务与权限；应用无网络权限本地说明；时价 v0.1.0。证据31/32。
- 服务页真实显示三项均未授权/未允许、前台识别服务未运行、开启自动识别按钮；系统服务/通知转储未列时价 FGS 或运行通知。证据33。因无 overlay，没有机会正常到截屏权限/通知权限系统弹窗；通知以后允许/拒绝分支未测。

### 3.4 平台拒绝后的返回和清除 — DP-03 PASS；等待态清理支持证据

- 首次和补测点击开启均自动进入系统 overlay 页；返回后服务页显示状态 WAITING_PERMISSION“尚未授予悬浮窗权限，没有开始捕获屏幕”；叠加层未授权、通知未请求、捕获屏幕未授权、服务未运行。偏好 recognition_status=WAITING_PERMISSION、auto_recognition=true、overlay_attached=false、notification_asked=false；appops 仍 Default；无服务或运行通知。证据34-service-enable-focus.txt、34-service-enable-settings.png、35-after-overlay-back.png/.txt/.json、35-after-overlay-back-focus.txt、35-after-overlay-back-state.txt。
- 点击“停止并清除当前状态”后显示未开启、服务未运行、按钮回到开启自动识别；偏好 recognition_status=IDLE、recognition_message=自动识别已停止、auto_recognition=false、overlay_attached=false；dumpsys Window 只列 com.timeprice.app/com.timeprice.app.MainActivity 主窗口，无独立 overlay/捕获窗口，服务列表空；logcat 无时价 FATAL/ANR。证据36-clear-waiting.png、36-clear-waiting-ocr.txt/.json、36-clear-waiting-state-observed.txt（后者是实际命令输出的 QA 摘录，非伪造原始日志）。
- 这证明拒绝/返回不误报运行且等待态可清除，但不证明真正获得权限后的 FGS/投影/悬浮卡行为。

### 3.5 静态权限与隐私面 — DP-48 PASS，其他仅作线索

- APK badging：com.timeprice.app，versionCode1，versionName0.1.0，minSdk26，targetSdk36，compileSdk36；label“时价”，launcher icon res/mipmap-anydpi-v26/ic_launcher.xml；native-code arm64-v8a,armeabi-v7a,x86,x86_64；apksigner v2 true，1 signer，Debug RSA2048 证书 SHA256 a17a5fbc…。
- Manifest 权限：SYSTEM_ALERT_WINDOW、FOREGROUND_SERVICE、FOREGROUND_SERVICE_MEDIA_PROJECTION、POST_NOTIFICATIONS、AndroidX 自动生成 DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION。无 INTERNET、ACCESS_NETWORK_STATE、摄像头/录音/位置/联系人/短信、存取外部存储宽权限、无障碍、UsageStats。ScreenCaptureService exported=false、foregroundServiceType=0x20；MainActivity exported=true launcher。allowBackup=false、usesCleartextTraffic=false、debuggable=true 与 debug 候选一致。
- 源码 rg 无 java.net/javax.net/OkHttp/HttpURLConnection/HttpClient/WebSocket/Socket/ProcessBuilder/Runtime.exec/AccessibilityService/MediaStore/Environment.getExternal 等命中；ScreenCaptureService 中的 Bitmap.createBitmap 只用于 Image 内存 copy/缩小，没找到帧写盘路径。此证据支持静态权限最小化，并不替代运行态文件/抓包验证。
- OBS-D-01（调试工具组件，非本轮产品失败）：合并清单含 androidx.compose.ui.tooling.PreviewActivity exported=true、androidx.profileinstaller.ProfileInstallReceiver exported=true，以及 MLKit/Firebase 内部组件。它们来自标准 debug/AndroidX 依赖，不是自研生产后门，但发布包应移除 tooling/核查导出。建议作为发布硬化项。

## 4. 缺陷

### BUG-D-001 — 首次从主页开启时未在系统授权页跳转前说明权限用途

- 严重度建议：P2（透明度/引导体验，未发现越权采集或数据泄露）；计划 DP-07 原优先级 P1，请 PM 确定最终分级。关联 DP-07，状态 FAIL。
- 候选：固定 v0.1.0，哈希见文首；设备 M3。
- 复现：1) 清除/安装后完成合法工资设置进入首页；2) 观察自动识别卡片，仅有“未开启/自动识别尚未开启”和开关，无关于为何需要显示在其他应用上层或屏幕捕获的说明；3) 点开关，系统焦点立即变为 Settings$OverlaySettingsActivity。4) M3 平台显示功能禁用（若正常设备同样直接到系统同意框），在返回前没有时价自己的说明/确认屏；返回后只看到“尚未授予悬浮窗权限，没有开始捕获屏幕”。
- 预期：按 README“用户主动开启后，应用先说明用途，再请用户授予…”以及测试计划 DP-07，默认主入口应在跳系统敏感页前明确说明上层显示用于工时卡片、屏幕捕获用于本地识别及拒绝后可用范围，并给出继续/取消选择。
- 实际：权限用途文字只出现在用户另行进入“管理识别服务与权限”的服务页（33），或拒绝返回后的消息（35）；默认首页首次点开关的路径没有展示这些说明。不是由于没有相应文案（33已有），而是首次主流程顺序不满足“先说明”。
- 证据：29-home-full.png/.txt（未开启首页）、D04-home、D05-overlay-entry-focus.txt、D05-overlay-settings.png/.txt、33-service-screen.png/.txt、35-after-overlay-back.png/.txt。未观察到权限已被授予或屏幕被采集。
- 建议修复与回归：首次开启由 Compose 应用内 Dialog/说明页描述两项用途和本地/不保存/可拒绝，用户确认后才打开系统设置；取消保留未开启/不错误出授权页；DP-07 与 DP-03 回归。由工程师处理，测试不修改生产代码。

无其他已确认 BUG-D。无 P0 发现。

## 5. 未验证范围与阻塞

- ENV-D-01 M3 ROM 禁用“显示在其他应用上层”：无法正常授予，因此核心自动识别/悬浮卡片不可在该设备实测，不能区分“功能正确”或“功能失效”；不是产品绕过缺陷，也不以 appops/root 绕过证明性能。需要系统允许 overlay 的 Android 真机或可正常加速运行的模拟器继续 DP-04至DP-47、DP-49至DP-61 的运行态验收。
- 未验证：MediaProjection 同意/取消/回调、单次 token、前台通知及暂停恢复停止、卡片布局/拖动/边界/收起展开/隐藏/透明/切换、真实 ML Kit OCR 与夹具 A–E、干扰/并列、两次去抖、旧价清除、自身遮挡、FLAG_SECURE、锁屏、资源释放、无文件落盘动态验证、日志 canary、历史真实新增/删除、卸载残留、15分钟稳定性、真实购物 App（设备未安装目标应用）。
- 设置/数据侧只完成不依赖授权的子集；BLOCKED 的完整用例不因其中一项子事实通过就判 PASS。

## 6. 逐项结果（61/61）

| 用例 | 验收点 | 状态 | 实测依据 / 阻塞（BLOCKED 不等于通过） |
| --- | --- | --- | --- |
| DP-01 | 安装、版本/包名/标签、冷启动 | PASS | M3 固定包两次安装均 Success，冷启 Status ok/COLD、包名版本/标签/图标及哈希一致；证据 08、10、15、17、05。 |
| DP-02 | 未授权基线：无卡片/无服务 | PASS | 授权前截图/OCR 为未开启/未显示，appops Default、通知未授予、服务列表无 ScreenCaptureService；证据 D04、D05-permission*/baseline、33/36。 |
| DP-03 | 系统悬浮窗页拒绝/返回后等待授权与不采集 | PASS | M3 OverlaySettingsActivity 被系统禁用；返回后服务页显示等待授权/尚未授予悬浮窗权限，没有开始捕获屏幕，appops 仍 Default、无服务/通知/overlayAttached=false；停止清除后 IDLE 且仅 MainActivity 窗口。证据 34–36；系统禁用本身为 ENV-D-01。 |
| DP-04 | 截屏同意取消/拒绝 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-05 | 授权后启动投影与 OCR | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-06 | 通知权限拒绝/授予 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-07 | 授权前用途说明 | FAIL | 首次默认首页点击识别开关直接进入系统授权页，跳转前首页仅见未开启/尚未开启，没有用途说明；说明只在主动打开服务页可见或在拒绝返回后出现。BUG-D-001。 |
| DP-08 | 悬浮窗设置返回后再次开启 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-09 | 截屏同意前不读屏 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-10 | 运行中撤销悬浮窗 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-11 | 重新授予并新建会话 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-12 | 系统停止 MediaProjection | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-13 | Android 14+ 单次会话重新同意 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-14 | force-stop 清理与重启 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-15 | Home/Recents/划卡生命周期 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-16 | 覆盖安装/重启状态 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-17 | 前台服务持久通知 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-18 | 通知暂停冻结更新 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-19 | 通知恢复重新识别 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-20 | 通知停止并释放资源 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-21 | 卡片关闭与状态一致 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-22 | 暂停/隐藏后停止 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-23 | FGS/权限异常提示 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-24 | 10 轮启停循环不泄漏 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-25 | 展开卡真实内容 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-26 | 收起/展开 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-27 | 跨应用悬浮与返回自身 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-28 | 拖动与位置保持 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-29 | 屏幕边界约束 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-30 | 透明度视觉与持久化 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-31 | 隐藏/恢复 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-32 | 小时/工作日切换 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-33 | 修改工资即时重算 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-34 | 动态价格更新/去抖 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-35 | 不确定/无价旧值 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-36 | 旋转或尺寸变化 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-37 | 卡片触摸不穿透 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-38 | 离线随包中文 OCR 真输出 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-39 | 白/深底和字号 OCR 稳定性 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-40 | 悬浮卡自身不参与 OCR | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-41 | 静止画面跳过 OCR 与耗电 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-42 | 失败退避 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-43 | 离开价格页节电/清除旧结果 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-44 | 换商品/规格/页面更新 | BLOCKED | M3 平台禁用上层显示，无法走正常授权；随后经历了重启/掉线，未取得 MediaProjection 授权、前台服务或 OCR 帧。 |
| DP-45 | 真实购物 App 端到端 | BLOCKED | M3 无真实目标购物 App；夹具端到端也未取得投影授权，不能以静态/Fixture计划替代。 |
| DP-46 | FLAG_SECURE 安全页处理 | BLOCKED | M3 平台禁用上层显示/重启后不具备核心授权运行条件，且无可用替代真机或加速模拟器。 |
| DP-47 | 锁屏/灭屏不采集不泄露 | BLOCKED | M3 平台禁用上层显示/重启后不具备核心授权运行条件，且无可用替代真机或加速模拟器。 |
| DP-48 | 权限/组件/调试静态检查 | PASS | 签名、包名、min/target SDK、4 项功能权限+AndroidX 私有权限、无 INTERNET/敏感组、FGS type=0x20/exported=false、明文/备份 false 已核对；debug 导出依赖组件记 OBS-D-01，不抹去此静态检查事实。 |
| DP-49 | 无网络/无障碍/读私库静态与运行 | BLOCKED | 静态无网络/无障碍/读取私库调用线索且权限面支持；动态数据/流量与安全页上下文未测，整项 BLOCKED。 |
| DP-50 | 截图与帧不落盘 | BLOCKED | 无授权后的真实 OCR/前台服务会话，未完成相应动态文件、card/lease/soak/系统回调场景；未以源码推理判通过。 |
| DP-51 | 日志/通知不泄露屏幕正文 | BLOCKED | 无授权后的真实 OCR/前台服务会话，未完成相应动态文件、card/lease/soak/系统回调场景；未以源码推理判通过。 |
| DP-52 | 历史默认关闭与开关 | BLOCKED | 部分实测：首次记录页显示默认关闭、空态、数据库 recognition_history=0 行，开关切换使本地偏好 true/false；因未取得授权后真实 OCR，未能验证启用后新增/关闭期间不新增，整项不记 PASS。 |
| DP-53 | 逐条与全部删除历史 | BLOCKED | 无授权后的真实 OCR/前台服务会话，未完成相应动态文件、card/lease/soak/系统回调场景；未以源码推理判通过。 |
| DP-54 | 停止后活跃投影/帧/触摸层释放 | BLOCKED | 无授权后的真实 OCR/前台服务会话，未完成相应动态文件、card/lease/soak/系统回调场景；未以源码推理判通过。 |
| DP-55 | 卸载清理与重装 | BLOCKED | 无授权后的真实 OCR/前台服务会话，未完成相应动态文件、card/lease/soak/系统回调场景；未以源码推理判通过。 |
| DP-56 | 快速切页和前后台稳定性 | BLOCKED | 无授权后的真实 OCR/前台服务会话，未完成相应动态文件、card/lease/soak/系统回调场景；未以源码推理判通过。 |
| DP-57 | 15 分钟持续运行 | BLOCKED | 无授权后的真实 OCR/前台服务会话，未完成相应动态文件、card/lease/soak/系统回调场景；未以源码推理判通过。 |
| DP-58 | 断网本地识别可用 | BLOCKED | 无授权后的真实 OCR/前台服务会话，未完成相应动态文件、card/lease/soak/系统回调场景；未以源码推理判通过。 |
| DP-59 | 系统同意页切后台/取消/重试 | BLOCKED | 无授权后的真实 OCR/前台服务会话，未完成相应动态文件、card/lease/soak/系统回调场景；未以源码推理判通过。 |
| DP-60 | Activity 回收重建与重入 | BLOCKED | 无授权后的真实 OCR/前台服务会话，未完成相应动态文件、card/lease/soak/系统回调场景；未以源码推理判通过。 |
| DP-61 | 聚合日志无未解释异常 | BLOCKED | 无授权后的真实 OCR/前台服务会话，未完成相应动态文件、card/lease/soak/系统回调场景；未以源码推理判通过。 |

## 7. 证据有效性与保存

- 有效权威目录：docs/qa/evidence/D-v0.1.0/。只使用 M3 的显式序列号取证；主机 OCR 模型/虚拟环境为本地测试工具，不参与产品运行。
- 有效关键证据：03–05、08–10、12–19、22–27、29–36 及对应文本/JSON；27-timeprice-db.sqlite 是从自有测试包 run-as 读出的本地测试库（0 条历史），无真实账号数据。
- 标记 INVALID（见 evidence/D-v0.1.0/INVALID.md）：D01-first-launch.xml（uiautomator失败产物）；D02-empty-submit.*（首次不一致状态，已由干净 19 替代）；D05-overlay-denied-return.png是0字节、其 OCR 错误与 D05-denied-status.txt 为掉线环境错误，已被重连后有效的34–36替代。旧阶段结论不再适用。
- 清理/设备状态：只为自有 com.timeprice.app 和 com.timeprice.qa.fixture 安装、清数据、操作；未改其他应用数据，未改 vendor/安全系统设置。M3 重连后重新安装了固定包与夹具；不再额外交互。
- 最终建议：退回工程师先修 BUG-D-001 与补强首次授权说明（保持所有内容本地），同时由 PM 提供可正常授权上层显示的测试设备/模拟器后重新启动完整设备验收。现有证据不足以接受 v0.1.0。

