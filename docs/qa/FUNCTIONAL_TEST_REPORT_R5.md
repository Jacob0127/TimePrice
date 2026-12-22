# TimePrice 功能验收回归报告 R5（v0.1.4 最终候选收尾）

- 负责人：独立功能测试
- 候选：D:\ideaCode\TimePrice\artifacts\TimePrice-v0.1.4-debug.apk
- 大小 / SHA-256：57,072,430字节 / 4ecc8d56b77228507a677cf9a438666e3a5b20f3c58512e659d61ae5e818513a（前后重算一致）
- 源码提交：5182445d7fa7eb6dba424805139d89113d671bea；交付提交：d94d78750aea14e367e07f69ec0326789dbdd4f1；main=origin/main
- 证据：docs/qa/evidence/F-v0.1.4/；未修改生产/旧报告/旧证据，未提交Git，大型重建中间物已清理。
- 本轮未操作真机；真实ML Kit最终商品名、授权、锁屏、受保护页面与历史落库由设备同事R5验证。

## 1. 最终功能建议

功能侧回归通过，建议进入最终项目验收/交付评审。本轮候选可独立验证的构建、计算、解析、历史门控、真实OCR夹具、新增商品名布局逻辑均实际通过，未发现新的开放功能缺陷；BUG-F-001..009的已定义复现全部关闭（BUG-F-004为源码静态关闭、真实授权/历史由设备R5交叉）。

- 独立clean重建APK与交付字节完全一致：57,072,430字节、4ecc8d56…e818513a。
- 工程师74项JUnit全通过；独立FunctionalHarness44/44、AdversarialProbe全部符合、RegressionProbeR2 80/80、R3FixtureProbe8/8、R4StateProbe16/16、新增R5ProductNameProbe5/5。
- 版本5 / 0.1.4，签名有效，权限与v0.1.3一致无新增、无INTERNET。

## 2. 固定包、签名、权限与独立重建

证据：hash-size.txt、apksigner-verify.txt、aapt2-badging.txt、aapt2-permissions.txt、aapt2-manifest-tree.txt、isolated-rebuild-test.log、junit-summary.txt、rebuild-hash.txt、static-review.txt、apk-content-markers.txt、source-trace.txt。

- apksigner Verifies，v2=true，1个Android Debug RSA2048签名者，证书SHA-256 a17a5fbc…327285，与前候选相同。
- aapt2：com.timeprice.app，versionCode5，versionName0.1.4，targetSdk36，label时价，launcher MainActivity；542归档条目。
- 权限：SYSTEM_ALERT_WINDOW、FOREGROUND_SERVICE、FOREGROUND_SERVICE_MEDIA_PROJECTION、POST_NOTIFICATIONS、PACKAGE_USAGE_STATS、AndroidX动态接收器内部权限；无INTERNET/ACCESS_NETWORK_STATE/存储/通讯录/录音，较v0.1.3无新增。
- git archive 5182445导出54文件到全新docs/qa/verification/rebuild-R5-5182445；原工具链JDK21、ANDROID_HOME D:\SDK、Gradle wrapper执行:app:testDebugUnitTest :app:assembleDebug --offline --no-daemon；44任务实际执行，BUILD SUCCESSFUL约1分11秒。
- 重建APK 57,072,430字节，SHA-256 4ecc8d56b77228507a677cf9a438666e3a5b20f3c58512e659d61ae5e818513a，与冻结交付包完全一致；独立确认可复现。
- 工程师JUnit74项、0失败、0跳过：SettingsValidator5、WorkTimeCalculator7、HistoryWriteGate4、PriceDebouncer4、PriceParserRegressionR1 7、PriceParserRegressionR2 16、PriceParserRegressionR4ProductNameTest 7、PriceParser11、LockStateTracker2、LumaChangeDetector5、OwnAppVisibility1、ProtectedFrameDetector5。自测不替代独立夹具。

## 3. 独立夹具实际结果（链接隔离重建产物）

| 夹具 | 结果 | 说明 |
| --- | --- | --- |
| FunctionalHarness（原样） | 44/44 PASS，退出0 | 工资、校验、显示边界、去抖、性能与原价格缺陷保持 |
| AdversarialProbe（原样） | 全部符合预期，退出0 | 原负向/畸形/冲突回归保持 |
| RegressionProbeR2（原样） | 80/80 PASS，退出0 | 合法金额、优惠语义、原价限定语、ASCII标点与多候选保持 |
| R3FixtureProbe（原样） | 8/8 PASS，退出0 | 1280×800真实41/45仍PRICE680+静音保温杯；48 UNCERTAIN/null；会员168、显式名、原价+到手价680保持 |
| R4StateProbe（原样） | 16/16 PASS，退出0 | HistoryWriteGate、LockStateTracker、ProtectedFrameDetector、Luma majorPageChange保持 |
| R5ProductNameProbe（新增独立） | 5/5 PASS，退出0 | 同行拆块/前导冒号重建、下方误读控件排除、上方显式名胜出、极近同行普通标题可用 |

