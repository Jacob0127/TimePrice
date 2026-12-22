# TimePrice 功能验收回归报告 R6（v0.1.5 最终候选收尾）

- 负责人：独立功能测试
- 候选：D:\ideaCode\TimePrice\artifacts\TimePrice-v0.1.5-debug.apk
- 大小 / SHA-256：57,072,430字节 / 9f01850a4c18f10dd3163634a005dd6ab04c8f3ad7a0cea716d679f8783e04e8（前后重算一致）
- 源码提交：ce75bbff7149d577bb8fe4f83403d68967ae4035；交付提交：5fbcf313d72465d5d49fb22a1694be1c13ac2bb7；main=origin/main
- 新证据：docs/qa/evidence/F-v0.1.5/；未修改生产/旧证据，未提交Git，大型重建中间物已清理。
- 本轮未操作真机；真实ML Kit的普通/干扰/低价最终回归、授权/锁屏/受保护页面/历史落库由设备同事R6完成。

## 1. 最终功能建议

功能侧回归通过，建议进入最终项目验收/用户交付评审。固定包可独立验证的构建、计算、价格解析、商品名清洗/补全、去抖与历史原位更新均实际通过，未发现新的开放功能缺陷。

- 独立clean重建APK与交付字节完全一致：57,072,430字节、9f01850a…3e04e8。
- 版本6 / 0.1.5，签名有效，权限与v0.1.4一致无新增、无INTERNET。
- 工程师JUnit81项全通过；独立FunctionalHarness44/44、AdversarialProbe全部符合、RegressionProbeR2 80/80、R3FixtureProbe8/8、R4StateProbe16/16、R5ProductNameProbe5/5、新增R6FeatureProbe17/17。
- BUG-F-001..009的已定义功能复现均关闭；BUG-F-004为源码静态通过，实际UsageStats授权/撤销与历史落库仍须设备R6交叉，不冒写真机PASS。

## 2. 固定包、权限与独立重建

证据：hash-size.txt、apksigner-verify.txt、aapt2-badging.txt、aapt2-permissions.txt、aapt2-manifest-tree.txt、isolated-rebuild-test.log、junit-summary.txt、rebuild-hash.txt、static-review.txt、apk-content-markers.txt、source-trace.txt。

- apksigner Verifies，v2=true，1个Android Debug RSA2048签名者，证书SHA-256 a17a5fbc…327285，与旧候选相同。
- aapt2：com.timeprice.app，versionCode6，versionName0.1.5，targetSdk36，label时价，launcher MainActivity；542归档条目。
- 权限：SYSTEM_ALERT_WINDOW、FOREGROUND_SERVICE、FOREGROUND_SERVICE_MEDIA_PROJECTION、POST_NOTIFICATIONS、PACKAGE_USAGE_STATS、AndroidX内部动态接收器权限；无INTERNET/ACCESS_NETWORK_STATE/存储/通讯录/录音，较v0.1.4无新增。
- 从git archive ce75bbf导出54文件到全新docs/qa/verification/rebuild-R6-ce75bbf；JDK21、ANDROID_HOME D:\SDK、原Gradle wrapper执行:app:testDebugUnitTest :app:assembleDebug --offline --no-daemon；44任务实际执行，BUILD SUCCESSFUL约1分14秒。
- 重建APK 57,072,430字节，SHA-256 9f01850a4c18f10dd3163634a005dd6ab04c8f3ad7a0cea716d679f8783e04e8，与交付包完全一致。
- 工程师JUnit81项、0失败、0跳过：SettingsValidator5、WorkTimeCalculator7、HistoryWriteGate7、PriceDebouncer5、PriceParserRegressionR1 7、PriceParserRegressionR2 16、PriceParserRegressionR4ProductNameTest 10、PriceParser11、LockStateTracker2、LumaChangeDetector5、OwnAppVisibility1、ProtectedFrameDetector5。工程师自测不替代独立夹具。

## 3. 独立夹具结果（链接隔离重建产物）

| 夹具 | 实际结果 | 说明 |
| --- | --- | --- |
| FunctionalHarness（原样） | 44/44 PASS，退出0 | 计算/校验/去抖/性能保持 |
| AdversarialProbe（原样） | 全部符合预期，退出0 | 原负向/畸形/冲突保持 |
| RegressionProbeR2（原样） | 80/80 PASS，退出0 | 合法金额、优惠/原价/逗号/多候选保持 |
| R3FixtureProbe（原样） | 8/8 PASS，退出0 | 真实1280×800 41/45 PRICE680+静音保温杯；48 UNCERTAIN/null；会员168/显式名/原价+到手价680保持 |
| R4StateProbe（原样） | 16/16 PASS，退出0 | 旧shouldRecord、锁屏状态、受保护帧、majorPageChange保持 |
| R5ProductNameProbe（原样） | 5/5 PASS，退出0 | 显式拆块/前导冒号/下方噪声排除/上方显式名/极近同行保持 |
| R6FeatureProbe（新增独立） | 17/17 PASS，退出0 | 标签混淆清洗、同价空名→可信名补全、不降级、原位更新动作 |

## 4. R6 新功能独立验证

证据：r6-feature-probe-output.txt、harness-compile.txt。

### 4.1 ML Kit易混标签清洗

