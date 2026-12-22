# 时价 TIMEPRICE v0.1.2 设备、权限与隐私最终定向回归报告（R3）

- 日期：2026-12-22（东八区）；角色：独立设备/隐私测试，向项目经理汇报。
- 固定候选：artifacts/TimePrice-v0.1.2-debug.apk；57,055,987 字节；SHA-256 1ed08305db7e376a6da4b8f292118c2dcae7eb633a50be687cd6e6b37cc7a0ac，实测大小/完整哈希与 PM 冻结前缀后缀一致。
- 修复提交 42613522dde7cbb1046667652d7f763a27b6aca6；交付提交 7daf85a81a22ff0a312b959940ee0fba05e743e0。证据 docs/qa/evidence/D-v0.1.2/；只使用 M3 J866Z20CQ61128000087，显式 -s；未改生产代码、旧R1/R2证据、未提交Git。

## 1. 结论

**v0.1.2 修复了两项最重要的识别 P1，并真正跑通来源授权/撤销、历史新增/删除/清空；仍不建议最终验收。** 尚有一项原定修复未完全生效（真实商品名仍为空）、一项新发现的历史重复写入，以及 FLAG_SECURE 未停止问题（PM 已说明该问题可待 v0.1.3）。

本次定向回归 17 个验收点：**12 PASS、3 FAIL、0 BLOCKED、2 NOT_RUN**。FAIL 为 R3-05商品名、R3-13历史重复、R3-14安全页。BUG-D-205锁屏未在 v0.1.2 重跑，保持 R2 开放，转 v0.1.3 回归。

## 2. 已确认修复 — PASS

### R3-01 固定包与干净环境 — PASS

- apksigner v2 true/1 Debug signer；versionCode3/versionName0.1.2，minSdk26/targetSdk36；权限仍为 SYSTEM_ALERT_WINDOW、FOREGROUND_SERVICE、FOREGROUND_SERVICE_MEDIA_PROJECTION、POST_NOTIFICATIONS、PACKAGE_USAGE_STATS、AndroidX内部权限，无INTERNET/网络状态/存储/无障碍等。证据 00-artifact、01-apksigner、02-permissions、03-badging、04-install、04-clear、05-clean-launch。
- M3 上 force-stop 旧包/夹具、install -r v0.1.2 Success、pm clear com.timeprice.app Success；沿用测试授权 appops SYSTEM_ALERT_WINDOW allow、GET_USAGE_STATS default；pm grant POST_NOTIFICATIONS。冷启进入全新引导，重新通过UI录入12000元/8小时/双休覆盖22天并保存；首页OCR时薪¥68.18，prefs monthly_salary12000、daily_hours8、monthly_days22、hourly_rate68.1818、onboarding=true。证据05/06/07。

### R3-02 R1 BUG-D-001 权限用途说明 — 保持修复 PASS

- 全新状态点击开启立即出现“开启自动识别前，请先了解”及悬浮窗/屏幕捕获本地OCR不保存不上传/通知/拒绝仍可试算全文，含“暂不开启”“了解，继续”。证据10-disclosure.png/.txt。
- 点击“了解，继续”后才进入系统MediaProjection框；应用ops allow使跳过厂商OverlaySettings UI。选择“共享整个屏幕”后服务启动。旧BUG-D-001不再复现。

### R3-03 R2 BUG-D-201 自身前台误识别 — 修复 PASS

- 服务启动后停留时价首页3秒：悬浮卡显示“隐私保护/打开购物或测试页面后开始识别”；首页状态“时价在前台，已暂停识别；打开购物或测试页面后自动开始”；服务继续RUNNING、overlay_attached=true。
- prefs active_price为空、active_minutes=-1、active_product为空、history_enabled=false；没有再把首页¥12000/8小时确认。证据13-home-own-guard.png/.txt/.json、13-prefs-own-guard.txt。
- 切到夹具后自动恢复识别；再切回时价首页，旧值清空、隐私保护文案恢复、服务仍RUNNING。证据15/16、20-back-to-own.png/.txt、20命令prefs。BUG-D-201关闭。

