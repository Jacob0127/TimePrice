# 时价 TIMEPRICE v0.1.1 设备、权限与隐私独立回归报告（R2）

- 日期：2026-12-22（东八区）；状态：**候选未通过，不建议验收，转 v0.1.2 定向回归**。
- 固定被测包：artifacts/TimePrice-v0.1.1-debug.apk；57,167,227 字节；SHA-256 4f8f5ede1a51288b900f0774e1369ed4634da76e400ac5e06dfce3e435eb768b，实测一致。
- 候选源码提交 9c145613c75e10cec88b9ef9eb8895adae65ed38。只操作 M3 J866Z20CQ61128000087，所有 ADB 显式 -s；未操作 CMF、未改生产代码、未提交 Git。
- 证据：docs/qa/evidence/D-v0.1.1/；旧 R1 证据未改动。

## 1. 汇总

| 状态 | 数量 | 说明 |
| --- | ---: | --- |
| PASS | 26 | 安装/授权流程/真实 OCR 基本链/卡片交互/通知/迁移/静态隐私等，见逐项表。 |
| FAIL | 4 | DP-35 并列价误选；DP-43 自身页面误识别；DP-46 FLAG_SECURE 未停；DP-47 锁屏仍运行并显示悬浮层。 |
| BLOCKED | 1 | DP-45 真实购物 App 未安装。 |
| NOT_RUN | 30 | 未完成的边界、性能、清理/删除/稳定性项，不记通过。 |
| 合计 | 61 | 原设备/隐私计划口径。 |

确定的新产品缺陷 5 项：BUG-D-201（P1）、BUG-D-202（P1）、BUG-D-203（P2）、BUG-D-204（P1）、BUG-D-205（P1，锁屏隐私）。R1 的 BUG-D-001 已修复并通过真机回归。来源授权/撤销/历史新增在 v0.1.1 未做完，转 v0.1.2 R3；不将静态检查冒充运行通过。

## 2. 实际执行与主要证据

### 2.1 冻结校验、升级和静态面

- 主机哈希/大小匹配；apksigner v2 true/1 signer/Debug证书；versionCode 2/versionName0.1.1，label 时价、图标存在。权限新增 PACKAGE_USAGE_STATS，仍无 INTERNET、ACCESS_NETWORK_STATE、无障碍、存储/录音等；ScreenCaptureService exported=false、type=0x20；明文/备份false。证据 00-artifact、01-apksigner、02-permissions、03-badging、04-manifest-tree、05-manifest-key。
- M3 原 v0.1.0 上保存自有测试数据库副本（user_version1、0行），在副本插入一条明确旧测试行后放回自有包；覆盖安装 v0.1.1 Success，原 prefs/首次安装时间保留。启动后数据库 user_version=2，旧行 source_app 从旧占位更新为“来源未记录（旧版）”。证据 10-preupgrade*、13-seed*、14-v011-launch-over-old、14-migrated.sqlite、14-migration-query.txt。之后 pm clear 重新干净引导，故旧测试行未进入后续运行历史。

### 2.2 BUG-D-001 修复回归 — PASS

- 在已确认旧偏好无 permission_disclosure_accepted 的状态点击首页开关，应用内出现 AlertDialog，标题“开启自动识别前，请先了解”，正文清楚说明悬浮窗显示可拖动卡片、屏幕捕获仅系统同意后本地 OCR/内存处理不保存不上传、通知用于暂停/隐藏/停止、暂不开启仍可设置/试算；按钮“暂不开启”“了解，继续”。证据 18-disclosure-dialog.png/.txt/.json、29-disclosure-reopen*。
- 从干净状态按系统返回取消：仍首页，OCR 未开启/自动识别尚未开启/未显示；run-as 无 permission_disclosure_accepted、无 auto_recognition/等待状态，无服务/通知，焦点 MainActivity。证据27-disclosure-clean-first、27-disclosure-cancelled*、27-state-after-back-cancel。
- 再点开关仍出现说明（29）。点“了解，继续”后偏好 permission_disclosure_accepted=true、auto_recognition=true、recognition_status=WAITING_PERMISSION，系统焦点 OverlaySettingsActivity；logcat START action MANAGE_OVERLAY_PERMISSION result START_SUCCESS。证据30-confirm-focus/prefs/log。此前一次坐标误触实际命中继续，旧文件已改名19-disclosure-tap-accepted，不记作取消证据。
- 说明确认后取消截屏再重试：不再弹应用说明，直接系统共享对话框。R1 主缺陷已修复。

