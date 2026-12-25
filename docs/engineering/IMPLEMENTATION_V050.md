# 时价 v0.5.0 稳定化集成工程候选说明

- 日期：2026-12-25（东八区）。
- 性质：工程师构建与集成候选，待独立功能、M3 与 API 27/34 设备 QA 复验；本说明不代表验收签收，README 未修改。
- 版本：0.5.0 / versionCode 14；包名 `com.timeprice.app`；minSdk 26，targetSdk 36，compileSdk 36.1。
- 固定候选：[artifacts/TimePrice-v0.5.0-debug.apk](../../artifacts/TimePrice-v0.5.0-debug.apk)，大小 **57,239,944 字节**。
- SHA-256：**04f8cacf2695d0103597583b1c821fc76b747bbc29f57296f10234ec145eec30**。
- 校验文件：`artifacts/TimePrice-v0.5.0-debug.sha256`。
- 集成分支：`v0.5/stabilization`；起始集成点 `origin/main` 的 `c282b5218b8e1029365dd493df0f853849a6d72a`。

## 集成范围与提交来源

- P0-1：来源 `work/v050-p0-1-font` 的 `2c6479b6d03507b5148430fb4ce17fe11d27b5a7`，在集成分支落为 `13c240f`。新增 `InlineTimeTextRenderer`，使 H:MM 的计划字号、宽度测量和最终绘制都使用真实 `sans-serif-condensed` Typeface；`OverlayController` 继续通过该渲染器选择字体。新增 Robolectric NATIVE API 34 栅格回归，原有风格与覆盖层静态断言同步覆盖新入口。
- P0-2：来源 `work/v050-p0-2-lint` 的 `5a88c82453d24277e79f87acbb5722ebe821b872`，在集成分支落为 `285bb44`。把 `windowLightNavigationBar` 移入 `values-v27/themes.xml`，修复 `ScreenCaptureService` 两处 SuspiciousIndentation，并让 `check` 与 `assembleDebug` 依赖 `lintDebug`。未增加 suppress、lint baseline 或降低检查等级。
- 版本：`6734705` 仅把 `versionName` 更新为 `0.5.0`、`versionCode` 更新为 `14`；applicationId、SDK、签名配置和权限边界未改。
- 冲突处理：P0-1 无冲突 cherry-pick；P0-2 的 `app/build.gradle.kts` 自动合并。最终文件同时保留 P0-1 的 `testOptions.unitTests.isIncludeAndroidResources`、Robolectric 依赖，以及 P0-2 的 `check`/`assembleDebug` lint 依赖，没有整文件覆盖。
- 未并入 `work/v050-m1-accessibility-whitelist`、`work/v050-m1-backup-rules`、`work/v050-m1-parser-decoupling` 或其他 worktree 的未授权工作。备份排除规则不在本候选内，本次也未核对该项。
- 最终相对起始点的源码与交付文件只包含上述 P0-1、P0-2、版本、工程说明及本候选 APK/校验文件；代码 diff 未引入 suppress/baseline。

## 工程验收入口

本机为 Windows，使用 JDK 21.0.9（`D:\jdk\jdk21`）、Android SDK `D:\SDK`、build-tools 36.1.0、Gradle wrapper 9.4.1，依赖解析使用本机离线缓存。为避开主工作区 E-SafeNet LOCK，在仓库外创建了仅供本次验证的 init 脚本与全新构建根目录：

- init 脚本：`C:\Users\admin38\AppData\Local\Temp\timeprice-v050-evidence-20261225\redirect-builddirs.init.gradle`，只读取 `TIMEPRICE_BUILD_ROOT` 并重定向各工程 `layout.buildDirectory`；未提交。
- 构建根目录：`C:\Users\admin38\AppData\Local\Temp\timeprice-v050-evidence-20261225\gradle-build`。
- 完整命令（PowerShell）：

```powershell
$env:JAVA_HOME='D:\jdk\jdk21'
$env:ANDROID_HOME='D:\SDK'
$env:ANDROID_SDK_ROOT='D:\SDK'
$env:TIMEPRICE_BUILD_ROOT='C:\Users\admin38\AppData\Local\Temp\timeprice-v050-evidence-20261225\gradle-build'
.\gradlew.bat --init-script 'C:\Users\admin38\AppData\Local\Temp\timeprice-v050-evidence-20261225\redirect-builddirs.init.gradle' :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:check --offline --no-daemon --console=plain --rerun-tasks
```

