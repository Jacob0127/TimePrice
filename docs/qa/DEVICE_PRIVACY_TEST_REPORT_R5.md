# 时价 TIMEPRICE v0.1.4 R5 最终定向真机回归报告

- 日期：2026-12-22（东八区）；角色：独立设备/隐私测试，向项目经理汇报。
- 固定候选：artifacts/TimePrice-v0.1.4-debug.apk；57,072,430 字节；SHA-256 4ecc8d56b77228507a677cf9a438666e3a5b20f3c58512e659d61ae5e818513a，实测大小/完整哈希一致。
- 源码 5182445d7fa7eb6dba424805139d89113d671bea；交付 d94d78750aea14e367e07f69ec0326789dbdd4f1。证据 docs/qa/evidence/D-v0.1.4/；仅 M3 J866Z20CQ61128000087，显式 -s，未碰 CMF，未改生产/旧证据，未提交Git。
- 结论：**v0.1.4 将按钮文字污染修复为真实商品名方向，但低价页真实 ML Kit 输出仍含 OCR 错读的标题标签前缀，BUG-D-203/F-009 尚未完全关闭；不建议最终验收。**

## 1. 汇总

R5 定向检查 12 项：**8 PASS、1 FAIL、3 NOT_RUN、0 BLOCKED**。唯一 FAIL 为低价页商品名精确性。因已出现残余数据污染，按PM“核心优先”要求保留证据并停止在旧候选扩展长测；未重跑项注明v0.1.3已通过。

| 编号 | 验收点 | 状态 | 依据 |
| --- | --- | --- | --- |
| R5-01 | 固定哈希/versionCode5/versionName0.1.4/签名/权限/清数据安装 | PASS | 00-artifact、01-apksigner、02-permissions、03-badging、04-install/clear；无INTERNET等新增 |
| R5-02 | 标准测试appops恢复、首次说明确认、自身首页保护 | PASS | 06-own-guard-prefs：RUNNING、active_price/active_product空、隐私保护消息，无12000 |
| R5-03 | 普通夹具¥680真实OCR数值 | PASS | 08-normal680-prefs：active_price680、active_minutes598、message已更新 |
| R5-04 | 普通¥680商品名安全 | PASS | active_product为空、DB row1 product_name为空；按PM规则MLKit未能可靠提取时null可接受，未出现按钮/标签文字 |
| R5-05 | 混合干扰¥680商品名/数值 | PASS | 09-interference-prefs-late：active_product='静音保温杯'；DB row2 product_name='静音保温杯'、price680/min598 |
| R5-06 | 低价¥100真实OCR数值 | PASS | 10-low100-prefs：active_price100、active_minutes88、message已更新 |
| R5-07 | 低价¥100商品名精确/允许空 | **FAIL** | active_product='商品各祢:静音保温杯'；DB row3 product_name='商品各祢:静音保温杯'，既非精确静音保温杯也非空 |
| R5-08 | 真实逐页确认写历史且每页一条 | PASS | DB count1普通→2干扰→3低价；row1/2/3对应三页，无重复膨胀 |
| R5-09 | 静止¥680持续45–60秒去重 | NOT_RUN | v0.1.3 R4已真机75秒count1；v0.1.4优先商品名后停止扩展 |
| R5-10 | 并列价UNCERTAIN快速烟测 | NOT_RUN | v0.1.2 R3已真机通过；v0.1.4未重跑 |
| R5-11 | FLAG_SECURE/锁屏快速烟测 | NOT_RUN | v0.1.3 R4已真机通过；v0.1.4本轮未重跑 |
| R5-12 | 最终清理自有包与授权 | PASS | force-stop/pm clear后服务/投影/window无残留，GET_USAGE_STATS default |

## 2. 真机商品名实测详情

### 2.1 测试设置

M3上安装固定v0.1.4后pm clear自有包，重新通过全新引导保存月薪12000、每日8小时、双休覆盖22天；prefs hourly_rate=68.18181818181819、monthly_days22、daily_hours8。授予测试用 SYSTEM_ALERT_WINDOW allow、POST_NOTIFICATIONS，usage access保持default（来源未授权）。全新开启服务、确认首次说明并选择系统共享整个屏幕；自身首页前台时prefs status RUNNING但active_price/active_product空、message“时价在前台，已暂停识别；打开购物或测试页面后自动开始”，BUG-D-201无回归。随后打开记录页开启历史。

### 2.2 普通¥680 — PASS（允许空名称）

- 夹具场景A显示“商品名称：静音保温杯 / 到手价：¥680”。真实ML Kit两帧确认后 prefs：recognition_status=RUNNING、active_price680、active_minutes598、message已识别当前售价换算结果已更新、active_product为空。
- DB：count1，row1=(id1, product_name='', price680.0, work_minutes598, source_app='来源未授权', recognized_at1797937250603)。未出现“到手价:”“普通商品”“QA场景控制”等控件文字。按PM本轮口径，ML Kit未能可靠提取名称时null可接受。证据07-fixture-launch、08-normal680.png、08-normal680-prefs.txt、08-normal680-db.sqlite/query。

### 2.3 混合干扰¥680 — PASS（真实名称正确）

