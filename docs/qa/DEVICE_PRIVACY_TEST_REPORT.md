# 时价 TIMEPRICE v0.1.0 设备、权限与隐私独立测试报告

- 报告日期：2026-12-22（东八区），阶段报告。
- 独立测试角色：设备、权限与隐私测试负责人。
- 状态：**未完成，不建议项目经理当前放行验收。** 这不是产品已通过的报告，也不是全量失败报告。
- 固定候选：artifacts/TimePrice-v0.1.0-debug.apk
- 大小：57,023,187 字节（与项目经理冻结值一致）。
- SHA-256：3cd63e0c55cb852a23046a3bf5adad1373926e0d8257ace0bbcc6d5d9ee4a05c（实测一致）。
- 候选源码提交：0b05f1e74160eb952b171518207d5c7268fa0743；文档提交：773fd845d50fbcf34d0f3bd6e2d496bf2df16c19。
- 环境：只使用主设备 M3，adb 序列号 J866Z20CQ61128000087，显式 -s 执行；不用 CMF 的任何产品证据，不制作、不推断未实测项目为 PASS。

## 1. 结论摘要

| 状态 | 数量 | 说明 |
| --- | ---: | --- |
| PASS | 3 | DP-01 安装冷启；DP-02 未授权基线；DP-48 静态权限/组件/包检查。 |
| FAIL | 0 | 尚无确定的产品用例失败；无已确认 BUG-D（P0–P3 均为 0）。 |
| BLOCKED | 58 | M3 系统明确禁用“显示在其他应用上层”，随后彻底掉线；核心授权后链路无法执行。 |
| NOT_RUN | 0 | 未执行项均登记为环境阻塞而非通过。 |
| 总计 | 61 | 与 DEVICE_PRIVACY_TEST_PLAN.md 的 61 条用例一致。 |

**验收建议：不建议。** 目前只证明固定包能安装冷启、全新首开表单与工资回算路径、未授权基线及静态权限面。平台最核心的前台媒体投影、真实 OCR、工时悬浮卡及其交互、通知控制、安全页、数据不落盘与资源释放尚未在实际运行中验证。BLOCKED 不等于通过或可接受的风险。

## 2. 真实 M3 执行记录（安全且可复现）

### 2.1 固定包与环境登记 — PASS

- 哈希、大小、提交由主机实测；apksigner 验证 v2 true、1 signer、Debug RSA2048 证书；aapt2 权限清单与 badging 存证。
- 包名 com.timeprice.app，versionName 0.1.0/versionCode 1，minSdk 26/targetSdk 36；label“时价”；launcher icon res/mipmap-anydpi-v26/ic_launcher.xml。
- M3 为 coolpad M3，Android 17/API 37，fingerprint coolpad/M3/M3:17/M3.261222.0S.AL/20261221:userdebug/release-keys，物理/覆盖后显示 800×1280、density override 240，arm64-v8a。初始 Dozing+NotificationShade；仅唤醒/解锁 M3，并开启充电常亮用于测试。
- 仅清除自有 com.timeprice.app 数据后显式安装固定候选与自有 QC fixture：产品安装 Success（stream），fixture 安装 Success；fixture 在 M3 仅作为可用测试资产，其后续端到端未执行。
- 证据：docs/qa/evidence/D-v0.1.0/01-devices.txt、02-device-state.txt、03-apksigner.txt、04-permissions.txt、05-badging.txt、06-preexisting-packages.txt、07-awake.txt、08-install-product.txt、09-install-fixture.txt、10-first-launch.txt、11-manifest-tree.txt、12-manifest-security.txt。

### 2.2 UIAutomator 环境故障及替代取证

- M3 上 uiautomator dump 被系统终止：日志中可见 UiAutomation registerUiTestAutomationService 的 RemoteException，最终 shell 返回 Killed、RC:137，未生成 XML。换 /data/local/tmp、--compressed 同样失败；不是被测应用崩溃。决定不把 D01 XML 失败当产品缺陷。
- 使用 qa/device/ocr_image.py 和项目 QA 专用 qa/.ocr-venv 中本地 RapidOCR 读取 M3 的 adb exec-out screencap 截图；未上传截图，未读取真实账号。uiautomator-missing 的 D01 XML 和零字节掉线文件均为无效证据，不计入实测。

