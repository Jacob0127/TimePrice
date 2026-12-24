# 时价 v0.4.2 独立功能回归报告

- 固定候选：artifacts/TimePrice-v0.4.2-debug.apk，57,238,356 字节，SHA-256 0d9124f4800baf583038865d9eaf78a625e1d2f0c869df5910f218c1b93b479e。
- 功能源码：8586026；交付：d78641a；证据：docs/qa/evidence/F-v0.4.2/。
- 范围：制品与领域独立回归；M3 真机视觉/低价/生命周期由 qa_device_v040 负责，仅交叉引用其进行中证据，不把 JVM 当作真机观感。

## 1. 结论

**制品可复现、182项 JUnit、旧37项探针、D1测试夹具分离行歧义、D2行空间/字高/H:MM策略及D3静态状态门控均通过；但新增多正向标签规则过宽，会把两个分属不同商品的普通列表卡片强制升级为 AMBIGUOUS。建议 v0.4.2 暂不直接最终签收，需工程师收紧列表页候选作用域或确认产品口径后出修复候选；其余 D1/D2/D3 目标请继续以 M3 固定包实测闭合。**

独立 v0.4.2 探针共 **17项：16 PASS / 1 FAIL**。失败是可稳定复现的列表页误升级，不是 flaky。

## 2. 制品与隔离构建

| 检查 | 结果 |
| --- | --- |
| APK hash/大小 | PASS：57,238,356 bytes，SHA-256 与固定值一致 |
| 版本/签名 | PASS：com.timeprice.app 0.4.2 / versionCode 11；v2 true，1 Android Debug RSA signer，证书 a17a5fb…285 |
| 权限/结构 | PASS：与 v0.4.1 权限完全一致；无 INTERNET/ACCESS_NETWORK_STATE/外部存储；544 entries 未见 fixture/test APK/dex/json/txt/screenshot/debug-test 标记 |
| 隔离 clean build | PASS：git archive 8586026 全新目录离线 testDebugUnitTest+assembleDebug；BUILD SUCCESSFUL in 1m31s，44 tasks executed |
| JUnit | PASS：24 suites，**182 tests，0 failures，0 errors，0 skipped** |
| 重建字节对照 | PASS：57,238,356 bytes，SHA-256 0d9124…479e，byte_equal=True |

证据：artifact.txt、aapt2-badging/permissions.txt、apksigner-verify.txt、clean-build-8586026.log、junit-summary.txt、clean-rebuild-hash.txt、apk-entries/marker-scan.txt。

## 3. 原回归

- 旧 probes 对 8586026 clean classes：FunctionalHarness 44/44、RegressionProbeR2 80/80、R3FixtureProbe 8/8、R4StateProbe 16/16、R5ProductNameProbe 5/5、R6FeatureProbe 17/17，全部 exit0；AdversarialProbe exit0。
- v0.4.0 原始 IndependentV040Probe（37项）原样重跑：**37 PASS / 0 FAIL**；亮红 #FF5000、低对比4.5、极窄拟合修复保持。

## 4. V040-D1 正反例

独立源码 IndependentV042Probe.java，输出 independent-v042-probe-output.txt：

- **D1-01 分离行夹具 PASS**：活动价标签[498,245..746,320]+￥199[556,341..721,404]、会员价标签[493,449..750,531]+￥168[554,552..725,618]、原价￥299[431,671..617,711]（1280×800）得到 UNCERTAIN/AMBIGUOUS、price=null；候选199/168，label为活动价/会员价，bounds分别对应金额块，299排除，reason列出两项且无法确定实付价。
- **D1-02 分值差 PASS**：带商品名/居中的活动价199与靠边的会员价168即使布局分值差扩大，仍输出两候选 AMBIGUOUS，不被最高分抢选。
- **D1-03 混合列表负例 PASS**：一件“到手价：¥680”加另一普通裸“¥520”，仍确认680，没有被粗暴升级成歧义。
- **D1-04 列表页普通卡片 FAIL（新 P1/P2 误报）**：两件上下分隔商品，每件有自己标题与“到手价”：
  - 卡片1：静音保温杯[100,120..500,170] + 到手价：¥680[100,200..400,260]
  - 卡片2：商品二[700,1060..790,1090] + 到手价：¥520[1180,1080..1279,1140]
  - 实际仍输出 AMBIGUOUS，候选680/520，reason称多个售价。该结果由新增 strongPositive.size >= 2 → ambiguityPool 无条件触发；它没有判断候选是否同属一个商品价格组、同一卡片或同一焦点区域。v0.4.1旧评分在卡片1居中获得多处加分、卡片2靠边且无名字加分时允许PRICE680；v0.4.2把普通列表页也全部升级为歧义，命中返工要求明确禁止的过宽升级。应增加空间/商品标题/卡片分组或仅在同商品紧密竞品区比较，而不是全局只要两个正向标签即歧义。