- 点夹具“混合干扰”，实际截图09-interference.png可见页面标题“场景C·混合页面 / 商品名称：静音保温杯 / 到手价¥680 / 原价¥1280 / 运费¥12 / 优惠券满100元减20元 / 月销3000+ / 商品编号…”。悬浮卡正常显示约9小时58分钟、商品价格¥680、时薪¥68.18、约1.25工作日。
- 真实确认后prefs：RUNNING、active_price680、active_minutes598、message已更新、active_product='静音保温杯'。DB count2，新增row2=(id2, product_name='静音保温杯', price680.0, work_minutes598, source_app='来源未授权')。未再出现“混合千扰/混合干扰/到手价:/场景…”等错误名。证据09-interference.png/.txt、09-interference-prefs-late.txt、09-interference-db-late.sqlite/query。证明v0.1.4已能正确排除下方按钮并在真实MLKit干扰页得到目标名称。

### 2.4 低价¥100 — FAIL（标题标签OCR误读残留）

- 重置夹具到普通页后点击“低价商品”显示“商品名称：静音保温杯 / 到手价：¥100”。等待真实确认：RUNNING、active_price100.0、active_minutes88、message已更新；数值正确（100/68.1818=1.4667h=88min）。
- **商品名实际值**：active_product='商品各祢:静音保温杯'（ML Kit把标题标签“商品名称：”误读成“商品各祢:”，保留了冒号前缀与误读标签）。DB count3，新增row3=(id3, product_name='商品各祢:静音保温杯', price100.0, work_minutes88, source_app='来源未授权', recognized_at1797937440341)。
- 预期按PM/R4指引：active_product与历史product_name应为精确“静音保温杯”，或若MLKit把名称本身误读无法可靠确认则为空；不得出现价格下方按钮文字。实际既非精确名称也非空，而是带错读标签前缀的混合字符串；若显示在历史列表，用户会看到“商品各祢:静音保温杯”。这不是价格/工时错误，也不影响来源字段，但仍是历史商品名数据质量污染，BUG-D-203/F-009未完全修复。
- 证据10-low100.png、10-low100-prefs.txt、10-low100-db.sqlite、10-low100-db-query.txt及真实设备prefs输出。未伪造/改写OCR结果。

## 3. 缺陷最终状态

| 缺陷 | 状态 | 说明 |
| --- | --- | --- |
| BUG-D-203 / F-009 商品名 | **仍开放，部分修复** | 原“混合千扰/低价高品/到手价:”等按钮/纯标签污染已消除；干扰页真实得到精确静音保温杯，普通页安全为空。但低价页保留误读标签前缀“商品各祢:静音保温杯”，不满足精确名称或空。建议P2，继续由工程师在v0.1.5清洗/拒绝任何含冒号标签前缀或OCR误读标签的候选。 |
| BUG-D-201 自身首页 | 关闭，保持通过 | v0.1.4真机再次确认active空、隐私保护消息，无12000。 |
| BUG-D-202 并列价 | 关闭（v0.1.2 R3通过） | v0.1.4未重跑，不冒充新证据。 |
| BUG-D-204 FLAG_SECURE | 关闭（v0.1.3 R4通过） | v0.1.4未重跑；本轮无相关代码改动声明，建议最终候选保留快速烟测。 |
| BUG-D-205 锁屏 | 关闭（v0.1.3 R4系统onStop分支通过） | v0.1.4未重跑；保留会话恢复分支仍未在M3验证。 |
| BUG-D-206 重复历史 | 关闭（v0.1.3 R4 75秒通过） | v0.1.4逐页仅新增各一条（count1→2→3），未出现同页重复；长静止窗口未重复。 |
| BUG-D-001 / F-004 | 关闭（前版真机通过） | v0.1.4说明确认正常进入授权；usage default来源未授权写入正确，授权/撤销本轮未重复。 |

## 4. 建议与下一候选回归

v0.1.4证明商品名修复方向有效且不再取按钮文字，但真实ML Kit对同一标题的识别在不同页面帧会有“完全漏掉标签/正确读出/误读标签但读出值”差异。不能把领域夹具或单页成功当成全量关闭。

建议v0.1.5只做窄修：当候选名称包含冒号（全角/半角）或前缀疑似标签OCR变体时，要么仅取冒号后的可信值“静音保温杯”，要么整体返回空；不得保存“商品各祢:静音保温杯”这类混合标签。回归时真实MLKit至少覆盖普通¥680、干扰¥680、低价¥100、动态/多帧直到每页稳定，断言 active_product/history product_name ∈ {静音保温杯, 空}；同时快速烟测FLAG_SECURE、锁屏、自身屏蔽、并列价与历史去重。

**验收建议：v0.1.4不建议最终验收；仅剩BUG-D-203/F-009部分修复后的真实OCR标签前缀问题（P2）。其他核心安全/隐私/历史缺陷均已有前版真机通过证据。**

## 5. 清理

测试结束force-stop并pm clear自有com.timeprice.app，GET_USAGE_STATS恢复default；dumpsys确认无自有服务/MediaProjection/悬浮窗残留。未操作其他应用、真实账号或线上购物，未上传截图，未修改生产/旧证据，未提交Git。

