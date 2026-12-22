# 无效或不可采信的阶段证据

以下为环境或前置状态问题，不属于产品 PASS/FAIL：

- D01-first-launch.xml：uiautomator dump 未生成文件，文本仅 adb cat 错误；不用于判定。
- D02-empty-submit.png/.txt/.json：首次试验中点击保存位置后的画面与干净首开/本次输入不一致，且随后正式 pm clear 重现干净首开，该试验来源不可确认；不用于空校验 PASS/FAIL。
- D05-overlay-denied-return.png：M3 掉线导致 screencap 未返回数据，0 字节。
- D05-overlay-denied-return-ocr.txt/.json：对 0 字节截图运行 OCR 的异常，不是产品 OCR 输出。
- D05-denied-status.txt：包含 adb device not found 的环境输出，无服务状态内容。
- D05-overlay-settings.png/.txt/.json、D05-overlay-entry-focus.txt 本身有效，证明 M3 系统禁用上层显示并阻止后续授权；不算产品失败。

权威有效证据及解释见 ../DEVICE_PRIVACY_TEST_REPORT.md。

