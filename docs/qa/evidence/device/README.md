# CMF 设备证据状态说明

被测设备 serial：J30Z30CQ611150000077（CMF / comtek_premium / Android 17 API 37）。所有交互命令均显式使用该 serial；未对 M3 J866Z20CQ61128000087 执行安装或 UI 操作。

## 有效证据

- 10-clean-uninstall.txt：卸载仅 com.timeprice.app 输出 Success。
- 10-clean-install.txt：安装 artifacts/TimePrice-v0.1.0-debug.apk 输出 Success。
- 10-clean-first-launch.txt：卸载重装后的冷启动 Status ok、LaunchStatus COLD、Activity com.timeprice.app/.MainActivity、TotalTime 2576ms。
- 10-clean-onboarding.png / 10-clean-onboarding.xml：该次启动截图与 UI 树，可见“时价 / TIMEPRICE / 先认识一下你的时间 / 关于你 / 必填 / 计算方式 / 按月薪换算 / 直接填时薪”等首次引导内容。仅用于 F-VALID-001 与 F-APK-008 的干净启动证据。

## 有效但较早的干净重测

- 02-fresh-retry.png / 02-fresh-retry.xml、fresh-data-retry.txt、launch-fresh-retry.txt、prefs-after-clear.txt、prefs-after-launch.txt：之前 pm clear 后为空偏好目录并显示引导。该轮后来与其他窗口操作发生时间重叠，因此报告的主要首次启动证据采用上节卸载重装记录；02 仅作旁证。

## 无效或仅作环境证据，禁止据此判产品缺陷

- 01-onboarding.png / 01-onboarding.xml：首次尝试截图显示 ¥17.48 首页与历史残留数据，和紧随其后的干净重测矛盾。后续确认存在并发窗口操作，标记 INVALID/ENV_CONFLICT，不据此判首次引导失败。
- 03-onboarding-scrolled.xml：预期滚动引导却出现别人输入的试算 3000/首页，标记 INVALID/ENV_CONFLICT。
- 11-portrait-onboarding.png、11-portrait-onboarding.xml 缺失及后续 portrait 文件：拍照/旋转期间系统宿主 com.rokol.business.pad 抢占前台，无法确认稳定归属；相关截图/UI 树不予作为产品证据，保留原始文件仅用于排障。11-preview.jpg 只是原始截图的缩小副本。
- ENV_FOCUS_EVIDENCE.txt：只读记录 CMF 时间、型号、Activity 栈和进程。Focus 是 com.rokol.business.pad/.ui.main.MainActivity；com.timeprice.app 进程 7310 仍存在。设备时钟与主机不同步（主机记录包含 host local_time，adb date 约落后 32 分钟），以实际 serial 与栈记录为准。

## 阻塞结论

CMF 可安装并冷启动固定 APK，首次引导可见；系统自带 business.pad 持续抢占前台且 uiautomator 导出随后退出 137/Broken pipe。项目经理判定这是设备环境干扰，不是产品缺陷。所有依赖稳定 UI 录入、导航、持久化、MediaProjection/悬浮窗交互的历史/服务/真机 OCR 项均标记 BLOCKED，未以源码推断代替实测 PASS。

