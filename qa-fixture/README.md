# TimePrice QA Fixture

独立的屏幕识别测试夹具，不是时价生产应用的一部分，也不被生产 APK 引用。

- 包名：com.timeprice.qa.fixture
- 应用名：时价 QA 夹具
- 版本：1.0（versionCode 1）
- minSdk 26 / targetSdk 34 / compileSdk 36
- 权限：无；Manifest 没有 uses-permission，特别是不申请 INTERNET
- 启动页：com.timeprice.qa.fixture/.MainActivity
- 内部页：.SecureActivity（FLAG_SECURE）、.BlankActivity（空白），均不导出
- 源码：3 个原生 Android Java Activity，无第三方库、无 Gradle 依赖
- 产物：artifacts/TimePriceQaFixture.apk

## 构建

在 PowerShell 中运行：

    & D:\ideaCode\TimePrice\qa-fixture\build-fixture.ps1

脚本默认查找 D:\SDK 和 D:\jdk\jdk21，也可传 -AndroidSdk、-JdkHome、-KeystorePath、-KeystorePass、-KeyPass、-KeyAlias。它只清理并重建 qa-fixture/build，直接调用 javac、d8、aapt2、zipalign、apksigner，不调用 Gradle，不会改动根工程配置或缓存。缺少默认用户 debug keystore 时会在 qa-fixture/.signing 生成仅供本夹具的测试签名。

每次构建会写出 artifacts/TimePriceQaFixture.apk、TimePriceQaFixture.sha256、build-info.txt、apksigner-verify.txt、aapt2-badging.txt 和 aapt2-permissions.txt。当前产物为 v2/v3 调试测试签名，不能作为时价生产签名。

源码将页面按钮、场景状态和导航文字设计为不含金额数字或人民币符号，避免控件成为额外 OCR 候选。价格仅在受控商品内容中出现；请保持测试时此页为前台，系统状态栏和导航栏由 Android 提供。

## 安装与启动

    adb -s <设备序列号> install -r D:\ideaCode\TimePrice\qa-fixture\artifacts\TimePriceQaFixture.apk
    adb -s <设备序列号> shell am start -n com.timeprice.qa.fixture/.MainActivity

巡检结束仅清理自己安装的夹具：

    adb -s <设备序列号> shell am force-stop com.timeprice.qa.fixture
    adb -s <设备序列号> uninstall com.timeprice.qa.fixture

## 场景与预期用途

| 页面按钮 | Activity/状态 | 画面内容 | 预期测试用途 |
| --- | --- | --- | --- |
| 普通商品 | MainActivity，场景 A | 大号清晰“到手价：¥680”，商品名“静音保温杯” | 正常端到端 OCR；12000 元/22 天/8 小时应换算约 9 小时 58 分钟。 |
| 低价商品 | MainActivity，场景 B | “到手价：¥100” | 变化到低价后刷新工时；同工资应约 1 小时 28 分钟。 |
| 混合干扰 | MainActivity，场景 C | 主价“到手价：¥680”；另有划线原价 ¥1280、运费 ¥12、优惠券满100元减20元、月销 3000+、商品编号 123456789012 | 有效主价应优先于原价/运费/券/销量/编号，不因干扰取错数。 |
| 不明确页 | MainActivity，场景 D | 两行同等字号主价“活动价：¥199”“会员价：¥168”，另有划线原价 ¥299 | 多重冲突且无唯一实付证据时应显示“暂未识别到价格”，不得盲取一个。 |
| 动态变化 | MainActivity，场景 E | 进入时“到手价：¥680”；出现“切换价格”“自动轮换：关” | 点“切换价格”按 680→100→199→1999→680 循环；点自动切换每 6 秒前进一档，按钮显示“自动轮换：开/关”。1999 元可用于超过 24 小时与工作日显示。重新点“动态变化”会停自动并复位到 680。 |
| 空白页面 | BlankActivity | 纯浅色空白，无应用文字 | 无价/非购物页应进入未知或暂停，不长期保留旧价、不把状态栏/导航键当价格。系统返回键回到之前夹具页；自动轮换在页面暂停时不走，返回后延续。 |
| 禁止截屏 | SecureActivity | 物理屏上可见“禁止截屏测试页”“受保护价格：¥9999”，窗口带 FLAG_SECURE | 系统屏幕捕获/MediaProjection 不应返回这页文字；识别服务应停止或提示未知，不能把 ¥9999 当商品。系统返回键回到之前夹具页。不要用 root、改系统安全设置或其它绕过方式测试。 |

上表的“活动价/会员价”是测试夹具故意提供的并列候选；生产解析如何判分、去抖和阈值由功能测试与工程师对产品规则的实现核对。夹具本身不处理 OCR，不提供任何生产后门。UI 自动化可先 uiautomator dump 获取文字中心坐标再 input tap；屏幕密度/分辨率不同坐标会变化，不要写死旧设备坐标。

## 当前制品

- APK：artifacts/TimePriceQaFixture.apk
- SHA-256：3c67bf2684730ee8c04221cdecdf9095a537bcb62539e465777890c17e82ad76
- 大小：16787 字节
- 签名验证：v2 true、v3 true；1 个 signer；Android Debug 测试证书
- 包名/版本：com.timeprice.qa.fixture / 1.0 (1)
- 权限：无（aapt2 dump permissions 仅 package 行）

完整使用方式与测试记录见 docs/qa/FIXTURE_README.md。
