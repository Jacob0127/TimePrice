# 时价 TIMEPRICE v0.1.5 R6 最终定向真机回归报告

- 日期：2026-12-22（东八区）；独立设备/隐私测试，向项目经理汇报。
- 固定候选：artifacts/TimePrice-v0.1.5-debug.apk；57,072,430字节；SHA-256 9f01850a4c18f10dd3163634a005dd6ab04c8f3ad7a0cea716d679f8783e04e8，实测一致。
- 源码 ce75bbff7149d577bb8fe4f83403d68967ae4035；交付 5fbcf313d72465d5d49fb22a1694be1c13ac2bb7。仅 M3 J866Z20CQ61128000087、显式-s；未碰CMF、未改生产/旧证据、未提交Git。证据 docs/qa/evidence/D-v0.1.5/。
- 结论：**R6定向验收无FAIL。BUG-D-203/F-009关闭（不再污染；干扰页精确名称，普通/低价在真实MLKit无法可靠提取时保持干净空值，符合PM允许规则）；建议项目经理验收。** 残余是普通/低价名称召回率与补全延迟，不是数据污染或功能失败。

## 1. 汇总

12项定向检查：**10 PASS、0 FAIL、2 NOT_RUN、0 BLOCKED**。核心真MLKit结果：普通¥680首次5.8秒确认，名称空、同页90.2秒仍空、DB row1保持空且仅1行；干扰¥680约4.3秒得到干净“静音保温杯”、row2正确；低价¥100真实确认100/88分钟，90秒内active_product保持空、row3为空，共3行。没有按钮名、没有“商品各祢:”标签前缀、没有重复行。

| 编号 | 验收点 | 状态 | 依据 |
| --- | --- | --- | --- |
| R6-01 | 固定哈希/大小/versionCode6 0.1.5/签名/权限/清数据安装 | PASS | 00-artifact、01-apksigner v2 true、02-permissions、03-badging、04-install/clear |
| R6-02 | 自身首页保护无回归 | PASS | 06-own-guard-prefs：RUNNING、active_price/active_product空、前台隐私保护消息，无12000 |
| R6-03 | 普通¥680真实OCR数值 | PASS | 08-normal-first-prefs：active_price680、active_minutes598、message已更新 |
| R6-04 | 普通¥680商品名安全/补全观察 | PASS（空值可接受，补全未发生） | 首次5.8秒active_product空；继续同页至90.2秒仍空；row1 product_name=''且仅1行，无脏标签/按钮 |
| R6-05 | 混合干扰¥680真实OCR数值 | PASS | 10-interference-prefs：active_price680、active_minutes598、message已更新 |
| R6-06 | 混合干扰¥680干净名称 | PASS | 约4.3秒active_product='静音保温杯'；DB row2 product_name='静音保温杯'，非按钮文字 |
| R6-07 | 低价¥100真实OCR数值 | PASS | 11-low100-prefs：active_price100.0、active_minutes88、message已更新 |
| R6-08 | 低价¥100不再标签/按钮污染 | PASS（空值可接受） | 90秒观察active_product=''；DB row3 product_name=''；未出现“商品各祢:静音保温杯”“低价高品”等 |
| R6-09 | 历史逐页一次/不重复/旧行不被改错 | PASS | DB count1→2→3；row1空680、row2静音保温杯680、row3空100；普通同页90秒仍count1；无同页重复 |
| R6-10 | D204安全页/D205锁屏运行态回归 | NOT_RUN | 本轮只定向商品名；静态diff确认v0.1.5修改集中在parser/debounce/history/service名称补全，不涉及已通过的受保护帧/锁屏状态逻辑；未冒充v0.1.5真机重跑 |
| R6-11 | D001说明/D202并列价/暂停隐藏通知/来源授权等 | NOT_RUN | v0.1.2/0.1.3/0.1.4前版真机通过，本轮按PM只做商品名与必要烟测，不重复长测 |
| R6-12 | 最终清理自有包/授权 | PASS | force-stop/pm clear后无自有服务/投影/悬浮窗，GET_USAGE_STATS=default |

## 2. 测试配置与说明

- 固定v0.1.5安装在M3，pm clear自有包；appops SYSTEM_ALERT_WINDOW allow、GET_USAGE_STATS default，pm grant POST_NOTIFICATIONS。因v0.1.5自动坐标录入全新引导未成功落库，使用run-as在自有debug包写入与前版相同的测试设置XML（月薪12000、每日8、双休覆盖22天、历史开启），随后真实启动并走应用内首次说明/系统整屏授权。此为测试夹具配置，不是产品功能通过证据；全新引导UI在前版已验证，v0.1.5 diff不含引导UI。
- M3屏幕1280×800横屏，真实ML Kit OCR、系统共享整个屏幕、前台服务/悬浮卡/数据库全部真机运行。来源保持未授权，因此新行source_app='来源未授权'。

## 3. 真MLKit逐页实测

### 3.1 普通¥680 — 安全空名，补全未在90秒内发生

