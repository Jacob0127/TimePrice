# v0.1.1 R1 独立回归指引（来源应用与首次启用说明）

本文件是工程师交付给独立测试的补充操作说明，不改动 docs/qa 下的测试计划、报告、夹具或原始证据。固定被测包为 `artifacts/TimePrice-v0.1.1-debug.apk`，哈希见 IMPLEMENTATION.md 与 R1_APK_VERIFY.txt。只在自有测试设备上操作；下文 appops 命令仅用于测试授权状态，不是应用自动执行的逻辑，也不应写入产品界面诱导用户开 ADB。

## 1. 固定包与权限基线

    apksigner verify --verbose --print-certs artifacts\TimePrice-v0.1.1-debug.apk
    aapt2 dump badging artifacts\TimePrice-v0.1.1-debug.apk
    aapt2 dump permissions artifacts\TimePrice-v0.1.1-debug.apk
    adb -s <SERIAL> install -r -t artifacts\TimePrice-v0.1.1-debug.apk

预期：versionCode=2 / versionName=0.1.1；声明 PACKAGE_USAGE_STATS，但没有 INTERNET、ACCESS_NETWORK_STATE、无障碍、存储或录音。PACKAGE_USAGE_STATS 是特殊访问权限，不是普通运行时权限弹窗；未授权也能设置、手动试算和请求屏幕识别。

## 2. BUG-D-001：首次启用应用内说明

为得到首次状态，可用 `adb -s <SERIAL> shell pm clear com.timeprice.app` 清除自有测试包数据，再重新打开并完成最低必填引导（此操作会清空旧测试数据，先保留需要的证据）。

1. 在首页点击“开启自动识别”。预期立即出现标题“开启自动识别前，请先了解”的应用内确认框；应能读到悬浮窗用途、屏幕捕获仅系统同意后本地 OCR 不保存不上传、通知用途、拒绝仍可设置和手动试算。
2. 点击“暂不开启”（disclosure_cancel）、按返回键或点弹窗外部任一种取消。预期：弹窗关闭，仍停留在首页；不打开 OverlaySettingsActivity/系统截屏同意页，服务未启动、通知不新增、识别状态仍为未开启，`autoRecognition=false`、`permissionDisclosureAccepted=false`。手动输入 680 仍能得出当前时薪下的工时。
3. 再次点“开启自动识别”，预期说明框仍出现（因为上次未继续）。
4. 点击“了解，继续”（disclosure_continue）。预期说明框先关闭并置已确认，然后才进入现有权限流程：没有上层显示权限则打开对应系统页；返回拒绝时状态可显示等待授权但绝不能启动 MediaProjection；继续授权完成后才启动前台服务。
5. 取消系统悬浮窗或系统屏幕同意页后，再点启用：应用不再重复说明框（本次安装/当前偏好已说明），按已授权的权限现状直接进入需要的系统步骤。系统 MediaProjection 同意仍每次由平台控制。清除应用数据后重置。
6. 前进到服务页点“开启自动识别”首次也应先出现同一说明框。compose testTag：permission_disclosure_dialog、disclosure_cancel、disclosure_continue。

建议证据：操作前后 `am stack list` 或当前焦点、`dumpsys activity activities`；应用点亮/通知列表；截图/UI 树；`run-as com.timeprice.app cat shared_prefs/timeprice_preferences.xml`（debug 包）核对 permission_disclosure_accepted、auto_recognition 和 recognition_status；不修改设备系统权限作为测试以外用途。

## 3. BUG-F-004：真实来源应用授权/未授权

### 3.1 未授权回退

    adb -s <SERIAL> shell appops set com.timeprice.app GET_USAGE_STATS default
    adb -s <SERIAL> shell appops get com.timeprice.app GET_USAGE_STATS

或者从应用设置/服务页的“管理来源应用访问”进入系统页面关闭该应用开关。预期 appops 不是 allow；应用设置页来源说明显示未授权，服务页“使用情况访问（记录来源）”显示未授权。开启历史开关，按正常授权流程运行识别夹具并连续确认同一实价后，历史新增行的来源必须明确是“来源未授权”；不得是旧占位文案，也不得凭空猜某购物应用。价格/工时/时间/商品名仍按既有规格记录，来源缺失不阻止识别换算。

### 3.2 授权后真实来源

    adb -s <SERIAL> shell appops set com.timeprice.app GET_USAGE_STATS allow
    adb -s <SERIAL> shell appops get com.timeprice.app GET_USAGE_STATS

也可由用户在系统“使用情况访问”页面手动开启时价。重新进入应用（onResume 会刷新权限）后设置/服务页应显示已允许；将自有 QA 夹具（或受控可识别商品页）切到前台并保持，等两次一致确认写入历史：新记录 sourceApp 应是该前台应用的用户可识别标签（QA 夹具如可解析则为夹具标签），或 Android 包可见性受限时使用真实包名；不能是“来源未授权/旧占位”，不能是测试仪/时价自身（除非提交时实际前台确实是时价）。可用 `dumpsys activity activities` 的 topResumedActivity 交叉核对实际包名。

历史界面卡片显示“时间 · 来源”。可在 USB debug 包用 `run-as` 查看 `databases/timeprice.db` 的 `recognition_history.source_app`；也可以用系统受控查询夹具，不改正式应用数据库实现。授权只作为记录来源查询条件，不能成为开启悬浮窗或截屏的新增前置；关闭该授权后应仍能正常进入识别流程。

### 3.3 撤回与升级

    adb -s <SERIAL> shell appops set com.timeprice.app GET_USAGE_STATS default
    adb -s <SERIAL> shell appops set com.timeprice.app GET_USAGE_STATS ignore

默认/拒绝后新写记录应回到“来源未授权”，不能继续缓存的旧应用名（实现每次确认写入时重新判断）。从 v0.1.0 覆盖升级到 v0.1.1 的既有历史属于数据库 v1；升级后旧行应标“来源未记录（旧版）”，之后新行使用新逻辑。先备份旧测试数据以保留升级证据。

## 4. BUG-F-001..003：价格解析回归

无需真机即可直接对 v0.1.1 编译类复跑原 QA FunctionalHarness/AdversarialProbe；工程师复跑副本已保存为 R1_DOMAIN_HARNESS_OUTPUT.txt、R1_ADVERSARIAL_OUTPUT.txt（只读源，不替换 QA 自己的证据）。新增 JUnit 汇总见 R1_JUNIT_SUMMARY.txt。重点预期：

- 同一 OCR block：¥680 运费¥12 优惠券¥50、到手价¥680 运费¥12、¥680 已售1000+、¥680 优惠券¥50、¥680 领券、¥680 满300减50 → PRICE 680；原价/运费独立 block 规则仍排除负向金额。
- -¥50、-￥50、优惠 -¥50、-680元、省680元、优惠680元 → NO_PRICE/null，绝不出工作时间和历史。
- ¥12.345、¥12.999、¥1,23、¥680.000 → NO_PRICE/null，不取 12.34/12.99/1/680.00 前缀；合法 12.34、12.99、1,234、680.00 继续接受。
- 真机实时 OCR/历史端到端仍需设备恢复后独立验证，工程师没有用领域夹具冒充 UI 或购物 App 实测。

## 5. 回传内容

请独立测试记录：固定 APK SHA-256、测试设备/系统、用例编号、步骤/实际/预期、截图或 UI 树/命令输出。若发现仍失败，附具体 OCR 原文与期望候选（不要只写“识别不对”），由项目经理重新开缺陷单；工程师不得自行修改或删除 QA 报告与证据。
