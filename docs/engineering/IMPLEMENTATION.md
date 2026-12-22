# 时价 TIMEPRICE v0.1.0 工程实现与自测记录

## 交付物

- 可安装包：`artifacts/TimePrice-v0.1.0-debug.apk`
- 候选源码/交付提交：`0b05f1e74160eb952b171518207d5c7268fa0743`（APK 由该提交对应的源码工作树构建；后续仅补充交付文档不会改变二进制，可用 `git diff 0b05f1e74160eb952b171518207d5c7268fa0743..HEAD -- app build.gradle.kts settings.gradle.kts gradle.properties` 核对）
- 版本：versionName 0.1.0 / versionCode 1；applicationId 与 namespace 均为 `com.timeprice.app`
- APK 大小：57,023,187 字节
- APK SHA-256：`3cd63e0c55cb852a23046a3bf5adad1373926e0d8257ace0bbcc6d5d9ee4a05c`
- 签名：Android Debug RSA 2048；apksigner 验证 APK Signature Scheme v2 通过
- 签名证书 SHA-256：`a17a5fbcd68fd9495ff1976c90890126f4d41fd9835d0023bd67fd4365327285`
- 此包是供独立测试使用的 debug 候选包，不是应用商店发布签名包。

## 已实现范围

### 领域与本地数据

- `domain/calculator/WorkTimeCalculator.kt`：以 BigDecimal（DECIMAL128）计算，规则先算时薪再算所需分钟与折算工作日：
  - 月薪模式：`时薪 = 月收入 ÷（每月工作天数 × 每日工时）`
  - 时薪模式：直接采用输入的时薪；每日工时和月工作天数用于折算工作日。
  - 月工时：`每月工作天数 × 每日工时`。
  - 分钟四舍五入到整数；不足 1 分钟显示“不足 1 分钟”；少于 60 分钟只显示分钟；达到 60 分钟显示小时和分钟（整数小时省略“0 分钟”）；超过 24 小时仍显示小时/分钟并在界面标注折算工作日。
  - 工作日保留两位小数（HALF_UP），正数但不足 0.01 时显示“不足 0.01 个工作日”。
- `SettingsValidator.kt`：首次所有必填项、数字有效性、零/负数、工时上限 24、小数工时、0<月工作天数≤31、月薪模式需月收入、时薪模式需时薪。制度在两种模式都选；币种固定 CNY。
- 制度预设：双休 21.75 天、单休 26 天、大小周 23.83 天、上四休三 17.33 天、自定义不自动覆盖。选择预设只填入建议值，之后可单独改成任意合法天数；保存保留最终天数和所选制度。
- `data/AppRepository.kt`：SharedPreferences 同步保存设置、偏好、识别状态及可选历史；不存储屏幕画面。切换设置后 StateFlow 立即传播，服务中下一次换算与已显示价格立即重算。
- `HistoryDatabase.kt`：本地 SQLite 表 `recognition_history`，保存商品名、价格、折算分钟、来源标识和时间；仅 historyEnabled 且价格确认后新增；支持逐条删除与全部清空。来源暂时写“当前屏幕”，因为第一版未申请使用情况访问权限去读取前台包名。
- 采用 SharedPreferences + SQLiteOpenHelper 满足本地保存/历史行为，未引入原 PRD 建议的 Room/DataStore 依赖；本构建中的业务状态由 Repository 的 StateFlow 统一提供。

### 价格识别与稳定性

- `domain/parser/PriceParser.kt` 为纯 Kotlin 解析器，输入 OCR 行文本和屏幕坐标：
  - 匹配 ¥、￥、CNY、RMB、数字+元/块，以及价格、到手价、活动价、券后价、秒杀价、直播价、折后价、促销价、现价、售价等关键词后的数字；支持小数和千分位。
  - 排除原价、划线价、市场价、参考价、运费、邮费、优惠券金额、满减、立减、月供/分期/定金/尾款、销量/评价、编号等上下文；相邻的“原价/运费”等独立标签可排除下一行金额。
  - 分值依据：货币/元符号 +30、主要屏幕区域 +25、到手/活动等交易关键词 +25、附近商品名 +10，最低阈值 50。
  - 不同价格最高分差小于 15 且有至少两个候选达到阈值时返回 UNCERTAIN，不任取一个。
  - 忽略位于悬浮窗区域或面积过半被悬浮窗遮住的文本。
