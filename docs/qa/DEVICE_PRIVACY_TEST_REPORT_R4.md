# 时价 TIMEPRICE v0.1.3 最终候选设备、权限与隐私回归报告（R4）

- 日期：2026-12-22（东八区）；独立设备/隐私测试，向项目经理汇报。
- 固定候选：artifacts/TimePrice-v0.1.3-debug.apk；57,072,430 字节；SHA-256 d5761619a6bcc5a18845f0be5a4d106c4ada5a0ec814d01102eb8c044082465b，实测一致。
- 源码提交 3bb79df2c76eb76afea38a0d4414699f0f1e044d；交付提交 9357a989f2e24e4d8f20afc48b165a6c24d3cad0。
- 证据：docs/qa/evidence/D-v0.1.3/；仅 M3 J866Z20CQ61128000087、显式 -s，未触碰 CMF，未改生产/旧证据，未提交Git。
- 结论：**核心安全/隐私与历史去重修复真机通过，但 BUG-D-203/F-009 商品名仍未修复，暂不建议最终签收。** v0.1.4 已由PM安排定向修复，需重新真机回归该项。

## 1. 结果汇总

定向回归 16 项：**11 PASS、1 FAIL、0 BLOCKED、4 NOT_RUN**。唯一确认未关闭缺陷为 BUG-D-203/F-009 商品名（P2，真实历史数据质量）；BUG-D-204、BUG-D-205（M3系统终止分支）、BUG-D-206 在v0.1.3真机关闭。其余 NOT_RUN 是未在 v0.1.3 重复的长项或环境未触发的分支，已注明前版通过/边界。

| 编号 | 定向验收点 | 状态 | 依据 |
| --- | --- | --- | --- |
| R4-01 | 固定哈希/版本/签名/权限/升级安装 | PASS | 00-04；v0.1.2→v0.1.3 Success，version0.1.3/code4，权限无INTERNET等新增 |
| R4-02 | BUG-D-201 自身前台保护回归 | PASS | 07；RUNNING、active空、active_product空、隐私保护文案；无12000假价 |
| R4-03 | 正常夹具¥680真实OCR数值 | PASS | 09；active_price680、active_minutes598、9h58/1.25天与¥68.18配置一致 |
| R4-04 | BUG-D-203/F-009 真实商品名 | **FAIL** | active_product='混合千扰'；历史row11 product_name='混合千扰'，不是静音保温杯 |
| R4-05 | 正常低价¥100真实OCR数值 | PASS | 11；active_price100、active_minutes88（22天配置正确）；商品名仍错误见R4-04 |
| R4-06 | BUG-D-206 静止¥680 75秒去重 | PASS | 09/10；30秒与约75秒DB均count1，仅row11，未按18秒膨胀 |
| R4-07 | 真实换到低价页仍新增一次 | PASS | 11；切¥100后DB count1→2，新增row12 price100/min88，原row11不重复 |
| R4-08 | 重新开启识别为新会话允许同页新增一次 | PASS | 15/16；重启服务并再次确认¥100新增row13一次；随后锁屏期间DB保持3 |
| R4-09 | BUG-D-204 FLAG_SECURE检测、停止、提示、释放 | PASS | 12；8秒内ERROR警示卡、无投影、通知停止原因、history保持2、无9999泄露 |
| R4-10 | BUG-D-204 ERROR持续、不自动绕过 | PASS | 13；返回正常夹具后仍ERROR、active空、无投影、通知仍停止原因 |
| R4-11 | 正常价格页不误触发受保护停止 | PASS（有限） | v0.1.3正常夹具680/100均正常RUNNING确认，未误停；空白/深色对照未测 |
| R4-12 | BUG-D-205 锁屏隐私（M3系统onStop分支） | PASS | 16；灭屏后ERROR、旧值清空、overlay_attached=false、服务/投影/window无活跃；锁屏截图无时价卡；history保持3 |
| R4-13 | 锁屏会话保留后解锁自动恢复 / 手动暂停保持 | NOT_RUN | M3在SLEEP时由系统停止MediaProjection，未触发保留会话分支；见残余 |
| R4-14 | 正常浅色空白页/深色页不误判受保护 | NOT_RUN | 本轮仅正常浅色价格页对照，未测空白/深色矩阵 |
| R4-15 | v0.1.3重复D001说明/D202并列价/暂停恢复/隐藏/通知动作 | NOT_RUN | v0.1.2已真机通过且本候选未改这些路径；R4优先未重跑，不将前版结果写成v0.1.3新实测 |
| R4-16 | v0.1.3来源授权/撤销、单删/全清 | NOT_RUN | R3/v0.1.2已通过来源授权/撤销/单删/全清；v0.1.3 R4仅重测未授权来源与去重，不冒充重复实测 |