结果：`BUILD SUCCESSFUL`，**56 actionable tasks: 56 executed**，耗时 5m55s。输出明确列出 `:app:testDebugUnitTest`、`:app:lintDebug`、`:app:assembleDebug`、`:app:check` 且均为成功执行，未复用旧构建目录；`--rerun-tasks` 强制重跑。

## 工程 JVM / Robolectric / lint 证据

- `:app:testDebugUnitTest`：**26 个测试套件、193 项测试，0 failures、0 errors、0 skipped**。
- `InlineTimeTextRendererTest`：3 项通过（`@Config(sdk = [34])`、`GraphicsMode.NATIVE`）。捕获输出为 `H:MM font=sans-serif-condensed bold size=62.04px width=141.0px regularWidth=162.0px scale=1.0 inkHeight=46px`；这验证计划测量与真实栅格绘制都落到 condensed 字形。46px 相对 55px 为 83.6%，但仅是 Robolectric 结果。
- `:app:lintDebug`：**0 errors、23 warnings**。报告位于仓库外 `gradle-build\app\reports\lint-results-debug.*`；`values-v27` 的 API 27 保护属性不再产生 NewApi 错误，检查未新增 suppress/baseline。Gradle 另打印 2 条 manifest merger 重复权限移除提示和无法 strip 两个随包原生库的提示，未影响门禁结果。
- `:app:assembleDebug` 与 `:app:check`：均成功；前者产出下节 Debug APK，后者作为显式请求任务执行成功。

## 固定候选与只读元数据

- 上述 `assembleDebug` 产物复制为 `artifacts/TimePrice-v0.5.0-debug.apk`：**57,239,944 字节**，SHA-256 `04f8cacf2695d0103597583b1c821fc76b747bbc29f57296f10234ec145eec30`；校验文件按仓库现有 `hash + 两个空格 + 文件名` 惯例生成。
- `aapt2 dump badging/permissions`：package `com.timeprice.app`，versionCode 14，versionName 0.5.0，minSdk 26，targetSdk 36，application label `时价`。
- `apksigner verify --verbose --print-certs`：APK Signature Scheme v2 通过（v1/v3 为 false），单签名者，`Android Debug` RSA 2048；证书 SHA-256 `a17a5fbcd68fd9495ff1976c90890126f4d41fd9835d0023bd67fd4365327285`，与 v0.4.4 Debug 候选相同。
- 权限清单与 v0.4.4 APK 一致：`SYSTEM_ALERT_WINDOW`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PROJECTION`、`POST_NOTIFICATIONS`、`PACKAGE_USAGE_STATS`，以及应用自声明的 `com.timeprice.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`。无 `INTERNET`、`ACCESS_NETWORK_STATE` 或存储权限。

## 证据口径与独立真机待验项

- **工程静态/JVM 证据**：证明源码集成、真实 Typeface 选择、Robolectric NATIVE API 34 栅格像素、API 27 资源 lint、缩进门禁和四项 Gradle 任务在本机通过；不等同于设备通过。
- **固定候选证据**：只确认本说明所列 APK 字节、哈希、版本、签名、权限和构建来源；它是 Debug 工程候选，不是应用商店发布包或签收包。
- **D2（H:MM 窄幅字高）待独立 QA 真机复验**：Robolectric 的 46px/83.6% 不能写成真机 46px 或 80% 通过；需在目标真机确认厂商字体度量、墨迹高度、完整中文/冒号形式、标签与邻元素无遮挡。
- **D3（收起）与 D4（恢复）仍待独立 QA**：本次 P0-1/P0-2 和版本交付没有修复、重开或宣称解决 D3 收起、D4 恢复等旧缺陷；需按真机回归流程独立记录。
- **隐私与运行时边界待独立 QA**：权限清单未扩大，仍需真机核对屏幕捕获同意与释放、媒体投影前台通知、悬浮窗、可选价格读取/使用情况访问、历史记录和备份相关行为。备份排除规则因未并入本分支而明确未验证。