### R3-04 正常夹具真实 OCR 与换算 — PASS（价格/工时）

- 夹具场景A清晰“商品名称：静音保温杯 / 到手价：¥680”。v0.1.2 最终 prefs active_price=680.0、active_minutes=598、recognition_message=已识别当前售价，换算结果已更新、status RUNNING。22天×8小时配置下680÷68.1818=9.9733h→598分钟=9小时58分钟，工作日598/480=1.2458→1.25。数值正确。
- 证据14-fixture-launch、15-fixture680.png/.txt、16-fixture680-confirmed*、16 prefs输出。截图在部分时刻仍为“时价识别中”，但prefs确认后的active_price/minutes正确；未把过渡态当识别失败。R3-05商品名另列。

### R3-06 R2 BUG-D-202 并列价误选 — 修复 PASS

- 夹具场景D真实OCR文字：活动价¥199、会员价¥168、原价¥299。等待至稳定（12秒/22秒时仍“正在检查/识别中”，约37秒窗口后）最终悬浮卡显示“时价识别中/暂未识别到价格”，未见需要工作/商品价格错误工时。
- 最终prefs status RUNNING、active_price为空、active_minutes=-1、active_product为空、recognition_message=“多个价格无法确定，暂不换算”、history_enabled=false。未误选199或168，未写历史。证据17-conflict、18-conflict-after22s、19-conflict-after37s.png/.txt/.json及PREFS_AFTER37S输出。BUG-D-202关闭。

## 3. 来源授权/撤销与历史 — F-004 通过

### R3-07 默认未授权来源 — PASS

- 记录页首次显示默认关闭、空记录、使用情况访问未授权：新记录来源会明确显示“来源未授权”，不影响换算；证据21-history-off.png/.txt/.json、21 prefs。开启历史开关后 history_enabled=true。
- 正常夹具¥680在未授权 usage 下写入真实历史：id1..4 product_name为空字符串、price680、work_minutes598、source_app='来源未授权'，时间戳间隔约18秒。未出现旧占位“当前屏幕”、时价自身、猜测淘宝/京东。证据22-db-unauth-source.sqlite、22-db-unauth-source-query.txt、22 prefs。来源未授权行为 PASS；product_name空列BUG-D-203。

### R3-08 标准授权后真实来源 — PASS

- appops set com.timeprice.app GET_USAGE_STATS allow；get返回allow。仍前台夹具 com.timeprice.qa.fixture，重启夹具触发新确认识别。
- 新行 id5..8 source_app='com.timeprice.qa.fixture'（真实前台包名，Android包可见性下允许的回退），不是来源未授权/时价自身/占位。历史界面实际显示“12月22日18:05 · com.timeprice.qa.fixture”（28-clear-dialog OCR 也显示旧授权行包名）。证据23-usage-appops-get、23-db-auth-source.sqlite/query、23-history-auth.png、28 dialog OCR。F-004授权来源 PASS；UI真实商品名仍为空见BUG-D-203。

### R3-09 撤回授权后新记录 — PASS

- appops set GET_USAGE_STATS default；get返回default。等待下一确认后新行 id9 source_app='来源未授权'，此前id5..8保留真实包名，无缓存旧来源。证据24-usage-revoke-get.txt、24-db-after-revoke.sqlite/query。撤回 PASS。

### R3-10 历史默认关闭→开启、实际新增 — PASS

- 初始history_enabled false、DB0；开关→true后服务真实新增上述记录；未授权/授权/撤回各阶段来源对应正确。运行期间未发现外部截图写入历史表。测试结束关闭历史开关history_enabled=false，防止后续安全页/重复继续增长。证据21/22/23/24及29 prefs。

### R3-11 单条删除 — PASS