## 2. 已确认修复

### BUG-D-201 自身前台误识别 — 关闭

v0.1.3升级启动后，服务在自身首页前台：prefs recognition_status=RUNNING、active_price空、active_minutes=-1、active_product空，message“时价在前台，已暂停识别；打开购物或测试页面后自动开始”。未产生12000/8小时。证据07-own-guard.png/.txt及prefs输出。与v0.1.2一致，无回归。

### BUG-D-206 稳定页面重复历史 — 关闭

- 开启历史、usage未授权，夹具A静态¥680。30秒查询DB：仅row11 (product_name='混合千扰', price680, work_minutes598, source_app='来源未授权')。继续停留至约75秒再次查询：仍count1，仅同一row11。未再出现v0.1.2约18秒写一条的膨胀。证据09-db-30s.sqlite/query、10-db-static-75s.sqlite/query、10-prefs-static-75s。
- 真实切到低价¥100并等待确认：DB count2，新增row12 price100/min88/source未授权；row11保持单条。证据11-db-after-low.sqlite/query、11-prefs-after-low。
- 之后重启时价服务并再次识别¥100，新增row13一次，属显式新确认会话，符合回归指引允许每新会话记一次；静止阶段没有继续膨胀。证据15/16。
- 单删/全清功能在v0.1.2 R3已真机通过；v0.1.3未重跑UI删除，列残余回归建议，不将去重修复说成删除回归失败。

### BUG-D-204 FLAG_SECURE未停止/提示 — 关闭

- 正在正常识别¥100时切到自有SecureActivity(FLAG_SECURE)。8秒截图/OCR：悬浮卡变安全警示，显示“安全保护 / 当前页面不允许截屏，已停止识别 / 检测到受保护画面，未读取任何内容 / 请切换到正常购物页面后重新开启 / 重新开启前不会继续识别”。未出现受保护¥9999或任何安全页文字。
- prefs：recognition_status=ERROR、active_price空、active_minutes=-1、active_product空、message“当前页面不允许截屏，已停止识别；请切换到正常页面后重新开启”、overlay_attached=true(警示卡)。ScreenCaptureService仍为警示前台服务但types0x20、actions=1；dumpsys media_projection无活跃package/session/virtualDisplay；无MediaProjection active投影，历史DB仍count2，未新增。
- 通知实际标题“时价已停止识别”，正文同上原因。证据12-secure-after8s.png/.txt/.json、12-db-after-secure-count、命令输出。
- 按返回回到正常夹具等待5秒：仍ERROR、active空、无投影、通知保持停止原因，未自动重启/绕过。证据13-error-persists-after-normal.txt、13-error-notification-projection.txt、13-error-on-normal-page.png。BUG-D-204关闭。

### BUG-D-205 锁屏仍运行/悬浮层覆盖 — M3实测隐私失败修复，关闭

- 重新启动正常识别，等待真实确认卡片显示active_price100/min88/product错误名；此时history_enabled=true。
- 发送标准KEYCODE_SLEEP灭屏，M3系统实际发送MediaProjection onStop（不是仅屏幕关闭仍保留会话分支）。2秒后：mWakefulness=Dozing；prefs recognition_status=ERROR、active_price空、active_minutes=-1、active_product空、message“屏幕捕获已被系统停止，请重新开启并授权”、overlay_attached=false；服务/投影/overlay窗口无活动（仅残留MainActivity noSurface系统记录），无运行通知；DB history_count=3，与锁屏前新会话已写入的一条一致，锁屏期间无新增。
- KEYCODE_WAKEUP后仍锁定，截图16-lock-screen-no-overlay.png经OCR只有系统锁屏时间/日期/USB充电信息，无任何“时价/TIMEPRICE/识别中/价格/工时”悬浮卡；prefs保持ERROR、overlay_attached=false、旧值空。证据16-after-sleep-state/system/db-count、16-lock-screen-no-overlay.png/.txt、16-after-wake-locked-prefs。
- 该路径满足回归指引#6“若系统锁屏期间已onStop走释放路径，解锁后无僵死服务/卡片、需重新授权”。M3锁屏隐私缺陷不再复现，BUG-D-205关闭（保留分支R4-13未触发说明）。

## 3. 仍未关闭缺陷

### BUG-D-203 / F-009（P2）真实 ML Kit OCR 商品名仍错误 — v0.1.3 FAIL