### 2.3 全新首开显示与入口 — 引导显示 PASS

- pm clear 后 run-as 列 shared_prefs 明确不存在；冷启 M3 截图显示“时价 TIMEPRICE / 先认识一下你的时间 / 关于你 / 以下都是必填项 / 计算方式：按月薪换算或直接填时薪 / 月收入 / 每天实际工作多久 / 工作制度：双休、单休、大小周、上四休三、自定义 / 提示选择排班”。
- 证据：D01-clean-start.png、D01-clean-start-ocr.txt/.json；D01-form-lower.png/.txt（滚动到首开下半部能看到“保存并开始使用”等）。这是一条可计入的支持性首开显示证据；不替代 DP-03 的授权拒绝回归。

### 2.4 空提交验证 — BLOCKED / 本次证据无效，不计 PASS 或 FAIL

- 首个试验在 M3 上曾点击保存位置后页面成了工资与排班编辑页，并出现 5000、12、大小周、23.83 等非本次干净录入值；随后正式 pm clear 重新开始时才验证 shared_prefs 不存在、界面由干净默认值驱动。该首个试验来源与状态不一致，不能作为产品的空提交结论。
- 对应 D02-empty-submit.png/.txt 标作 **INVALID，不作为 PASS/FAIL 证据**，不据此宣称“空校验通过”或“产品出错”。已清除偏差后重新干净启动，但不继续为已经过时的阶段试验投入，干净空提交需 M3 恢复或新设备回归。

### 2.5 表单手工输入、预设与覆盖、保存、首页回算 — 支持性 PASS（A01/A02/A04/A06 部分）

在正式 pm clear 后的干净首次引导，通过 M3 真实 input tap/input text，逐项录入并 OCR/偏好核对：

1. 月收入输入 12000，OCR D03-monthly-typed 捕获“月收入 ￥12000”。
2. 每日工时栏经清空后输入单个 8，OCR D03-daily-cleared 捕获“每天实际工作多久 ￥8 小时/天”。
3. 点击“双休”，下方“已选「双休」”，平均每月工作天数自动填 21.75（D03-form-lower-clean-ocr）。
4. 手工把月工作天数覆盖为 22，OCR D03-days-override 捕获“平均每月工作天数 ￥22 天/月”，仍显示已选双休。
5. 点击“保存并开始使用”，首页 OCR 显示“你的时间单价 ¥68.18 /小时”“按月薪与排班实时计算”“自动识别 未开启”“自动识别尚未开启”“悬浮卡片 未显示”。
6. run-as 读取 timeprice_preferences.xml：onboarding_complete=true；monthly_salary=12000.0；daily_hours=8.0；monthly_days=22.0；work_schedule=double_weekend；calc_mode=monthly；hourly_rate=68.18181818181819。人工核算 12000/(22*8)=68.1818 元/时，与页面/偏好一致。
- 可靠证据：D03-monthly-typed.png、D03-daily-cleared.png、D03-form-lower-clean.png/.txt/.json、D03-days-override.png/.txt、D04-home-680.png/.txt/.json、D04-prefs.txt。D03-daily-typed 是重填前含模糊 OCR 的中间图，不单独采信。
- 这只是设备准备期间的真机流程事实，不代替功能同事的完整输入/边界/历史验收。

### 2.6 未授权权限基线 — PASS（DP-02）

- M3 冷装后首页没有悬浮卡，状态为未开启/未显示。
- appops get com.timeprice.app SYSTEM_ALERT_WINDOW 返回 No operations / Default mode，未授予上层显示；dumpsys package 显示 POST_NOTIFICATIONS granted=false；FOREGROUND_SERVICE 与 MEDIA_PROJECTION 权限已声明/可授但不表示已运行服务；dumpsys activity services 未列出 ScreenCaptureService。
- D05-permission-baseline.txt、D05-permission-package.txt、D05-baseline-services.txt（空内容=未列出服务）、D04-home-680.png/.txt。
- 此时未进入系统截屏同意页，也未手动授予权限。

### 2.7 点击自动识别后的真实平台拒绝 — BLOCKED，不代表产品缺陷