- `PriceDebouncer.kt`：同一价格/状态连续两次相同才提交；新报价、短暂抖动或未确定读数会保持待确认直到再次相同。每页提交变化后要重新两次确认；相同稳定结果不会持续重复提交。
- `recognitions/OcrEngine.kt`：随包本地 ML Kit 中文文字识别 `com.google.mlkit:text-recognition-chinese:16.0.1`，把识别结果整理为带屏幕像素边界的行列表。没有远程 OCR、没有测试假价格。

### 截屏、悬浮窗与前台服务

- `service/ScreenCaptureService.kt` 为媒体投影前台服务，Manifest 声明 SYSTEM_ALERT_WINDOW、FOREGROUND_SERVICE、FOREGROUND_SERVICE_MEDIA_PROJECTION、POST_NOTIFICATIONS。合并清单用 aapt2 核对：没有 INTERNET、ACCESS_NETWORK_STATE、录音或使用情况访问权限。
- 入口只在用户主动点击开启后请求悬浮窗权限，再由 Activity 调起系统 MediaProjection 同意页；取消同意不会启动服务。Android 13+ 首次开启前请求通知权限，拒绝后仍允许尝试由系统管理的前台服务但会少通知入口。
- Android 14+ 每次开启都重新走系统同意页；服务在取得投影前调用带 mediaProjection 类型的 startForeground，并按系统要求先注册 MediaProjection.Callback 再创建 VirtualDisplay。授权失效、系统停止、取消、启动异常与用户停止均有独立状态反馈与资源释放。进程重新启动时不会复用旧 token，状态回到需要重新授权。
- ImageReader 只取最新帧，在内存中复制/必要时等比缩小至最长边 1600px；不落盘。前台服务在启动时开启通知渠道，通知只含状态/价格/工时文本，不含截图内容。
- 帧采样在独立 HandlerThread，识别在协程 Dispatchers.Default；lambda 阈值同时检查平均亮度和最大差。成功提交且画面不变时不调用 OCR；新页面或待确认才识别。识别间隔可配置 1/1.5/2/3 秒；失败指数退避上限 15 秒；非价格结果退避至少 2.5 秒。
- 为防悬浮窗自己的数字成为 OCR 的反馈源，悬浮窗布局完成后记录其在屏幕上的边界，处理帧时在副本上把该区域涂黑，再调用 ML Kit；解析器也按边界和遮挡比例防御性过滤。拖动后边界更新。
- 对流转：识别到价格且设置改变时重算已显示结果；暂停/恢复/隐藏/显示/停止通过服务动作完成。暂停/隐藏时不更新卡片；恢复或显示后清空旧值并重新确认。通知提供暂停/继续、隐藏/显示卡片、停止三项操作，悬浮卡片提供收起/展开、切换工时或工作日、暂停/继续、隐藏、关闭及标题区域拖动。

### UI

- `ui/TimePriceApp.kt` 与 `ui/screens/` 为 Compose Material 3 中文界面：暖纸底、深松绿主色、橙色强调。
- 首次引导和工资修改共用表单；错误字段就地提示；只允许数字/小数/逗号输入，提交仍走领域校验。
- 首页：品牌、当前时薪主卡、手动价格试算、识别开关/状态/悬浮窗状态、当前收入、每日工时、月工作天数、月工时、编辑入口、记录入口。
- 设置：工资入口、透明度滑块（35%–100%）、默认显示工时/工作日、识别间隔、历史开关、服务入口、隐私说明和版本。
- 识别记录：开关、空态、记录卡片、逐条删除、全部清空确认框、折合工时和当时设置说明。
- 识别服务页：悬浮窗/屏幕捕获/通知/前台服务状态，开启、暂停/继续、隐藏/显示卡片、停止；等待授权和异常可清除状态重试。
- 所有主要页面使用 testTag，便于 Compose 仪器测试；原生 Overlay 不经过 Compose。

