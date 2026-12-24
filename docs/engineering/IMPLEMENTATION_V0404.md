# 时价 v0.4.4 稳定无价恢复与窄幅字高修复候选

- 日期：2026-12-24（东八区）。
- 性质：工程师修复候选；待独立功能与 M3 设备测试按固定 v0.4.4 包复验。v0.4.3 及更早 APK、哈希、报告和证据全部保留。
- 版本：0.4.4 / versionCode 13；包名 `com.timeprice.app`；minSdk 26，targetSdk 36。
- 固定候选：[artifacts/TimePrice-v0.4.4-debug.apk](../artifacts/TimePrice-v0.4.4-debug.apk)，大小 **57,238,352 字节**。
- SHA-256：**1c9fb20c24f5a0e845d365342bcfc8dc1bd0790c48e7e1e09d1615b604ed05a3**。
- 校验文件：`artifacts/TimePrice-v0.4.4-debug.sha256`。
- 源码提交：`f1fcd42`；v0.4.3 交付 `40f1c3a` / 修复 `275a98f` 保留。
- 签名：Android Debug RSA 2048；apksigner v2 通过，证书 SHA-256 `a17a5fbcd68fd9495ff1976c90890126f4d41fd9835d0023bd67fd4365327285`。
- aapt2：versionCode 13、versionName 0.4.4、minSdk 26、targetSdk 36；无 INTERNET、ACCESS_NETWORK_STATE 或存储权限。
- v0.4.3 保留：57,238,356 字节，SHA-256 `e5d456d3970d672424cca3f036a17b81f56d7d95988b964e3ac8a71b81ca58e4`。

## V042-D4：离开歧义并滚动后，清晰单值页数秒内恢复

### 根因

- v0.4.2 在歧义页切回滚动后的普通页时，OCR 先得到两次 `NO_PRICE`；第二次提交后 `awaitingConfirmation=false`，随后同一静止画面的帧在 `change==SAME && !mustConfirm && !wantsCacheProbe` 分支直接返回，不再执行 OCR。
- 用户停在已经清楚显示 `¥680` 的滚动位置时，画面没有新变化，于是状态可无限停在“暂未识别到可靠价格”，直到滚回页顶/产生新画面变化才重新采样。根因是 **NO_PRICE 提交被当成稳定终态**，与候选缓存/坐标无关。

### 修复

1. 新增 `StablePageRetryPolicy`。稳定无价页不再永久停止 OCR，也不会永久每秒整屏 OCR；每次 `NO_PRICE` 后进入有界恢复节奏：前 3 次快速间隔 1s，之后 2s、4s、8s，封顶 12s。任何成功价格/页面切换清除退避。
2. `awaitingConfirmation` 在 `NO_PRICE` 后保持 true，`nextAllowedAt` 由策略给出；下次到点重新跑整屏 OCR，连续两次恢复到单值价格后正常原位覆盖/写状态。
3. 为满足“真实滚动应立即重读”而不在空白稳定页高频复制整屏，`onFrameAvailable` 在退避期间每 500ms 从 MediaProjection `Image` 的 RGBA plane 稀疏读取 48×72 luma 网格，不创建 Bitmap、不跑 OCR。若快速变化检测为 `CHANGED`，立即清除 `nextAllowedAt`、重置 no-price burst（`onSignificantChange`）并在当帧进入完整识别；若不变则继续省电退避。
4. 新增纯状态与服务静态回归：模拟歧义确认后切到滚动坐标变化的普通页，1500ms HOLD 后重新两次去抖确认 `¥680`；验证退避序列为 `1/1/1/2/4/8/12/12s`、显著变化重置 burst、服务包含 500ms 稀疏探测。

## V042-D2 / V043 真机 42px：窄幅 H:MM 的字体与字宽校准

### M3 v0.4.3 实测

- 普通 `¥680` 与低价 `¥100` 的 edge30 墨迹高度均约 42px（55px 原价的 76.4%），仍未过 80% 门槛；颜色 RGB(12,24,29)/白底与无底价遮挡均正确。
- v0.4.3 在可用宽约155px的 token cover 中显示普通 `38:53/5:43`；数字/冒号只有字号的约0.72墨迹高度，而原 sans-serif 字宽估计导致字号仍被宽度限制在约58px，得到42px墨迹。

### 修复

1. `InlinePriceTextFitter.widthUnits` 对时长格式 `H:MM` 改用系统 `sans-serif-condensed` 的数字/冒号字宽模型；完整 `时/分` 仍用普通 sans 模型。`OverlayController` 在计划选择 `InlineTimeForm.COLON` 时实际切换为 `Typeface.create("sans-serif-condensed", ...)`，因此估计、绘制字号和实测宽度一致。
2. H:MM 的目标字号按 `preferred * CJK_RATIO / DIGIT_RATIO` 放大并按 cover 高度封顶；同宽下 condensed 字体字号增大，M3 窄幅目标预计墨迹约48px（80%+，接近49px目标）。正常有安全背景空间时仍优先完整 `38时53分/5时43分`（约55px字号/49.5px目标）。
3. 实际 Paint `measureText` 继续逐次收紧水平比例，若厂商 condensed 字宽略有差异也只向更窄方向修正，绝不越出 cover；极小框仍安全压缩。
4. 增加低侵入日志 `TimePriceOverlay: inline layout ink=... degraded=... row=... cover=... form=... size=... scale=...`，供后续真机若有偏差时直接读取实际字号/cover/rowSpace，不记录价格文本或像素。

## 验证结果

- 完整 JUnit：**190 tests，0 failures，0 errors，0 skipped**（v0.4.3 的187项全保留，新增3项稳定恢复测试）。
- QA `IndependentV043Probe`：**12 PASS / 0 FAIL**（含 V043-06～08 blocker 与 V043-10 H:MM；V043-11 在当前源码/编译类复跑通过）。
- QA `IndependentV042Probe`：**17 PASS / 0 FAIL**。
- QA `IndependentV040Probe`：**37 PASS / 0 FAIL**。
- 从 `f1fcd42` 的 `git archive --format=zip` 在全新目录 A/B 分别运行 `:app:testDebugUnitTest :app:assembleDebug --offline --no-daemon --console=plain`：
  - A：BUILD SUCCESSFUL（1m18s，44 tasks executed），190 tests / 0 failures，APK 57,238,352 字节，SHA-256 `1c9fb20c24f5a0e845d365342bcfc8dc1bd0790c48e7e1e09d1615b604ed05a3`。
  - B：BUILD SUCCESSFUL（1m14s，44 tasks executed），190 tests / 0 failures，APK 大小与 SHA-256 与 A 完全一致。
- 固定 APK 从 A 复制；apksigner v2 通过；aapt2 为 `com.timeprice.app`、versionCode 13、versionName 0.4.4，无网络/存储权限。

## 真机与剩余风险

- 本轮工程师未操作设备；M3 上需重点复验：离开歧义滚动页在数秒内恢复 ¥680、空白页稳定后 OCR 退避到 12s 且滚动能立即触发、普通/低价 H:MM 或完整中文的 edge30 墨迹高度达到原价 80%+（目标49px）且无标签/邻元素覆盖。
- JVM 对 condensed 字体宽度和墨迹高度的预测需由 M3 `style-metrics` 同脚本确认；若仍受厂商字体度量影响，新增日志可区分是 rowSpace 未进入 cover 还是字体比例偏差，再按实测继续收敛。
- 稳定无价页仍保留 500ms 一次的稀疏 plane 读帧；相比每秒整屏 OCR/每帧拷贝 Bitmap 开销显著更低，但最终耗电影响需真机测试确认。