### 2.3 标准测试授权、MediaProjection 取消/同意、真实运行态

- M3 厂商设置页仍禁用上层显示；按 PM 授权仅在自有包执行 appops set SYSTEM_ALERT_WINDOW allow，返回 appops get=allow；pm grant POST_NOTIFICATIONS，包转储 granted=true。返回应用后出现系统 MediaProjection 同意框（31-after-appops-back.png、31-system-consent-ocr）。这是测试授权，不属应用自动行为。
- 第一次点“取消”：回到 MainActivity，auto_recognition=false、status=IDLE、message自动识别已停止，无服务/通知/投影，通知询问已置true。证据32-after-consent-cancel*、32-state-after-consent-cancel。DP-04 PASS。
- 再点开启（说明已确认）直接再次出现系统共享框（33-retry*），无应用说明重复。系统新版选择流程：初始显示“共享一个应用”，点该项(456,356)展开两个选项“共享一个应用”“共享整个屏幕”（36-after-tap-share-option*）；选择整个屏幕后说明变为“共享整个屏幕时…”，再点下一步实际启动。首次误选单应用进入 MediaProjectionAppSelectorActivity（34-after-next*），按返回取消，app显示“已取消屏幕捕获授权，没有读取屏幕”，不启动（35*）。
- 选择整个屏幕后，真实服务状态：ScreenCaptureService isForeground=true foregroundId2101 types0x20；dumpsys media_projection 有 packageName com.timeprice.app、TYPE_SCREEN_CAPTURE、virtualDisplayId3、contentToRecord RECORD_CONTENT_DISPLAY；通知记录 pkg=com.timeprice.app id2101 flags ONGOING/NO_CLEAR/FOREGROUND_SERVICE actions=3；应用窗口 type2038 APPLICATION_OVERLAY alpha0.94，overlay_attached=true。证据37-after-start*、38-running-service/projection/notification/windows、38-prefs-running。
- 隐私/本地数据补充：运行后应用私有文件只有 timeprice_preferences.xml、timeprice.db(20KB,journal)、MLKit internal prefs(instance id)、MLKit datatransport.events数据库(40KB但所有事件表0行)、profileInstalled；未发现 PNG/JPG/WebP/整屏截图/视频文件。无 INTERNET 权限，静态无网络/无障碍/外部进程调用；MLKit transport无事件可上传。证据71-final-app-files-after-stop、71-final-db-history-off-count（history_rows=0）、72-mlkit-transport-query、72-mlkit-prefs。没有因运行 OCR 产生历史（history_enabled=false）。

### 2.4 真实 OCR 与价格换算（M3 1280×800 横屏、夹具，无真实购物账号）

配置为测试时录入的月薪12000、每日8小时、双休预设21.75天（未在第二轮重填22天），所以正确时薪=68.965517…显示¥68.97，而不是22天例子的¥68.18。独立计算：680/68.9655=9.86h=591.7min→592min=9h52m，工作日1.2328→1.23；100→87min=1h27m，0.18125→0.18天；199→173min=2h53m，0.3604→0.36天。