## 构建与静态验证

环境：Windows，JDK 21.0.10 (`D:\jdk\jdk21` 或 Android Studio JBR)，Android SDK `D:\SDK`（platform android-36.1、build-tools 36.1.0），Gradle 9.4.1，AGP 9.2.0，Kotlin Compose 插件 2.2.10，Compose BOM 2026.02.01 / Material3 1.4.0。

执行的命令（PowerShell，设置 `JAVA_HOME`、`ANDROID_HOME`）：

    gradle.bat :app:testDebugUnitTest --console=plain
    gradle.bat :app:assembleDebug --console=plain
    apksigner.bat verify --verbose --print-certs app\build\outputs\apk\debug\app-debug.apk
    aapt2.exe dump permissions app\build\outputs\apk\debug\app-debug.apk

结果：

- `:app:compileDebugKotlin` 成功；`:app:testDebugUnitTest` 成功，30 tests / 0 failed；`:app:assembleDebug` 成功。
- 单元测试位置 `app/src/test/java/com/timeprice/app/`：
  - WorkTimeCalculatorTest：月薪示例/时薪模式/24 小时与分钟临界/小数工作日/极小值；7 项。
  - SettingsValidatorTest：首次必填、零负非法与上限、独立天数覆盖、时薪模式必填规则、预设值；5 项。
  - PriceParserTest：所有 PRD 正例、小数千分位、十类干扰、相邻标签、划线价与到手价、冲突不确定、状态栏低区域、悬浮遮挡、商品名；11 项。
  - PriceDebouncerTest：连续两次提交一次、一次误读不闪、NO_PRICE/UNCERTAIN 区分、页面重置；4 项。
  - LumaChangeDetectorTest：首帧、静止、局部变化、噪声、reset；3 项。
- 调试中由测试发现并已修复的问题：价格正则同一区间被货币与关键词多次匹配时错误去重、原价标签因空格切分漏排除、工作日测试预期算术错误。修复后完整测试重跑通过。
- apksigner 输出：Verifies；v2 true；1 signer；ABI 未打入原生 so 或由 MLKit AAR 自带；APK 57 MB 主要为随包中文 OCR 模型与 Compose/AndroidX 资源。
- aapt2：package com.timeprice.app，versionName 0.1.0，minSdk 26，targetSdk 36，application-label 时价；权限仅有上文四项及 AndroidX 自动生成的 DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION。

## 真机验证记录（工程师自测）

设备：M3，Android 17（API 37），型号 M3，物理屏幕 800×1280，密度 240，adb serial 为当时在线设备（不将序列写入构建）。

已做：

1. `adb install -r -t app-debug.apk`：Success。
2. 清除 logcat、force-stop 后冷启动 `com.timeprice.app/.MainActivity`：Status ok，进程存活，当前焦点为 MainActivity，无 crash buffer 记录。
3. 设备初始处于 Dozing + NotificationShade；唤醒解锁并保持常亮后重新截图：`screencap` 产生 800×1280 PNG（110,769 字节），暖纸背景、卡片和深色区域均有预期像素值，焦点为时价 Activity，日志未见应用 FATAL EXCEPTION 或 AndroidRuntime 崩溃。
4. 设备上还存在另一台 adb 设备（serial 以 J30Z 开头，CMF）；工程师安装只指定了 M3，不清楚其他聊天是否占用 CMF，未对其做任何写操作。

## 未验证项与已知限制（交付测试时如实查看）