- 历史页展示记录卡片价格¥680、约9小时58分钟、约1.25工作日、时间/来源、删除这条。首次快速点击可能处于列表刷新未生效，稳定后再点可见“删除这条”(1188,512)后，数据库由9条变8条，ids [1..8]，仅删除最新id9，其余保留。证据25-history-list*、26-after-single-delete.png、27-db-after-delete2.sqlite/query。
- 界面来源：顶部较新未授权行显示“来源未授权”，后续授权行可见“com.timeprice.qa.fixture”；与DB对应。商品标题均显示泛化“识别到的商品”，对应BUG-D-203。

### R3-12 全部清空 — PASS

- 点击“清空”出现确认框标题“清空全部识别记录？”、正文“清空后无法恢复，不影响你的工资设置。”按钮取消/清空；点击清空后DB recognition_history count=0；monthly_salary12000、daily_hours8、monthly_days22、onboarding_complete=true保留；history_enabled仍true（测试后手动关闭为false）。证据28-clear-dialog.png/.txt、29-db-after-clear.sqlite/query、29-after-clear.png及prefs输出。全部清空 PASS。

## 4. FAIL / 新缺陷

### BUG-D-203（R2遗留，修复未完全生效）真实 OCR 商品名仍为空

- 级别建议 P2（数据完整性/历史可读性，影响原定 R2 修复验收；价格、工时、来源不受影响）。关联 R3-04/R3-05/R3-07/R3-10。
- 预期：夹具A/C等真实OCR，active_product/历史product_name为“静音保温杯”；无可信名称时为空可接受，但真实清晰“商品名称：静音保温杯”不得为空。
- 实际：v0.1.2在真实夹具680确认时 active_product为空字符串（15/16 prefs两次读取、OCR/prefs确认message已识别）；历史全部新行 product_name=''，UI只能显示泛化“识别到的商品”，未显示静音保温杯。相比v0.1.1不再把“到手价:”当名称，但工程师领域夹具预期未在真实MLKit输出上达成。证据15/16-fixture680*、22/23/24 DB query、25-history-list OCR。
- 影响：历史列表无法区分商品，数据质量修复未完成。需工程师用真实ML Kit OCR分段结果定位为何清洗后没有提取到商品名；不得以JVM夹具替代真机。

### BUG-D-206（新，P2；可选历史重复写入）

- 关联历史功能/R3-07至R3-12，严重度建议P2（可选功能，不阻断换算，但会让历史迅速膨胀、失去参考价值）。
- 实际：在夹具普通商品页完全静止、价格恒¥680时，开启历史后每隔约18秒持续新增一条完全相同的记录。DB实测 id1..9 product_name空、price680、work_minutes598，时间戳差依次约17964/17996/18022/16975/17977/18047/17949/18016ms；未授权期间id1..4来源未授权，授权后id5..8来源fixture，撤回后id9来源未授权。直到前台切回时价自身或清空才停止/删除。
- 预期：同一页面/同一价格/同一商品稳定识别不应周期性重复写入同一历史；只有真实新确认事件或价格/商品变化才新增，并应有合理冷却/去重策略（当前15秒窗口小于约18秒重复周期，等于没有实际去重）。
- 证据22/23/24数据库完整行、25列表显示重复卡片。该问题不导致自动购买或上传，仅本机历史冗余。

### BUG-D-204（R2 P1遗留；PM确认待v0.1.3）

- v0.1.2 对FLAG_SECURE页仍未修复：打开自有SecureActivity 8秒后 prefs status RUNNING、active空、message画面有变化正在确认当前价格、overlay_attached=true；dumpsys显示ScreenCaptureService前台types0x20、MediaProjection TYPE_SCREEN_CAPTURE/virtualDisplay4仍活动；悬浮卡显示“暂未识别到价格”及通用提示，没有停止也没有禁止截屏/会话终止提示。未出现受保护¥9999，未泄露内容。
- 证据30-secure-after8s.png/.txt、30输出prefs/dumpsys。按PM指示记录为待v0.1.3，不等待本候选修复。R2的20秒持续运行证据保持参考。