- 在已知首页自动识别卡片右侧开关位置 (735,856) 点击后，焦点成为 com.android.settings/com.android.settings.Settings$OverlaySettingsActivity（D05-overlay-entry-focus.txt）；截图 OCR 显示标题“显示在其他应用的上层”，页面正文“无法使用此功能”“由于此功能会导致您的手机速度变慢，因此系统已将其关闭”（D05-overlay-settings.png、D05-overlay-settings-ocr.txt/.json）。
- 这是 M3 ROM/平台层禁用 Overlay 能力，不是时价界面绘制失败，也不等于应用绕过授权。应用确实把用户导向系统权限页；但返回后的应用状态未取得，因下一步 M3 立即从 ADB 消失。
- 无法在 M3 正常授予 overlay，因此不能完成后续“截屏同意/拒绝”、前台服务、授权会话与真实悬浮卡测试；任何用源码替代结论都只能是推理，不能记 PASS。
- 相关无效产物：D05-overlay-denied-return.png 为 0 字节，D05-overlay-denied-return-ocr.txt 是空图 OCR 异常，D05-denied-status.txt 是 device not found；全部为环境无效，不代表产品失败或通过。

### 2.8 安全/隐私静态面支持证据 — DP-48 PASS；DP-49 部分仅参考

- Manifest/aapt2：声明 SYSTEM_ALERT_WINDOW、FOREGROUND_SERVICE、FOREGROUND_SERVICE_MEDIA_PROJECTION、POST_NOTIFICATIONS 及 AndroidX 自动生成 DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION；无 INTERNET、ACCESS_NETWORK_STATE、相机、录音、读联系人/短信、存储宽权限、BIND_ACCESSIBILITY_SERVICE、UsageStats 权限。未申请消费设备隐私的敏感权限组。
- ScreenCaptureService exported=false，foregroundServiceType=0x20（mediaProjection）；应用 allowBackup=false、usesCleartextTraffic=false；debuggable=true 与 apr 的 Debug 签名相符（debug 候选）。
- 生产源码 rg：未见 java.net/javax.net/Socket/HttpURLConnection/OkHttp/HttpClient/WebView/ProcessBuilder/Runtime.exec/AccessibilityService/MediaStore/Environment.getExternal 等路径；FrameService 只对 ImageReader 的 Bitmap 在内存 copy/缩放/mask，找到的 Bitmap.createBitmap 用于帧缓冲。未有文件输出 API 命中。此类静态检索不能证明运行态绝不落盘或任何第三方库行为；DP-49/50/51 仍须真机动态验证。
- 发现 debug 构建导出组件 OBS-D-01（见下），不视为产品已确认 FAIL。

## 3. 环境故障事实（非产品缺陷）

- ENV-D-01：M3 系统 ROM 在“显示在其他应用的上层”页面直接禁用该功能。即使 app 按 README/PRD 正确请求该权限，普通用户无法在此设备通过正常 UI 启用；核心功能因此不能在 M3 上完成。建议改用允许悬浮层权限的稳定真机（或已可正常加速运行的模拟器）做完整回归；不应让工程师改生产代码去绕过 OS 权限控制。
- ENV-D-02：进入该页后 M3 的 ADB 完全消失。仅用显式 -s J866Z20CQ61128000087 重试多次均 error: device 'J866Z20CQ61128000087' not found；PM 16:49 现场核查确认当前 adb 仅剩 CMF、M3 不再可见，adb reconnect offline 无效，主机 emulator accel-check=6 且无可用 hypervisor。测试随即停止，不回退使用 CMF、不触碰其他设备。
- ENV-D-03：M3 上 uiautomator dump 的 shell 进程 Killed/RC137，AndroidRuntime 栈在 registerUiTestAutomationService；以本地 OCR+截图替代，不归因产品。
- ENV-D-04：M3 掉线导致采证命令中断，D05 两个输出文件 0 字节/内容为错误；已注明无效。首个 D02 空提交试验来源/状态不一致，标 INVALID，未参与计数。
- 清理：测试期间无真实账号登录、无真实交易；仅安装自有两个包、操作自身偏好并收集测试设备截图/日志。CMF 无本轮产品证据。

## 4. 缺陷与观察

### BUG-D

无已确认 BUG-D。当前没有可报告为产品 P0/P1/P2/P3 的确定失败。不能把设备平台禁止 overlay 或掉线算作应用缺陷；也不能因为 0 FAIL 就认为产品质量通过。