- 工程师自测未在真机上走完：填写表单一键流程、悬浮窗授权页返回、MediaProjection 同意、真实 OCR 输出、卡片实际拖动/点击、通知动作、系统停止回调、长时间耗电与禁止截屏页面。这些是独立设备/隐私测试的重点；源码路径及 JVM 逻辑已有测试，但不能写成真机实测通过。
- 未在真实淘宝、京东、拼多多、抖音商城、唯品会页面做过 OCR 准确率/误报率测量；解析规则只由构造的 OCR 行/坐标夹具验证。真实页面可能多价格、价格分行/图片、动态直播、字体特效或布局更新，README 已限定不保证所有页面。上线前应采集 OCR 文本夹具（不保存截图）反复评估。
- ML Kit 随包中文模型在 M3 上可安装但工程师阶段尚未验证首次初始化耗时、实际识别输出与不同屏幕的兼容性；没有网络权限，模型随 APK 提供，不依赖下载。
- 全局拦截/禁止截屏：服务捕获到系统停止/异常会退出并提示，解析器不会绕过 FLAG_SECURE；但对“截图返回全黑而非抛异常”的页面，不会将其误当商品价格（无 OCR 文本），暂未针对黑帧增加单独的“禁止截屏”识别。
- 前台服务通知在 Android 13+ 如果用户拒绝通知权限，可能只出现在系统任务管理器/不会在通知栏显示；服务页会如实显示通知未允许。Android 15/16 的后台启动限制通过仅从可见 Activity 发起授权并启动来满足；未测试系统级极端回收/厂商省电策略。
- 卡片使用原生可点击 TextView；标题栏区域用于拖动（为了不抢底部操作按钮的点击），并非卡片任意空白处都能拖。拖动位置保存在偏好里，屏幕旋转/多窗口尺寸改变后的重新布局只做了 attach/render 时 clamp，没有独立旋转自动化测试。
- 金额显示整数小时会省略“0 分钟”，整数金额会去掉末尾 .00；与 README 示例一致，独立测试若要求严格固定格式请按验收口径描述预期。
- 历史记录去重窗口为 15 秒，同一价格和商品名在短时间因状态栏时间变化重复确认不会重复落库；超过窗口或价格/商品名变化会新增。
- 来源应用字段暂时标为“当前屏幕”，未通过 UsageStats 获取真实包名，避免多一个敏感权限；PRD 的来源应用字段意图仍可后续用用户授权用途补齐。
- 调试签名，不可直接作为商店发布签名；Gradle wrapper 从本机可用 9.4.1 工程复制，使用 `gradle.bat` 构建已验证。仓库无 CI、未生成 release AAB、未做混淆。
- 当前 `README.md` 仍保留方案阶段“尚未提供可安装的应用”的原文；按工程师职责没有修改产品经理/测试同事文件，由项目经理在验收后更新。

## 给功能与设备测试的接口

- 表单标签/TextInputs testTag：mode_monthly、mode_hourly、monthly_salary、hourly_rate、daily_hours、schedule_*、monthly_days、save_settings。
- 首页：home_screen、home_hourly_rate、home_service_status、recognition_switch、manual_price_input、manual_time_result、home_salary、home_daily_hours、home_monthly_days；底部导航 nav_home/nav_history/nav_settings。
- 识别页：service_screen、service_status、service_enable、service_pause_toggle、service_hide_toggle、service_stop。
- 设置：settings_screen、opacity_slider、opacity_value、display_time、display_days、interval_*、settings_history_switch。
- 记录：history_screen、history_switch。
- 应用冷启动重新开启（`adb shell am force-stop com.timeprice.app` 后再 am start）可重置旧会话状态；`pm clear` 可恢复首次引导。不要用 pm clear 清掉测试同事还需要复现的证据后再通知；记录版本/证据优先。

## 后续缺陷处理约定

独立测试把失败用例编号、复现步骤、预期/实际、日志或截图证据交给项目经理；工程师在同一仓库缺陷分支或 main 修复，重新跑受影响单测与完整 JVM 套件，递增 APK 文件名/版本并更新本文件或附修复记录，重新计算 SHA-256 后再交回归。当前固定候选哈希见文首，不得用重新构建的未记录二进制冒充同一固定包。

