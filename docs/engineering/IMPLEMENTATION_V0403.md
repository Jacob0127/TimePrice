# 时价 v0.4.3 列表歧义收敛与金额行字高修复候选

- 日期：2026-12-24（东八区）。
- 性质：**工程师修复候选**；待独立功能与 M3 设备测试按固定 v0.4.3 包复验。v0.4.2 及更早固定包、哈希、报告、证据均保留不覆盖。
- 版本：0.4.3 / versionCode 12；包名 `com.timeprice.app`；minSdk 26，targetSdk 36。
- 固定候选：[artifacts/TimePrice-v0.4.3-debug.apk](../artifacts/TimePrice-v0.4.3-debug.apk)，大小 **57,238,356 字节**。
- SHA-256：**e5d456d3970d672424cca3f036a17b81f56d7d95988b964e3ac8a71b81ca58e4**。
- 校验文件：`artifacts/TimePrice-v0.4.3-debug.sha256`。
- 源码提交：`275a98f`；v0.4.2 交付提交 `d78641a` / 功能 `8586026` 保留。
- 签名：Android Debug RSA 2048；apksigner v2 通过，证书 SHA-256 `a17a5fbcd68fd9495ff1976c90890126f4d41fd9835d0023bd67fd4365327285`。
- aapt2：versionCode 12、versionName 0.4.3、minSdk 26、targetSdk 36；无 INTERNET、ACCESS_NETWORK_STATE 或存储权限。
- v0.4.2 保留：57,238,356 字节，SHA-256 `0d9124f4800baf583038865d9eaf78a625e1d2f0c869df5910f218c1b93b479e`。

## BUG-F-V043-D1-04：多商品普通“到手价”卡片不再整体歧义

### 根因

- v0.4.2 为修复分离行活动/会员竞争价，在 `strongPositive.size >= 2` 时直接判 AMBIGUOUS，未判断两个候选是否属于同一商品；两个远距“到手价：¥680 / ¥520”商品卡因此被整页置为歧义。
- `AMBIGUOUS` 的目标是同一商品存在多个相互竞争的当前售价，而不是商品列表天然有多个价格。

### 修复：同商品竞争关系图

`PriceParser.competingPositiveCandidates` 从分数最高的强正向候选出发，只合并具有同商品/同价格面板证据的连通候选：

1. 双方都有商品名：名称归一化后相同才竞争；不同商品名永远不因两个普通售价被合并，即使标签不同或分值相同。
2. 价格几何邻近：水平 gap ≤ `max(140px, 屏宽30%)` 且垂直 gap ≤ `max(140px, 屏高22%)`，视为同一价格面板/相邻布局，可构成竞争。
3. 会员角色 vs 普通售价角色：`会员价/会员专享价/VIP价/SVIP价…` 与 `活动价/到手价/券后价/现价/售价…` 即使分处上下远距离，仍视为同商品的会员/活动竞争价，覆盖 M3 的 199/168 分离行和布局分值差场景。
4. 同标签远距卡片（如两个“到手价”）无相同商品名、非邻近、非会员/活动角色对：不进入歧义池，回到既有安全评分/两帧确认；若无清晰胜者仍走原模糊规则，不放宽阈值。
5. 仍只对 `positiveEvidence && score >= MIN_SCORE` 的候选建图；原价/划线价/运费/券等负向项无法进入。

新增回归覆盖：D1-04 原坐标两卡返回 `PRICE 680` 而非 AMBIGUOUS；不同商品名即使分属到手价/会员价也不合并；同商品活动/会员及分离行仍 AMBIGUOUS；原价 299 继续排除；同一价格面板紧邻的 `到手价/券后价` 仍竞争；M3 D1-02 布局加分差场景保持 AMBIGUOUS。

## BUG-F-V043-D2：v0.4.2 真机仍只有 40–41px 墨迹的根因与修复

### M3 v0.4.2 事实

- 普通 ¥680 显示 `38:53`，墨迹高 41px（原价 55px 的 74.5%）；低价 ¥100 显示 `5:43`，高 40px（72.7%）。颜色与白底正确且无底价泄露，但未达到约55px字号/49.5px墨迹的目标。

### 根因一：金额行 OCR padding 被误判为标签屏障