- **D1-05 时序 PASS**：1000ms首见PENDING；1300ms第二观测但不足650ms仍PENDING；1649ms仍PENDING；1650ms第3观测且满650ms CONFIRMED。
- **D1-06 HOLD PASS**：稳定歧义后单候选1100ms返回HOLD_PRICE；持续单候选至2601ms（超过1500ms窗口）返回NONE并清状态。
- **D1-07 候选变换 PASS**：由199/168变199/188重置确认时钟，1200ms/1650ms仍PENDING，至1851ms满650ms才CONFIRMED。

## 5. V040-D2 正反例

- **D2-01/02 PASS**：原墨迹55px、cover高80 → preferredSize=55px；250px宽时保持完整“38时53分”、字号55、预测墨迹49.5px，显著高于v0.4.1真机37px；形式FULL_UNITS。
- **D2-03 PASS**：120px受限宽度时从完整中文切“38:53” H:MM，字号45.11、预估总宽120.0≤120，保高优先；无货币符号，状态球/详情仍由原完整格式负责。
- **D2-04 PASS**：极窄20px下“123时45分”与H:MM均无法提升字号，因此保留完整语义，textSize12、scale约0.3472、宽20.0；满足不越框/不截断，但极窄观感仍属真机风险。
- **D2-05/06/07 PASS**：白底行扫描右单边可扩132px且被左标签/右邻元素截停；仅左背景可扩164px；遇首个非背景竖条立即停在56px，不跨越颜色边界。
- **D2-08 PASS**：ADAPTIVE_FALLBACK和GRADIENT均不扩展，保持token-only安全块。
- **D2-09 PASS**：单边可用rowSpace(0,200)时cover从垂直框[297,17..467,83]只向右扩到536，不覆盖被阻左侧，也未超过允许上限。
- **D2-10 PASS**：1px极端几何下按比例压缩，估算宽1.0000001px≤1；几何不溢出，但极小横向比例的实际可读性必须由设备视觉判断。

## 6. V040-D3 静态状态门控与真机边界

本次 JVM 不实例化 Android WindowManager/Compose 窗口，故不对真实动效冒充通过。对固定源码的独立只读审查：

- details expanded 时 isOpaqueCoverActive() 为false但新增 isOpaqueCoverAllocated() 仍true；processFrame先判断“allocated && expanded”直接返回，不会把展开误判为撤权清记忆。
- 收起/外部点击均把 expanded=false并render；render走showLabel，showLabel在opaqueCover仍为true时调用showOpaqueLabel，不经showSideLabel，因此代码路径能立即回原位。
- 短暂 stale（accessible==null且PriceAccessibilityReader.isConnected）保留已分配opaque；新鲜空树 accessible != null && !hasExposedPrice 仍setCoverMode(false)，服务断开也不keep，符合安全降级负例。
- 证据：d3-static-trace.txt；真实连续帧无“原价+旁注”闪回仍需D-v0.4.2-m3设备报告确认。

## 7. 真机交叉引用与建议

M3 固定 v0.4.2 证据目录 docs/qa/evidence/D-v0.4.2-m3/ 在本报告完成时仍在写入。只读可见其不明确夹具时间线：680原位→切页先撤罩/清active→约2秒后 prefs消息“检测到活动价¥199、会员价¥168，无法确定实付价”，14截图OCR见“多个价格待确认”，显示D1原始夹具在真机已进入专用态；后续视觉字高与D3收起连续帧由设备同事最终报告判定，本报告不预写通过。

新功能缺陷建议编号 **BUG-F-043（P1）**：列表页两个独立普通商品卡均带正向标签时被全局升级AMBIGUOUS。建议只在同一商品/局部竞品区域或排版冲突证据成立时应用“多正向标签”规则，并加入至少以下负例：两个上下卡片各自到手价、不同卡片一正向一裸价、商品列表标题与价格邻近。修后重跑 IndependentV042Probe D1-04 及完整矩阵。