- 正常 ¥680：启动夹具等待冷 OCR/两次确认，15秒观察时卡片显示“时价/TIMEPRICE/拖动/收起；需要工作 约9小时52分钟；商品价格￥680；个人时薪￥68.97；折算工作日约1.23个工作日；换工作日/暂停/隐藏/关闭”。偏好 active_price=680.0、active_minutes=592、status RUNNING。证据40（6秒仍确认）、41-fixture-680-after15s.png/.txt/.json、41-prefs-after15s。
- 低价 ¥100：点夹具低价按钮，7秒后真实卡片显示约1小时27分钟、商品价格￥100、时薪￥68.97、约0.18工作日；偏好100/87。证据43-low100-running*、43-low100-prefs。DP-34/44更新与换算 PASS。
- 混合干扰：到手价¥680，同时原价¥1280、运费¥12、优惠券满100元减20元、月销3000+、商品编号…；首次7秒仍确认且旧价已清空，后续偏好最终 active_price=680.0/592，未取原价/运费/券/销量/编号。证据44/45。卡片在密集页面识别确认超过约14秒，存在明显延迟体验风险，但最终正确。
- 不明确页：活动价¥199、会员价¥168同等大号显示，另有原价299；实际卡片“需要工作 约2小时53分钟；商品价格￥199；个人时薪￥68.97；折算工作日约0.36；换工作日/暂停/隐藏/关闭”，偏好 active_price199/173、active_product活动价:。未按冲突不确定处理 → BUG-D-202。证据48-conflict-running*、48-conflict-prefs。
- 动态夹具：进入显示680，因密集/确认中8秒尚未出值；点切换价格一次到¥100，12秒截图仍可能处于确认过渡，但随后偏好 active_price=100/87、active_product到手价:（50-dynamic-after-manual*、50-prefs）。其后暂停→夹具切到199→恢复，卡片最终显示¥199/2h53m/0.36工作日。只验证手动单次变化和恢复后更新，未对快速连续抖动/自动轮询做完整性能结论。
- 自身前台污染：服务刚在时价首页启动时，偏好 active_price=12000.0、active_minutes=10440、active_product=8小时、message已识别，系统截图37显示识别中，38-prefs-running记录已确认。它把工资卡“¥12000”和“8小时”当商品价/商品名 → BUG-D-201 P1。切到夹具后旧值被清空并最终更新680，说明不是永久锁死，但启动即误报是隐私/正确性风险。
- 商品名污染：真实价格确认时 active_product 为“到手价:”“活动价:”等标签，而非商品名“静音保温杯”；40/41/43/44/45/48/50的prefs均显示。 → BUG-D-203 P2（历史来源/商品名数据质量）。

### 2.5 悬浮卡真实交互 — 多项 PASS

- 换工作日：等待偏好 active_price=100/87 后只点一次卡片“换工作日”(68,296)，display_mode由work_time→work_days；卡片切换为“相当于 约0.18个工作日；商品价格￥100；个人时薪￥68.97；折算工时约1小时27分钟；按钮换工时”。证据54-after-ready-tap*及53-display-mode-pref（54是第二次脚本成功输出，首次未就绪被覆盖）。不把识别中截图无按钮误判按钮失效。
- 暂停：在已识别且卡片显示数值/按钮时点“暂停”(166,296)，卡片显示“已暂停·上次识别”保留上次100/87，按钮变“继续”；prefs status PAUSED、message识别已暂停。随后点夹具切换价格100→199，等待后卡片仍显示暂停的上次100、prefs仍PAUSED active_price100/87 → 暂停冻结 PASS。证据55-overlay-paused*、56-paused-fixture199*。
- 继续：点“继续”(166,296)，状态RUNNING并重新识别当前199，最终卡片显示约0.36工作日/商品199/工时2h53，prefs RUNNING active199/173。证据57-resumed-fixture199*。
- 拖动：已识别状态从标题拖动区(322,40)滑到(900,120)，卡片移动到屏幕右侧新位置，prefs overlay_x=584 overlay_y=80；卡片重新确认后仍在移动位置显示。证据58-after-drag.png/.txt/.json及prefs输出。未做四角极限/旋转边界。
- 收起/展开：在新位置点“收起”(964,120)，折叠卡仅显示“时价/TIMEPRICE拖动/展开；相当于约0.36个工作日”，不显示价格/时薪等明细；点“展开”(822,122)恢复完整态。证据59-overlay-collapsed*、60-re-expanded.png。
- 隐藏/恢复：在新位置等就绪后点“隐藏”(845,375)，卡片从屏幕消失，prefs status RUNNING、overlay_hidden=true、overlay_attached=true、message悬浮窗已隐藏后台服务继续运行。通知栏真实显示“时价正在运行；悬浮窗已隐藏·服务继续运行；暂停/显示卡片/停止”。点通知“显示卡片”(253,288)后prefs overlay_hidden=false、attached=true，通知动作变“暂停/隐藏/停止”。证据61-overlay-hidden*、62-notification-shade*、63-after-notification-show-card*。隐藏期间价格冻结未单独测，列残余。
- 通知暂停/继续：展开通知栏点暂停(164,288)，通知变“已暂停·点击继续恢复识别”，操作变继续/隐藏/停止，prefs PAUSED active清空。点继续后prefs RUNNING、message正在检查当前画面。证据64-notification-paused*及63后prefs。通知“停止”动作：两次坐标点击未命中，第二次后设备进入锁屏，未能确认通知停止按钮；不把该尝试记为产品失败。改用 force-stop 验证清理。
- 强制停止/资源释放：adb am force-stop com.timeprice.app 后，dumpsys activity services/media_projection/notification/window均无时价服务、投影、通知或 APPLICATION_OVERLAY；只有锁屏系统。无匹配 FATAL/ANR。证据67-after-notification-stop.png（第一次未命中后的中间图）、68-lockscreen-overlay、70-force-stop-crashscan、命令输出记录。DP-14 PASS。正常通知停止/卡片关闭未确认，转R3。