- `inlineRowBlockers` 只要 `priceLine.left/right` 比字符级 amount 框宽 2px，就把两侧差值当作“标签保护段”。ML Kit 的币值行本身常比字符框多出空白 padding；于是左右都被伪屏障挡住，`InlineRowSpaceAnalyzer` 得到零扩展，覆盖仍只有约170px。
- 修复为纯领域 `InlineCoverBlockerPolicy`：只有 `outcome.rawText` 真正含售价/负向标签时，带标签 OCR 行才保护非金额侧；右侧仅在 OCR 行文本确有金额之后的 trailing 内容（如“包邮”）时保护。只有 `¥680/¥100` 的 padded 行不再产生屏障，标签仍是独立行/独立块时只由真实同排块阻拦。
- 为防扩到标签/邻元素，仍保留：同行其它 OCR 块屏障、`InlineRowSpaceAnalyzer` 的逐列背景连续性/86% 同色条件、遇到卡片边框或任何前景立即停止、渐变/低置信不扩展。M3 原始未覆盖截图的金额行约 x400–860 为连续白底，足够提供目标宽度；最终真机效果待 QA v0.4.3 量测。

### 根因二：H:MM 使用数字墨迹高度却沿用了 CJK 比例

- v0.4.2 只按 CJK 墨迹/字号 `0.90` 校准；但 `38:53/5:43` 由数字和冒号组成，M3 上同类数字墨迹约为字号的 `0.72`。即使字号55px，H:MM 仍只有40–41px，策略却误以为能到49.5px并优先退回 H:MM。
- 修复：`InlineTextLayoutPolicy` 明确分离 `CJK_INK_HEIGHT_RATIO=0.90` 与 `DIGIT_INK_HEIGHT_RATIO=0.72`。完整 `时/分` 目标仍约55px；H:MM 只在空间不足时最后降级，其候选字号按 `preferred * 0.90 / 0.72` 放大并按 cover 高度封顶。即使最坏只能落在旧169px框，H:MM 字号约63.5px、预期墨迹约45.7px（约83%原价，高于80%）；正常 M3 行在 blocker 修复后应走完整 `38时53分/5时43分`，字号55px、预期墨迹49.5px（90%）。
- 极小框仍按可读字号下限水平压缩，不越框、不截断；H:MM 不会替换状态球/详情中的完整中文。

## 验证结果

- 本地完整 JUnit：**187 tests，0 failures，0 errors，0 skipped**（v0.4.2 的182项全保留，新增5项）。
- QA v0.4.2 原始 `IndependentV042Probe`：**17 PASS / 0 FAIL**，其中 `D1-04-list-two-ordinary-labeled-cards-not-blanket-ambiguous` 已由 FAIL 转 PASS。
- QA v0.4.0 原始 `IndependentV040Probe`：**37 PASS / 0 FAIL**，V04b/V08/T03 等历史修复保持。
- 新增 `InlineVisualMatchingTest.paddedCurrencyOnlyLineDoesNotBlockRowButInlineLabelStillProtectsLabelSide`：带 padding 的纯币值行可左右扩展；同行标签行左侧受保护而右侧可扩展；真正 trailing 文本仍阻挡右侧。
- `AmbiguousPriceStateTest` 新增4项：D1-04 原坐标两卡、不同商品名、同商品活动/会员、紧密不同标签价格面板。
- 从 `275a98f` 的 `git archive --format=zip` 在全新目录 A/B 分别运行 `:app:testDebugUnitTest :app:assembleDebug --offline --no-daemon --console=plain`：
  - A：BUILD SUCCESSFUL（1m44s，44 tasks executed），187 tests / 0 failures，APK 57,238,356 字节，SHA-256 `e5d456d3970d672424cca3f036a17b81f56d7d95988b964e3ac8a71b81ca58e4`。
  - B：BUILD SUCCESSFUL（1m21s，44 tasks executed），187 tests / 0 failures，APK 大小与 SHA-256 与 A 完全一致。
- 固定 APK 从 A 复制；apksigner v2 通过；aapt2 为 `com.timeprice.app`、versionCode 12、versionName 0.4.3，无网络/存储权限。

## 真机与验收状态

- 本轮工程师未操作任何设备；独立功能与 M3 设备测试需按本固定包复测。
- M3 v0.4.3 重点验收：普通/低价原位应优先显示完整 `38时53分/5时43分`，可见墨迹目标约49px（至少达到原价80%）；若真实页面仍退回 H:MM，其墨迹也应≥80%且无溢出；列表多个普通到手价不整体歧义，而同商品活动/会员价仍稳定 AMBIGUOUS。
- 若 M3 实际行空间仍因其它真实 OCR bounds/控件背景未能进入 cover，应以固定包 style-metrics 与 OCR 坐标继续定位；本文件不把 JVM/标定预期当作真机视觉通过。