### BUG-D-205（R2 P1开放，R3未重跑）

- v0.1.2未针对锁屏保护给出修复声明，R3未再故意锁屏以避免中断最终回归；R2在v0.1.1上已实测锁屏悬浮覆盖PIN、服务仍RUNNING/投影活动，缺陷保持开放待v0.1.3。不能因R3未重测而关闭。

## 5. 性能/体验观察（不另判功能FAIL）

- M3真实ML Kit首次/变化确认延迟明显：正常夹具进入后多张12–20秒截图仍是“正在识别价格…”，prefs最终已确认680/598；冲突页12/22/32秒仍在确认/检查，约37秒窗口才稳定为UNCERTAIN。工程师/PM日志另显示v0.1.1夹具确认可约63秒。设备回归可接受等待但用户体验与PRD 1–2秒目标有差距，列D04/B06性能耗电观察，建议后续以日志时间戳精确测量并优化，不用“12秒仍在确认”单独判卡死。
- 卡片在稳定页面/重新识别时多次从展开数值切回紧凑“正在识别中”，控制按钮暂时隐藏；用户操作需等prefs/视觉确认完成。未将其单独定为失败，但记录为可用性观察。

## 6. 定向验收点汇总

| 编号 | 验收点 | 状态 | 关键依据 |
| --- | --- | --- | --- |
| R3-01 | v0.1.2固定哈希/签名/权限/干净安装 | PASS | 00-05 |
| R3-02 | R1 BUG-D-001首次说明 | PASS | 10、11 |
| R3-03 | BUG-D-201自身前台屏蔽与切回清除 | PASS | 13、20 |
| R3-04 | 真实夹具680价格/工时/工作日 | PASS | 15、16 prefs（598min） |
| R3-05 | BUG-D-203真实商品名“静音保温杯” | FAIL | active_product/product_name均空 |
| R3-06 | BUG-D-202并列价UNCERTAIN | PASS | 17-19、prefs多个价格无法确定 |
| R3-07 | 来源未授权回退 | PASS | 22 DB来源未授权 |
| R3-08 | 授权后真实来源 | PASS | 23 DB com.timeprice.qa.fixture、UI |
| R3-09 | 撤回授权后来源回退 | PASS | 24 id9来源未授权 |
| R3-10 | 历史默认关闭→开启、实际新增 | PASS | 21/22-24 |
| R3-11 | 单条删除 | PASS | 26/27 count8仅删id9 |
| R3-12 | 全部清空且保留工资设置 | PASS | 28/29 count0 |
| R3-13 | 静止页面不重复写历史 | FAIL | BUG-D-206 id1..9约18s重复 |
| R3-14 | FLAG_SECURE停止并提示 | FAIL | BUG-D-204待v0.1.3 |
| R3-15 | 锁屏停止采集/隐藏悬浮层 | NOT_RUN | R2 BUG-D-205保持开放待v0.1.3 |
| R3-16 | 通知停止按钮正常释放 | NOT_RUN | R2未命中，v0.1.2未重测；force-stop释放已见R2 |
| R3-17 | force-stop最终清理/无崩溃 | PASS | 32命令服务/投影/window无输出、crashscan空；prefs残留旧状态不冒充运行 |

## 7. 验收建议

v0.1.2的自身前台屏蔽、并列价UNCERTAIN、来源授权/撤销、历史新增/删除/清空均是真实真机通过；F-004来源功能可视为通过。发布前仍应修 BUG-D-203 商品名真实提取与 BUG-D-206 重复历史写入；BUG-D-204安全页与开放BUG-D-205锁屏属于安全/隐私待修项，按PM安排进入v0.1.3。最终验收结论：**有条件未通过，需下一候选定向回归上述项；其余正价核心链在M3已实测可用。**

