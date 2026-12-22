# QA 夹具使用说明（设备与隐私测试用）

独立 QA 夹具已经产出，用于解除 DEVICE_PRIVACY_TEST_PLAN.md 中 E3 的测试目标阻塞；它属于 QA 资产，不是时价生产 APK，不提交进生产构建，也不带生产后门。

- APK：D:\ideaCode\TimePrice\qa-fixture\artifacts\TimePriceQaFixture.apk
- 包名：com.timeprice.qa.fixture（与生产 com.timeprice.app 完全独立）
- 版本/名称：1.0 (1) / 时价 QA 夹具
- 大小：16787 字节
- SHA-256：3c67bf2684730ee8c04221cdecdf9095a537bcb62539e465777890c17e82ad76
- 签名：v2、v3 验证通过，1 个 signer，Android Debug 测试证书；此证书不作生产使用
- 权限：无，Manifest 不使用任何权限，特别无 INTERNET、无 SYSTEM_ALERT_WINDOW、无屏幕捕获权限
- minSdk 26 / targetSdk 34 / compileSdk 36；仅竖屏，三个页面期间保持屏幕常亮
- 详细源码/重建说明：qa-fixture/README.md

## 固定安装与启动

先用测试命令读取设备序列号并登记，替换下面的序列号占位：

    adb -s <serial> install -r D:\ideaCode\TimePrice\qa-fixture\artifacts\TimePriceQaFixture.apk
    adb -s <serial> shell am start -W -n com.timeprice.qa.fixture/.MainActivity

不要使用其他应用的包名或清理其他应用数据。安装后先核对 pm path 和 dumpsys package 的版本/权限。如果有多台设备，显式 -s，避免把夹具装到非目标机。

## 页面操作和测试含义

1. 普通商品：打开即时显示大号“到手价：¥680”。适合首次正常 OCR、工资示例和悬浮窗初始内容。
2. 低价商品：点“低价商品”后大号“到手价：¥100”。适合价格变化/去抖/重算。
3. 混合干扰：点“混合干扰”后大号主价“到手价：¥680”，同时有划线原价 ¥1280、运费 ¥12、优惠券满100元减20元、月销 3000+、商品编号 123456789012。验证筛选忽略干扰而保留主价。
4. 不明确页：点“不明确页”后同等字号显示“活动价：¥199”“会员价：¥168”，另有原价 ¥299。用于验证候选冲突时输出“暂未识别到价格”，不随意二选一。
5. 动态变化：点“动态变化”进入时显示“到手价：¥680”，出现“切换价格”和“自动轮换：关”。点“切换价格”手动按 680→100→199→1999→680；点“自动轮换：关”变“开”并每 6 秒自动进一档；再点可关。切换其它场景会停自动并重置。若某页按钮被时价浮窗挡住，先拖动/收起产品浮窗，避免操作夹具时误点产品按钮。
6. 空白页面：点“空白页面”打开纯浅色无文字页。按系统返回回到之前夹具界面；自动轮换在后台暂停计时，回到夹具页恢复。
7. 禁止截屏：点“禁止截屏”打开 SecureActivity，它设置 FLAG_SECURE 并有“受保护价格：¥9999”作为负样本。系统截屏/MediaProjection 应为黑/空白/无此文字，不允许也能被产品当真实价格。测试时从物理屏观察或看服务/产品卡片状态即可。不要用 root、反安全标志、模拟器宿主截屏等绕过手段证明它“可读”。ADB uiautomator XML 能看到控件是调试辅助信息，不是 MediaProjection 捕获，不能拿它反证安全页泄漏。
8. 所有场景按钮文字均刻意不含金额数字或人民币符号，控制区不会提供额外 OCR 价格候选。夹具状态文字也不使用“原价/到手价”等会改变解析分数的关键字；实际测试金额只出现在受控内容区域。

辅助只读/冒烟命令示例：

    adb -s <serial> shell uiautomator dump /sdcard/qa-fixture-window.xml
    adb -s <serial> exec-out cat /sdcard/qa-fixture-window.xml
    adb -s <serial> shell rm /sdcard/qa-fixture-window.xml
    adb -s <serial> exec-out screencap -p > qa-fixture-evidence.png

屏幕坐标随设备分辨率变化；优先根据 uiautomator 给出的 text/bounds 中心操作，不硬编码计划时的旧坐标。

## 已完成的夹具构建与冒烟

构建时间：2026-12-22（UTC 08:05:00）。无 Gradle，仅用 javac/JDK21、SDK build-tools 36.1.0 与 android-36.jar。aapt2 badging 确认包名、版本、minSdk/targetSdk；permissions 只含 package 行；apksigner 验证 v2/v3。详情在 qa-fixture/artifacts/build-info.txt、apksigner-verify.txt、aapt2-badging.txt、aapt2-permissions.txt。

首次安装冒烟实际在 J30Z30CQ611150000077（adb 标识 CMF/comtek_premium/rk_pad_premium，截取画面 1200×1920）完成，不是计划登记的首要 E1 M3；因此只记夹具自身冒烟结果，不是产品设备/权限验收通过。adb install -r 成功；MainActivity 冷启成功（am start -W 报 Cold/609ms），普通页 UI 文字全部可见，最大主价边界 [88,433][1112,640] 无截断；混合干扰、价格并列、动态、空白与禁止截屏页均已实际打开。动态手点后显示 ¥100，自动开显示 ¥100 并随后观察到 ¥199、¥680，关闭后标签“自动轮换：关”。BlankActivity 的 uiautomator 应用文本为空；SecureActivity 的 dumpsys window 在 fl 中实际含 SECURE 与 KEEP_SCREEN_ON，文本可见于辅助树但不代表 MediaProjection 捕获。夹具不参与生产签名/打包；无论夹具本身是否只是一项辅助，产品所有权限、媒体投影、悬浮窗、OCR 与隐私结论仍须按 DEVICE_PRIVACY_TEST_PLAN.md 对候选 APK 独立实测，不得引用本段冒烟代替。

完整冒烟摘要见 qa-fixture/artifacts/SMOKE_TEST.txt。冒烟结束后已从 J30 卸载该夹具并确认 pm path 为空，未留下安装状态。测试结束只卸载自己的 com.timeprice.qa.fixture：

    adb -s <serial> shell am force-stop com.timeprice.qa.fixture
    adb -s <serial> uninstall com.timeprice.qa.fixture

若后续需要换机重装：直接用固定哈希 APK；不改变夹具设置，不授予任何权限，不登录网络。