### OBS-D-01（调试包硬化观察，P3 候选，非本轮失败）

合并清单静态列出 androidx.compose.ui.tooling.PreviewActivity exported=true，以及 androidx.profileinstaller.ProfileInstallReceiver exported=true 和 MLKit/Firebase 内部组件。前两者来自 debug/测试工具链或 AndroidX 初始化依赖；当前候选明确是 debug 验收包，不发现自定义测试后门或外部读取隐私的数据路径，故不判 FAIL。正式 release 前应移除 debugImplementation tooling、核对合并清单并复查 exported/权限，确保商店包无调试工具组件。此观察需团队/项目经理确定是否跟踪，不作为本轮验收通过依据。

## 5. 逐项状态（61/61）

| 用例 | 验收点 | 状态 | 实测依据 / 阻塞原因 |
| --- | --- | --- | --- |
| DP-01 | APK 安装、版本/包名、冷启动 | PASS | M3 install Success、冷启 Status ok/COLD、包名版本与标签正确；证据 08、10、D01-clean、05。 |
| DP-02 | 未授权时未开启、无卡片/服务 | PASS | 全新首次首页显示“未开启/未显示”，基线 SYSTEM_ALERT_WINDOW Default、通知未授予、无服务/投影；证据 07-permission、D04、D05。 |
| DP-03 | 悬浮窗授权页入口与拒绝/返回 | BLOCKED | M3 系统 OverlaySettingsActivity 明示“无法使用此功能…系统已将其关闭”；点击后确实进入设置页，但返回观察前 M3 掉线，拒绝返回后的状态未验证。 |
| DP-04 | 取消/拒绝截屏授权 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-05 | 双授权后启动投影与识别 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-06 | 通知权限拒绝/授予 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-07 | 授权前用途说明 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-08 | 悬浮窗设置返回后重试 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-09 | 截屏同意前不读屏 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-10 | 运行中撤销悬浮窗 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-11 | 重新授予并新建会话 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-12 | 系统停止 MediaProjection | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-13 | Android 14+ 单次会话重新同意 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-14 | force-stop 清理与重启 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-15 | Home/Recents/划卡生命周期 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-16 | 覆盖安装/重启状态 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-17 | 前台服务持久通知 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-18 | 通知暂停冻结更新 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-19 | 通知恢复重新识别 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-20 | 通知停止并释放资源 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-21 | 卡片关闭与状态一致 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-22 | 暂停/隐藏后停止 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-23 | FGS/权限异常提示 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-24 | 10 轮启停循环不泄漏 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-25 | 展开卡真实内容 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-26 | 收起/展开 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-27 | 跨应用悬浮与返回自身 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-28 | 拖动与位置保持 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-29 | 屏幕边界约束 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-30 | 透明度视觉与持久化 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-31 | 隐藏/恢复 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-32 | 小时/工作日切换 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-33 | 修改工资即时重算 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-34 | 动态价格更新/去抖 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-35 | 不确定/无价旧值 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-36 | 旋转或尺寸变化 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-37 | 卡片触摸不穿透 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-38 | 离线随包中文 OCR 真输出 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-39 | 白/深底和字号 OCR 稳定性 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-40 | 悬浮卡自身不参与 OCR | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-41 | 静止画面跳过 OCR 与耗电 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-42 | 失败退避 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-43 | 离开价格页节电/清除旧结果 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-44 | 换商品/规格/页面更新 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-45 | 真实购物 App 端到端 | BLOCKED | M3 未安装目标真实购物 App，且当前无可用替代设备；夹具端到端也未在投影授权后执行。 |
| DP-46 | FLAG_SECURE 安全页处理 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-47 | 锁屏/灭屏不采集不泄露 | BLOCKED | 因 M3 系统禁用悬浮窗功能且随后从 ADB 消失，未取得 MediaProjection 授权/运行中会话；不能在无实测下判定。 |
| DP-48 | 权限/组件/调试静态检查 | PASS | 签名/包/清单及源码静态核查：所需权限仅 4 项且无 INTERNET；FGS mediaProjection 导出 false；明文/备份 false。debug 导出组件为 OBS-D-01。 |
| DP-49 | 无网络/无障碍/读取私库静态与运行 | BLOCKED | 静态 rg 未见网络/无障碍/外部进程 API，运行态权限与文件行为未完成，不将静态部分当整项通过。 |
| DP-50 | 截图与帧不落盘 | BLOCKED | M3 掉线且未取得授权后的真实 OCR/前后台/存储/卸载运行证据；无可用替代真机或加速模拟器。 |
| DP-51 | 日志/通知不泄露屏幕正文 | BLOCKED | M3 掉线且未取得授权后的真实 OCR/前后台/存储/卸载运行证据；无可用替代真机或加速模拟器。 |
| DP-52 | 历史默认关闭与开关 | BLOCKED | M3 掉线且未取得授权后的真实 OCR/前后台/存储/卸载运行证据；无可用替代真机或加速模拟器。 |
| DP-53 | 逐条与全部删除历史 | BLOCKED | M3 掉线且未取得授权后的真实 OCR/前后台/存储/卸载运行证据；无可用替代真机或加速模拟器。 |
| DP-54 | 停止后活跃投影/帧/触摸层释放 | BLOCKED | M3 掉线且未取得授权后的真实 OCR/前后台/存储/卸载运行证据；无可用替代真机或加速模拟器。 |
| DP-55 | 卸载清理与重装 | BLOCKED | M3 掉线且未取得授权后的真实 OCR/前后台/存储/卸载运行证据；无可用替代真机或加速模拟器。 |
| DP-56 | 快速切页和前后台稳定性 | BLOCKED | M3 掉线且未取得授权后的真实 OCR/前后台/存储/卸载运行证据；无可用替代真机或加速模拟器。 |
| DP-57 | 15 分钟持续运行 | BLOCKED | M3 掉线且未取得授权后的真实 OCR/前后台/存储/卸载运行证据；无可用替代真机或加速模拟器。 |
| DP-58 | 断网本地识别可用 | BLOCKED | M3 掉线且未取得授权后的真实 OCR/前后台/存储/卸载运行证据；无可用替代真机或加速模拟器。 |
| DP-59 | 系统同意页切后台/取消/重试 | BLOCKED | M3 掉线且未取得授权后的真实 OCR/前后台/存储/卸载运行证据；无可用替代真机或加速模拟器。 |
| DP-60 | Activity 回收重建与重入 | BLOCKED | M3 掉线且未取得授权后的真实 OCR/前后台/存储/卸载运行证据；无可用替代真机或加速模拟器。 |
| DP-61 | 聚合日志无未解释异常 | BLOCKED | M3 掉线且未取得授权后的真实 OCR/前后台/存储/卸载运行证据；无可用替代真机或加速模拟器。 |