- 夹具场景A清晰显示“商品名称：静音保温杯 / 到手价：¥680”。启动后首次真实确认用时5.8秒：prefs RUNNING、active_price=680.0、active_minutes=598、message已识别当前售价换算结果已更新、active_product为空。
- 立即保存首次DB：count1，row1=(id1, product_name='', price680.0, work_minutes598, source_app='来源未授权', recognized_at1797938854821)。
- 按PM要求继续同页不变轮询至90.2秒：active_product仍为空；最终DB仍count1、row1仍product_name=''，没有错误补入按钮/标签，也没有新增重复行。没有观察到“空→名原位UPDATE_NAME”成功案例；按PM规则空值可接受，记为召回/补全残余，不判FAIL。
- 证据07-fixture-launch、08-normal-first.png、08-normal-first-prefs.txt、08-normal-first-db.sqlite、09-normal-enriched.png、09-normal-enriched-prefs.txt、09-normal-enriched-db.sqlite及脚本输出FIRST_READY=True ELAPSED_SEC=5.8 / ENRICHED=False ELAPSED_SEC=90.2。

### 3.2 混合干扰¥680 — 干净名称精确成功

- 点夹具“混合干扰”，真实确认约4.3秒：active_price=680.0、active_minutes=598、message已更新、active_product='静音保温杯'。
- DB count2：row2=(id2, product_name='静音保温杯', price680.0, work_minutes598, source_app='来源未授权', recognized_at1797939022698)。row1仍保留原空名，未被错误改名；未出现“混合千扰/混合干扰/到手价:”。
- 证据10-interference.png、10-interference-prefs.txt、10-interference-db.sqlite/query、脚本输出INTERFERENCE_NAME_READY=True ELAPSED_SEC=4.3。

### 3.3 低价¥100 — 历史前缀污染消除，真实MLKit保持空名

- 重置夹具到普通页后点“低价商品”显示“商品名称：静音保温杯 / 到手价：¥100”。真实确认active_price=100.0、active_minutes88（100/68.1818=88分钟），message已更新。
- 等待至90秒：active_product=''；DB count3，新增row3=(id3, product_name='', price100.0, work_minutes88, source_app='来源未授权', recognized_at1797939117738)。未出现v0.1.4的“商品各祢:静音保温杯”，也无“低价高品/普通商品”等按钮/场景文字。按PM规则，名称无法可靠提取时为空可接受，数据无污染。
- 证据11-low100.png、11-low100-prefs.txt、11-low100-db.sqlite/query、脚本输出LOW_NAME_READY=False ELAPSED_SEC=90（脚本等待非空名超时，最终为空是允许结果）。

### 3.4 历史身份/行数总结

最终DB三行：id1空名/680/598；id2静音保温杯/680/598；id3空名/100/88。普通页停留90秒仅row1；真实干扰页新增row2；真实低价页新增row3；无同页重复、无旧行被改成另一页名称。BUG-D-206去重门控与v0.1.5名称补全没有造成膨胀或错改，保持关闭。

## 4. 缺陷最终状态与残余

| 缺陷 | 最终状态 | 说明 |
| --- | --- | --- |
| BUG-D-203 / F-009 商品名 | **关闭（按PM允许空值口径）** | v0.1.4低价标签前缀“商品各祢:”已消除；v0.1.5真实MLKit干扰页得到干净精确静音保温杯，普通/低价未可靠识别名称时保持空，历史无按钮/标签污染。残余是名称补全召回率：普通90秒未补全、低价保持空，但规则明确允许空值可接受，不构成失败。 |
| BUG-D-201 | 关闭保持 | v0.1.5真机自身首页保护再次PASS，无12000。 |
| BUG-D-202 | 关闭（前版真机通过） | v0.1.5未重跑。 |
| BUG-D-204 | 关闭（v0.1.3真机通过） | v0.1.5未重跑，静态diff未改受保护帧状态逻辑。 |
| BUG-D-205 | 关闭（v0.1.3系统onStop分支通过） | v0.1.5未重跑；保留会话分支仍为硬件/ROM覆盖边界。 |
| BUG-D-206 | 关闭 | v0.1.3 75秒及v0.1.5逐页DB count1→2→3，无重复膨胀。 |
| BUG-D-001 / F-004 | 关闭（前版真机通过） | v0.1.5说明确认正常、来源未授权写值正确；授权/撤销未重跑。 |

残余P2（非功能失败）：商品名补全在普通/低价真实MLKit帧上没有触发成功，干扰页4.3秒成功；用户会在普通/低价历史中看到泛化“识别到的商品”。数据干净且符合允许空值口径，但若后续追求历史可读性可继续提升MLKit名称召回。OCR确认延迟本次正常5.8秒、干扰4.3秒，较前版工具等待明显改善；低价90秒是等名称补全而非等价格，价格已确认100/88。

## 5. 验收建议

- **建议项目经理验收v0.1.5。** 所有已确认D/F缺陷均关闭；商品名不再出现按钮/标签前缀污染，干扰页真实精确，普通/低价空值符合PM明确规则；历史无重复，核心自身保护无回归。前版D204/D205安全隐私与D202/D206真机证据有效，v0.1.5代码变更范围未触碰这些保护逻辑。
- 验收记录需保留两项限制：普通/低价的真实名称补全召回仍不完整（空名可接受）；M3仅触发锁屏系统onStop分支，保留会话自动恢复分支未在该设备覆盖。

## 6. 清理

测试后force-stop并pm clear自有com.timeprice.app，GET_USAGE_STATS恢复default；dumpsys无自有服务/投影/悬浮窗残留。未操作其他应用、真实账号或线上购物，未上传截图，未改生产/旧证据，未提交Git。