- 预期：横屏1280×800夹具A清晰显示“商品名称：静音保温杯”，真实确认后 active_product 与历史 product_name 应为“静音保温杯”。
- 实际：v0.1.3正常¥680确认后 prefs active_product='混合千扰'；DB row11 product_name='混合千扰'。截图09-fixture680-30s OCR同时清楚捕获：
  - 夹具标题“商品名称：静音保温杯”；
  - 卡片“需要工作 约9小时58分钟 / 商品价格￥680 / 个人时薪￥68.18 / 折算工作日约1.25个工作日”；
  - 底部按钮“普通商品、低价商品、混合干扰、不明确页、动态变化、空白页面、禁止截屏、重置夹具”。
- 切低价¥100后 active_product='低价高品'，DB row12/13 product_name='低价高品'。错误名称来自夹具价格下方控制按钮文字（混合干扰/低价商品）的OCR误读，而非商品名称行。
- 因此R2/R3“商品名污染”的原始标签问题变为误取下方按钮标签；仍污染可选历史数据，用户会看到错误商品名。证据09-fixture680-30s.png/.txt、09-db-30s-query、10、11-prefs/query、15/16。根因方向已由PM转工程师，v0.1.4需复测真实ML Kit输出，不以JVM夹具通过替代。

### 残余P2/性能与未覆盖边界

- 真实OCR确认延迟仍明显：v0.1.3正常¥680在30秒等待窗口内已确认；低价¥100切换后约35秒轮询窗口内确认。较PRD 1–2秒目标仍慢；本次未用精确帧时间戳测量，仅列D04/B06性能/耗电观察，不判功能失败。
- 未重跑：v0.1.3深色/空白页对照、保留MediaProjection会话时的锁屏自动恢复、手动暂停跨锁屏保持；M3系统在灭屏时直接onStop，后两类无法在该ROM验证，需允许投影跨锁屏的设备或明确接受M3 fallback行为。
- v0.1.3未重复验证但v0.1.2 R3已通过：D001首次说明、D202并列价UNCERTAIN、暂停/恢复/隐藏/通知动作、来源授权/撤销、单删/全清。回归建议v0.1.4至少复跑商品名/历史列表，并保留安全页/锁屏/自身保护/冲突关键烟测。

## 4. 缺陷最终状态

| 缺陷 | 级别 | v0.1.3状态 | 说明 |
| --- | --- | --- | --- |
| BUG-D-001 | P1(原) | 关闭（v0.1.2真机通过，v0.1.3未重跑） | 首次应用内说明已修 |
| BUG-D-201 | P1 | 关闭 | v0.1.3真机再次PASS，自身前台无12000/8小时 |
| BUG-D-202 | P1 | 关闭（v0.1.2真机通过，v0.1.3未重跑） | 并列价UNCERTAIN/不写历史 |
| BUG-D-203/F-009 | P2 | **开放，v0.1.3仍FAIL** | 真实OCR把下方按钮文字当商品名；需v0.1.4 |
| BUG-D-204 | P1 | 关闭 | v0.1.3真机ERROR警示/释放投影/持续停止/无泄露/不写历史 |
| BUG-D-205 | P1 | 关闭（M3 onStop释放分支） | 锁屏无悬浮卡/无活跃投影/旧值清空；保留会话恢复分支未触发 |
| BUG-D-206 | P2 | 关闭 | 静止75秒同页1条；真实新页各新增1次，无18秒膨胀 |
| F-004来源 | P2 | 关闭（v0.1.2真机通过） | v0.1.3未授权写来源未授权正常，授权/撤销未重跑 |

## 5. 验收建议

v0.1.3已经真机关闭安全页与锁屏隐私问题并解决历史重复，核心正价识别/自身屏蔽/停止释放均可用。当前唯一明确阻止“所有D/F缺陷关闭”的是 **BUG-D-203/F-009：真实历史商品名错误**。建议v0.1.4只针对该P2修复做定向回归：横屏夹具680与干扰页确认active_product及DB product_name=静音保温杯，低价页不得取按钮文字，历史列表显示正确名称；随后快速烟测安全页ERROR、锁屏释放、去重count1、自身屏蔽和冲突UNCERTAIN。若全过，本测试角色可建议PM验收；v0.1.3本身结论为**未最终通过，仅余该P2**。

## 6. 清理

M3上最终已force-stop并pm clear自有com.timeprice.app，测试服务/投影/悬浮窗无残留；appops GET_USAGE_STATS恢复default，SYSTEM_ALERT_WINDOW测试allow保留供后续自有包回归。未操作其他应用/真实账号，未上传截图，未修改生产或旧证据，未提交Git。