### 2.6 安全页面与锁屏 — 新缺陷

- FLAG_SECURE：恢复识别后重新打开夹具并点击“禁止截屏”进入 SecureActivity（窗口FLAG_SECURE，物理显示受保护价格¥9999）。8秒截图65只出现时价悬浮卡，未见受保护文字/¥9999；卡片“暂未识别/暂未识别到价格/请把商品售价留在屏幕内/拖动卡片避免遮挡/多个相近价格不会随意选择”，prefs RUNNING active空、message暂未识别到可靠价格、overlay_attached true；20秒后服务仍RUNNING、foreground true、MediaProjection仍virtualDisplay3，notification文本“暂未识别到可靠价格”，应用未停止也未给禁止截屏/会话终止提示，且仍在重复检查（66-second commands）。没有泄露受保护内容，但不满足 README/PRD“遇到禁止截屏页面停止识别并提示” → BUG-D-204 P1。
- 锁屏：设备锁屏后系统截图68-lockscreen-overlay.png显示PIN数字键盘，同时时价悬浮窗仍绘制在锁屏上方（时价/TIMEPRICE拖动/时价识别中/正在识别价格…）；prefs status RUNNING、overlay_attached true、message暂未识别到可靠价格，服务/投影仍活动（69-dismiss未解除；最终force-stop才清）。未观察到锁屏上泄露具体工资/价格数值，但悬浮层仍在安全锁屏上显示、服务未暂停 → BUG-D-205 P1隐私/生命周期。force-stop后资源释放。

## 3. 缺陷清单

| 编号 | 级别 | 关联 | 现象/预期 | 关键证据 |
| --- | --- | --- | --- | --- |
| BUG-D-201 | P1 | DP-43 / B02 / C07 | 在时价自身首页启动识别，OCR把工资¥12000/8小时当商品，active_price=12000, active_minutes=10440, active_product=8小时。预期自身前台不识别/不产生假价与假历史。切夹具后恢复正确。 | 37-after-start、38-prefs-running、41-prefs-after15s |
| BUG-D-202 | P1 | DP-35 / B03 | 夹具活动价¥199与会员价¥168并列，实际选199并显示2h53m/0.36天，active_product活动价:；预期无法确认实付价时UNCERTAIN/暂未识别且不写历史。 | 48-conflict-running*、48-conflict-prefs |
| BUG-D-203 | P2 | B05/历史数据质量 | 正确识别价格时active_product保存“到手价:”“活动价:”等标签，不是商品名；应提取真实商品名（夹具“静音保温杯”）或明确未知，不将价格标签当商品名。 | 41-prefs-after15s、43-low100-prefs、45-interference-after14s-prefs、48-conflict-prefs |
| BUG-D-204 | P1 | DP-46 / C08 / 隐私 | FLAG_SECURE页20秒后服务仍RUNNING/前台/投影活动并反复检查，只显示未知，不停止、不提示禁止截屏。未泄露受保护价格¥9999。预期停止采集并明确提示。 | 65-secure-after8s.png/.txt、66-secure-after20s.png、65/66 prefs及dumpsys输出 |
| BUG-D-205 | P1 | DP-47 / 锁屏隐私 | 设备锁屏后悬浮卡仍覆盖PIN键盘显示识别中，服务/投影仍RUNNING；force-stop才清。预期锁屏/不可信界面停止采集并隐藏卡片，不泄露任何薪资/工时。 | 68-lockscreen-overlay.png/.txt、锁屏时prefs/dumpsys、force-stop清理输出 |

