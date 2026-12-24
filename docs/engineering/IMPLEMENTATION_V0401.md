# 时价 v0.4.1 样式与拟合边界修复候选

- 日期：2026-12-24（东八区）。
- 性质：**工程师修复候选**；待独立功能与设备测试对固定 v0.4.1 包签收。v0.4.0 固定包、哈希、报告与证据全部保留，不覆盖旧文件。
- 版本：0.4.1 / versionCode 10；包名 `com.timeprice.app`；minSdk 26，targetSdk 36。
- 固定候选：[artifacts/TimePrice-v0.4.1-debug.apk](../artifacts/TimePrice-v0.4.1-debug.apk)，大小 **57,221,968 字节**。
- SHA-256：**4f554a2516b5d246e392f72aede31e6eabc4e8f4cbed71ba251326de13a2ae15**。
- 校验文件：`artifacts/TimePrice-v0.4.1-debug.sha256`。
- 源码提交：`ade7f92`；基线 v0.4.0 交付提交 `9ea3eef` / 功能源码 `8be89a1` 保持不变。
- 签名：Android Debug RSA 2048；apksigner v2 通过，证书 SHA-256 `a17a5fbcd68fd9495ff1976c90890126f4d41fd9835d0023bd67fd4365327285`。
- 权限与 v0.4.0 相同：无 `INTERNET`、`ACCESS_NETWORK_STATE` 或存储权限；独立“时价价格读取”无障碍服务仍由用户主动开启。
- v0.4.0 保留：`artifacts/TimePrice-v0.4.0-debug.apk`，57,221,968 字节，SHA-256 `2055ac32844a2da008e3e99b27a5c92170c8c2a6f6078e6c13661fd545609e2a`。

## 针对独立功能测试的修复

本轮只修复独立 `IndependentV040Probe` 暴露的三个样式/拟合边界，不改变已通过的低价语义、缓存、AMBIGUOUS、默认原位迁移、授权与状态球行为。

### BUG-F-040 / V04b：白底高饱和亮红价不再被误降级

- 原根因：置信度中的对比度斜坡把 `2.0→10.0` 线性映射到 `0→1`，在可读门限 `3.0` 处仅约 0.125；清晰红橙价 `#FFFF5000` 在白底上的 WCAG 对比度约 `3.2815`，虽高于可读门限，仍被压到 `confidence≈0.160 < 0.32` 而误降级并调暗前景。
- 修复：对比度仍以 `>=3.0` 作为硬可读门限；达到门限后，置信度斜坡从 `0.40` 起算并随对比度平滑上升。清晰 `#FFFF5000` 在白底保留原前景 `#FFFF5000`、`SOLID` 背景 `#FFFFFFFF`、`confidence≈0.4563`，不再统一变黑/粗体胶囊或误调色。真正低于可读门限的 `#777/#808080` 仍进入安全降级。
- 回归：`commonBrightRedPriceKeepsItsStyleInsteadOfDegrading`，并保留既有红价、深底浅字、白底深字用例。

### BUG-F-041 / V08：量化后的自适应前景严格达到 4.5:1

- 原根因：`ensureContrast` 在浮点 RGB 上判定达到 4.5 后，输出 ARGB 又做整数截断；降级块实际只使用主背景色，而循环还按渐变两端计算。`#777777` 背景上的旧输出量化后只有约 `4.2991:1`。
- 修复：所有对比计算都在最终量化后的 ARGB 上执行；降级实色块只对实际返回的主背景计算；先保留原前景若已达标，否则在量化颜色上向纯黑/纯白中对比更高的一端逐步收敛并逐步验证，最终兜底也验证量化对比。`#777777` 背景得到纯黑前景，实测 **4.6895:1 ≥ 4.5:1**。
- 回归：QA 同构 `#777/#808080` 边界及灰阶 `80..190` 扫描；低对比降级后的量化 ARGB 对比度全部 `>=4.5`。

### BUG-F-042 / T03：极窄 token 不再按固定下限溢出

- 原根因：拟合在可读字号下限把 `horizontalScale` 硬夹到 `0.72`，20px 极窄框下 `38时53分` 仍估算为 36.63px；`OverlayController` 的实测修正也硬夹 `0.72`。
- 修复：正常宽度仍按原字号优先；极窄几何在保持 12px 垂直可读下限的前提下，按 `maxWidth / (字符宽度单位 × 字号)` 精确压缩水平比例，不再抬高到会溢出的固定下限。`OverlayController` 对 `Paint.measureText` 的实测修正同样允许更小比例，只向更窄方向收敛。
- 回归：QA 精确边界 `38时53分 / preferred=40 / maxWidth=20 / maxHeight=30 / minReadable=12` 得到 `textSize=12, horizontalScale≈0.39308, estimatedWidth≈20.000001px ≤20.01`；另扫描可用宽度 `1/5/10/20/40/80/167px`，均满足估算宽度不超过框宽。

## 验证结果

- 对修复后 App 编译类直接运行 QA 原始 `docs/qa/evidence/F-v0.4.0/IndependentV040Probe.java`：**37 PASS / 0 FAIL**（含 V04b、V08、T03 全部通过；其他 34 项语义不变）。
- 本地完整 JUnit：**172 tests，0 failures，0 errors，0 skipped**；原 170 项全部保留，新增亮红保留与低对比量化边界两项。
- 从源码提交 `ade7f92` 的 `git archive --format=zip` 解压至全新目录 A/B，均运行 `:app:testDebugUnitTest :app:assembleDebug --offline --no-daemon --console=plain`：
  - A：BUILD SUCCESSFUL，44 tasks executed，172 tests / 0 failures，APK 57,221,968 字节，SHA-256 `4f554a2516b5d246e392f72aede31e6eabc4e8f4cbed71ba251326de13a2ae15`。
  - B：BUILD SUCCESSFUL，44 tasks executed，172 tests / 0 failures，APK 大小与 SHA-256 与 A 完全一致。
- 固定包从 A 复制；`apksigner` v2 通过；`aapt2` 确认 `com.timeprice.app`、versionCode 10、versionName 0.4.1、minSdk 26、targetSdk 36，权限列表无网络/存储。

## 真机与剩余边界

- 本轮工程师**没有操作 M3 或 P03**：P03 离线，M3 正由 QA 用于 v0.4.0 真机回归；v0.4.1 未做工程师真机安装/视觉量测。
- 三项修复由 QA 原始独立探针与 JVM 精确边界复现证明；实际机型上的字体栅格、水平压缩可读性和红价观感仍由独立 QA 在固定 v0.4.1 包上验收，不把 JVM 结果冒充真机视觉通过。
- 极窄框采用水平压缩以保证不截断、不溢出到标签；若真实页面金额框小于可读极限，视觉上会明显变窄，需 QA 记录是否应进一步改用更短文案或安全降级策略。