## 6. 恢复验收需要的下一步

1. 优先提供另一台系统允许上层显示的 Android 真机（或可正常工作、已配置 accel 的模拟器），保留 M3 作为辅助静态/可安装性参考；单靠当前 M3 不能验收核心功能。
2. 在新设备登记新运行目录/序列号，仅清除自有包，安装同一 SHA 的候选和自有夹具；重新走 clean onboarding 空提交校验，然后获取正常 overlay+MediaProjection 权限。
3. 运行真机 OCR/scene A–E、自遮挡、两次去抖、暂停/隐藏/关闭、通知、强制停止、安全页、灭屏/锁屏、dumpsys 资源、run-as 文件清单与日志 canary；新设备不行仍不得把源码推理当实测。
4. 若继续 M3，需要先重新接入且重新评估其平台禁用 overlay 是否可被受控 appops 授权；不得绕过 OS 安全策略或私自更改 vendor 全局开关。若平台仍禁核心能力，则该机 BLOCKED 状态保持。
5. M3 恢复后对 D05 返回状态、干净空提交校验、通知权限取消/允许与权限异常页做最小回归，仍不能弥补单机硬件/ROM 限制下的全部真机覆盖。

## 7. 证据索引与工具

权威目录：docs/qa/evidence/D-v0.1.0/（只保留本轮 M3 测试与明确标无效的文件；见 INVALID.md）。辅助测试工具：qa/device/ocr_image.py（仅本地截图识别）；qa/.ocr-venv 为忽略入仓的本地测试环境。本报告基于实际观察到的事实；没有以代码阅读、源码内置单测或伪造数据替代未完成的真机验证。