R1 BUG-D-001：修复 PASS（2.2）。R1功能缺陷 F-PRICE等由功能测试回归；设备侧真实OCR已见干扰正价正确、冲突/商品名问题见上。F-004来源：静态权限、说明和迁移代码在；v0.1.1仅完成数据库迁移真机验证，来源授权/撤销/新历史写入留待 v0.1.2 R3。

## 4. 覆盖边界/未完成

- 真实淘宝/京东/拼多多/抖音/唯品会均未安装，DP-45 BLOCKED；所有 OCR 来自自有无权限夹具，不能冒充线上应用准确率。夹具为1280×800横屏；M3系统在期间由竖屏变横屏，应用/卡片能适配，但未做定向旋转/边界测试。
- 未完成：通知拒绝分支、运行中撤overlay、系统主动停投影回调、卡片四角/旋转/透明度、快速抖动/CPU耗电/退避量化、退出历史单删全删、应用卸载、15分钟稳定性、通知停止按钮命中、关闭按钮、真实历史写入来源。强制停止清理已证；正常停止通知待R3。
- 颜色/深色/字号多版本未测；未在真实购物App验证。DP-52/53等历史与来源相关项转v0.1.2重点。

## 5. 逐项状态

| 用例 | 状态 | 依据 |
| --- | --- | --- |
| DP-01 | PASS | v0.1.1安装/覆盖升级、冷启、包版本标签签名。 |
| DP-02 | PASS | 未授权无卡片/服务/通知。 |
| DP-03 | PASS | 系统overlay禁用→返回等待授权/未捕获；后经测试appops授权进入正常流程。 |
| DP-04 | PASS | 系统MediaProjection取消→IDLE、无服务。 |
| DP-05 | PASS | 全屏授权后真实FGS/projection/通知/卡片/OCR。 |
| DP-06 | NOT_RUN | 通知采用标准pm grant，拒绝分支未测。 |
| DP-07 | PASS | BUG-D-001回归：先说明、取消保持IDLE、确认后才继续。 |
| DP-08 | PASS | 说明确认后/取消后重试直接进系统流程。 |
| DP-09 | PASS | 同意前无采集，取消后无会话。 |
| DP-10 | NOT_RUN | 运行中撤overlay未测。 |
| DP-11 | NOT_RUN | 重授流程未完整测。 |
| DP-12 | NOT_RUN | 未通过系统停止共享控件验证onStop；锁屏未停见DP47。 |
| DP-13 | PASS | 取消后重试出现全新系统同意框。 |
| DP-14 | PASS | force-stop后服务/投影/通知/overlay均清。 |
| DP-15 | NOT_RUN | 未完整测Home/Recents划卡；后台夹具期间服务持续正常。 |
| DP-16 | NOT_RUN | 升级迁移单测见正文，未做活动服务覆盖重启全场景。 |
| DP-17 | PASS | 前台服务持续通知flags/动作真实可见。 |
| DP-18 | PASS | 通知暂停变PAUSED；悬浮暂停冻结新价。 |
| DP-19 | PASS | 通知继续变RUNNING；继续后重新识别当前值。 |
| DP-20 | NOT_RUN | 通知停止点击未命中后锁屏，改用force-stop清理。 |
| DP-21 | NOT_RUN | 卡片关闭未测。 |
| DP-22 | NOT_RUN | 暂停/隐藏后停止正常入口未测。 |
| DP-23 | NOT_RUN | FGS异常页未测。 |
| DP-24 | NOT_RUN | 未做10轮循环。 |
| DP-25 | PASS | 真实卡完整内容按21.75天配置换算正确（680→9h52/1.23，非22天例子）。 |
| DP-26 | PASS | 收起只留结果，展开恢复。 |
| DP-27 | PASS | 悬浮卡在夹具/时价前台均显示并属于com.timeprice.app overlay。 |
| DP-28 | PASS | 拖动位置0,0→584,80并保持。 |
| DP-29 | NOT_RUN | 四角极限/自动夹回未测。 |
| DP-30 | NOT_RUN | 运行态透明度滑块未测。 |
| DP-31 | PASS | 隐藏卡片消失且服务RUNNING，通知显示卡片恢复；隐藏期间价格冻结未单独测。 |
| DP-32 | PASS | 换工作日/换工时切换显示及偏好。 |
| DP-33 | NOT_RUN | 运行中改工资即时重算未测。 |
| DP-34 | PASS | 动态手动680→100→暂停后199/恢复更新；未做快速抖动量化。 |
| DP-35 | FAIL | BUG-D-202冲突误选199；无价空白页未测。 |
| DP-36 | NOT_RUN | 未定向旋转/尺寸变化。 |
| DP-37 | NOT_RUN | 未逐项验证触摸穿透/购买点击。 |
| DP-38 | PASS | 随包本地OCR真实识别¥680等，无INTERNET权限。 |
| DP-39 | NOT_RUN | 仅浅色夹具，未测深色/字号矩阵。 |
| DP-40 | NOT_RUN | 未单独测空白画面时自身卡片反馈；自身首页误报为BUG-D-201。 |
| DP-41 | NOT_RUN | 未做CPU/电量与静止OCR计数。 |
| DP-42 | NOT_RUN | 失败退避未量化。 |
| DP-43 | FAIL | 自身首页误识别12000，见BUG-D-201；切夹具后旧价清除更新。 |
| DP-44 | PASS | 680→100→干扰680→动态100/199更新最终正确；商品名污染另列BUG-D-203。 |
| DP-45 | BLOCKED | 真实购物App未安装。 |
| DP-46 | FAIL | FLAG_SECURE未泄露但20秒仍RUNNING未停未提示，BUG-D-204。 |
| DP-47 | FAIL | 锁屏仍服务RUNNING、悬浮层覆盖PIN键盘，BUG-D-205。 |
| DP-48 | PASS | v0.1.1权限/组件/签名静态检查；debug工具组件观察沿用R1 OBS-D-01。 |
| DP-49 | PASS | 无INTERNET等权限、源码无网络/无障碍/外部进程路径；MLKit transport DB事件0，仅本地SDK实例id。 |
| DP-50 | PASS | 运行后应用目录无图片/视频/截图文件；仅prefs、历史DB、MLKit空事件DB等。 |
| DP-51 | NOT_RUN | 未注入canary检查全日志/历史。 |
| DP-52 | NOT_RUN | 已证history_enabled=false且history_rows=0；开启后新增/关闭停写未在v0.1.1完成，转R3。 |
| DP-53 | NOT_RUN | 逐条/全删未测。 |
| DP-54 | NOT_RUN | 正常停止按钮未命中；force-stop清理见DP14。 |
| DP-55 | NOT_RUN | 未卸载重装清理测试。 |
| DP-56 | NOT_RUN | 未做快速切页/前后台压力。 |
| DP-57 | NOT_RUN | 未做15分钟持续运行。 |
| DP-58 | PASS | 应用无网络权限，实际OCR换算离线运行正常。 |
| DP-59 | NOT_RUN | 系统框取消/重试已测，未测提示中Home等。 |
| DP-60 | NOT_RUN | 未做Activity回收重建。 |
| DP-61 | NOT_RUN | 仅局部操作logcat未见FATAL/ANR，未做全轮聚合。 |

## 6. 验收建议

v0.1.1 在真实 M3 上已跑通核心正价 OCR→服务/通知/悬浮卡→换算→暂停恢复/拖动/隐藏等，但 P1 新缺陷 BUG-D-201/202/204/205 与数据污染 BUG-D-203 未清，不能验收。建议冻结后仅针对修复重新回归：自身前台不产生假价、冲突UNCERTAIN不写历史、商品名正确；FLAG_SECURE应停止/提示；锁屏应暂停/隐藏；同时补通知停止、来源授权/撤销/历史新增删除。v0.1.2 R3 优先验证这些，未重测项继续如实NOT_RUN。