- 同行输入“商品各祢:静音保温杯”“商品各称：静音保温杯”“商品称:静音保温杯”“商品各名称：静音保温杯”均返回PRICE680、productName=静音保温杯。
- 拆块标签“商品各祢：”“商品各称:”“商品称：”与独立值“静音保温杯”均重建为正确商品名，价格保持680。
- 反例“商品推荐:静音保温杯”不被当作商品名称标签，返回PRICE680、productName=null；证明只放宽“商品+短易混字+明确冒号”，不会把所有商品前缀都当名称。

### 4.2 PriceDebouncer同价空名到可信名

- 同价空名第一次不提交，第二次提交PRICE680、productName=null，committedKey=price:680。
- 随后可信名“静音保温杯”第一次pending、第二次提交并变为price:680|name:静音保温杯。
- 再收到空名观测：不提交、不降级、不清空已确认可信名。
- 可信名修正“静音保温杯 Pro”经两次观测可提交；新价格100即使名称为空仍可正常两次确认，不被错误拦截。

### 4.3 HistoryWriteGate原位更新与不降级

独立R6FeatureProbe实测：

- rev5 price:680 空名→INSERT；同rev同价可信名→UPDATE_NAME；重复可信名→IGNORE；随后空名→IGNORE，不降级。
- 同rev同价新可信名修正→UPDATE_NAME；重复→IGNORE。
- 新revision或新price→INSERT。
- reset后同输入→INSERT。旧shouldRecord行为仍通过R4StateProbe16/16。

源码静态：ScreenCaptureService历史开启且确认PRICE时调用decide(pageRevision,priceKey,productName)，INSERT保存activeHistoryRowId；UPDATE_NAME且id有效时调用repository.updateHistoryProductName→SQLite按id更新product_name，不新增行；IGNORE不操作。Repository忽略空名更新，Database限制名称长度。逻辑与独立探针一致，满足同价空名先落一条、可信名到达原位补全且不重复、不降级。真实SQLite/设备ML Kit行为由设备R6验证。

## 5. APK实际进入确认

- 隔离重建哈希/大小与交付完全一致，编译产物与交付二进制相同。
- APK dex标记检出HistoryWriteGate、HistoryWriteAction、UPDATE_NAME、decide、priceKeyOf、updateProductName、updateHistoryProductName及商品名称；未检出旧“当前屏幕”、fakeocr/FakeOcr。
- 生产源扫描无假OcrEngine、固定输出价格或旧来源占位。ce75bbf相对5182445仅版本、标签正则/噪声清洗、去抖身份、历史门控/数据库更新、服务集成及相应测试；ce75bbf→交付5fbcf31 app/构建配置无差异。见static-review.txt、apk-content-markers.txt、source-trace.txt。

## 6. 缺陷最终状态

| 缺陷 | 最终状态 | 说明 |
| --- | --- | --- |
| BUG-F-001 P1 负向后缀误杀主价 | 已关闭 | 原独立/扩展回归保持 |
| BUG-F-002 P1 优惠/负号金额当正价 | 已关闭 | 优惠语义扩展80/80保持 |
| BUG-F-003 P2 畸形token前缀截断 | 已关闭 | 严格非法值拒绝，合法值保留 |
| BUG-F-004 P2 历史来源占位 | 源码静态通过；设备R6交叉 | 标准AppOps+UsageStats+PackageManager，仅历史开启确认写入前查询，未授权来源未授权；实际授权/撤销/落库由设备报告最终确认 |
| BUG-F-005 P1 优惠语义变体漏拦 | 已关闭 | RegressionProbeR2 80/80 |
| BUG-F-006 P2 原价只需限定语 | 已关闭 | RegressionProbeR2 80/80 |
| BUG-F-007 P2 ASCII逗号误拒主价 | 已关闭 | RegressionProbeR2 80/80 |
| BUG-F-008 P2 不可字节复现 | 已关闭 | R6全新clean重建哈希/大小与交付完全一致 |
| BUG-F-009 P2 横屏真实商品名缺失 | 已关闭 | R3真实夹具8/8、R5独立5/5、R6混淆标签/补全17/17 |

功能侧无新开放缺陷。R5设备发现的实际ML Kit标签混淆/空名补全问题已由本轮短易混字清洗、可信名去抖补全、HistoryWriteGate原位更新针对性处理；实际ML Kit最终输出以设备R6报告为准。

## 7. 原86项口径与边界

原86项计划在本轮仍为27 PASS / 0 FAIL / 59 BLOCKED / 0 NOT_RUN（F-CALC纯领域1、F-PRICE15、F-REC纯状态4、F-APK静态/重建7为PASS；未重新操作的真机/UI/授权/实时历史项保持阻塞）。专项独立夹具全部通过：Functional44、Adversarial全符合、Regression80、R3Fixture8、R4State16、R5ProductName5、R6Feature17。

真实淘宝/京东/拼多多/抖音/唯品会线上App未实测；真实MediaProjection、锁屏/受保护页、UsageStats授权/撤销、历史落库与ML Kit最终输出由设备R6完成。Debug签名用于候选测试，不是商店发布包。功能侧建议通过并提交项目经理，最终用户交付需合并设备R6结论和范围说明。