R5ProductNameProbe实际输出：

- 显式标签“商品名称：”与值“静音保温杯”同行拆为两块→PRICE680、productName静音保温杯。
- 值带前导冒号空格“：  静音保温杯”→清理后静音保温杯。
- 价格下方控件误读“低价高品/混合千扰”以及价格下方显式名称→PRICE680、productName=null，不误取控件。
- 上方显式名称+下方误读噪声→静音保温杯优先。
- 价格极近同行普通标题“静音保温杯”→仍可作productName。

## 4. 新增商品名回归逻辑审阅

- PriceParserRegressionR4ProductNameTest 7项均真实存在并在隔离重建中通过：同行拆块重建、相邻下一行重建、前导冒号清理、价格下方控件排除、上方显式名胜出下方误读、价格下方显式标签排除、极近同行普通标题保留。断言均同时核对PRICE680/期望商品名或null，覆盖正向与反向；没有把失败预期写成通过。独立R5探针采用另行编写的输入验证了同一关键行为，而不是只引用工程师测试。
- 源码实现：explicitProductName整串匹配；仅标签块由reconstructExplicitName从同行右侧或紧邻下一行重建；cleanProductValue清冒号/点/空白；isNamePositionAllowed限制候选只在价格明显上方或极近同行，价格下方控件/场景标签不再作为普通商品名；噪声词补充OCR误读变体。
- 范围边界：布局启发式基于已验证的1280×800真实夹具与相关合理布局，不保证任意电商页面排版都能得到商品名；设备同事正在用真实ML Kit做最终产品名验证，功能探针通过不替代该真机结论。

## 5. APK实际进入确认

- 隔离重建与交付APK哈希/大小完全一致，编译产物与交付二进制相同。
- APK dex标记检出PriceParser及reconstructExplicitName、isNamePositionAllowed、cleanProductValue、explicitProductLabelOnly；HistoryWriteGate、ProtectedFrameDetector、LockStateTracker也仍在包内；未检出旧“当前屏幕”、fakeocr/FakeOcr。
- 生产源扫描无假OcrEngine、固定输出价格或旧来源占位；3bb79df→5182445仅版本、PriceParser商品名布局及新增7项测试；5182445→d94d787生产app/构建配置无差异，交付仅文档/artifact/QA记录。见static-review.txt、apk-content-markers.txt、source-trace.txt。

## 6. 缺陷最终状态

| 缺陷 | 最终状态 | 说明 |
| --- | --- | --- |
| BUG-F-001 P1 负向后缀误杀主价 | 已关闭 | 原独立与扩展回归保持 |
| BUG-F-002 P1 优惠/负号金额当正价 | 已关闭 | 原复现及优惠语义变体全部拒绝 |
| BUG-F-003 P2 畸形token前缀截断 | 已关闭 | 严格非法值拒绝，合法金额保留 |
| BUG-F-004 P2 历史来源占位 | 源码静态通过；设备R5交叉 | 真实AppOps+UsageStats+PackageManager，仅确认+历史开启写入前查询，未授权明确来源未授权；设备R2已证实旧库迁移，R5实际授权/撤销/落库由设备报告最终确认 |
| BUG-F-005 P1 优惠语义变体漏拦 | 已关闭 | RegressionProbeR2 80/80 |
| BUG-F-006 P2 原价只需限定语 | 已关闭 | RegressionProbeR2 80/80 |
| BUG-F-007 P2 ASCII逗号误拒主价 | 已关闭 | RegressionProbeR2 80/80 |
| BUG-F-008 P2 不可字节复现 | 已关闭 | R5全新clean重建哈希/大小与交付完全一致 |
| BUG-F-009 P2 横屏真实商品名缺失 | 已关闭 | R3真实41/45/显式会员名继续8/8；R5拆块/误读控件独立5/5 |

功能侧无新开放缺陷。R4设备发现的ML Kit拆块/误读控件问题由本轮布局与显式标签重建针对性修复；实际ML Kit R5结果待设备同事报告交叉，不在本报告写为真机PASS。

## 7. 原86项口径与范围边界

原86项计划在本轮仍为：27 PASS / 0 FAIL / 59 BLOCKED / 0 NOT_RUN（F-CALC纯领域1、F-PRICE15、F-REC纯状态4、F-APK静态/重建7为PASS；其余本轮未执行的真机/UI/授权/实时历史项仍阻塞）。专项夹具另计：FunctionalHarness44、Adversarial全符合、RegressionProbeR2 80、R3FixtureProbe8、R4StateProbe16、R5ProductNameProbe5，全部实际通过。

真实淘宝/京东/拼多多/抖音/唯品会线上App未实测；真实MediaProjection、锁屏/受保护页、UsageStats授权/撤销、历史落库与ML Kit最终输出由设备R5完成。Debug签名用于候选测试，不是商店发布包。功能侧建议通过并提交项目经理，最终用户交付需合并设备R5结论与这些范围说明。

