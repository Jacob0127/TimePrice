# v0.1.3 R3 独立设备回归指引

固定包：artifacts/TimePrice-v0.1.3-debug.apk；哈希与提交见 R3_APK_HASH.txt。以下为工程师建议，不替代独立测试报告，不修改任何 docs/qa 证据。

## BUG-D-204 受保护/近全黑页面

1. 从已确认正常商品价（例如680）进入夹具“禁止截屏”FLAG_SECURE页面；保持页面稳定。预期首次近黑采样先清除旧价/去抖并显示检查态，不立即误停；连续3次采样（默认约4.5秒）后停止 MediaProjection、停止 OCR/OCR提交，状态ERROR且前台警示服务仍存活，卡片显示“当前页面不允许截屏，已停止识别”，通知标题“时价已停止识别”并说明原因，历史不新增，dumpsys media_projection 不再有活跃投影/VirtualDisplay。
2. 停留20秒：无新OCR/价格/历史，通知与卡片提示持续；必须由用户回应用点“重新开启识别”/重新走系统同意后才恢复，切换回正常页面不会自动绕过停止态。
3. 点击通知/服务页“停止”：警示卡移除、服务/通知/投影全部释放，状态IDLE。
4. 对照正常浅色空白页、正常深色购物页/深色主题：不得触发禁止截屏停止；识别可显示“暂未识别到价格”但服务保持正常RUNNING，可随后识别正价。单次暗色过渡帧也不得停止。
5. 证据可同时引用 R3_SECURE_SCREENSHOT_ANALYSIS.txt：对QA实际65/66截图遮罩悬浮卡区域后，均值0.969、brightFraction0.00318、edgeFraction0.00383，连续第1/2次不停止，第3次判定停止；合成单测见 ProtectedFrameDetectorTest。

## BUG-D-205 锁屏/灭屏隐私

1. 正常识别显示价格/工时或正在识别时，熄灭屏幕或锁屏（PIN）。预期立即：悬浮卡 detach，不出现在锁屏/PIN键盘上；旧activePrice/activeProduct/activeWorkMinutes清空，去抖与受保护帧计数重置；通知标题“时价已暂停 · 屏幕已锁定”，正文“屏幕已锁定 · 识别已暂停，悬浮卡片已隐藏”，仅保留停止动作；无OCR/历史新增。可用prefs、dumpsys window/activity services、run-as DB核对。
2. 仅亮屏但尚未解锁（如显示PIN）仍保持隐藏/暂停，不因ACTION_SCREEN_ON提前恢复。
3. 解锁且MediaProjection会话仍有效：自动恢复RUNNING并重新确认当前页面，不能沿用锁屏前价格；卡片回到原保存位置并先显示重新确认/等待状态；若当前为时价自身前台，仍显示自身前台等待提示，不OCR首页。
4. 若锁屏前用户已手动暂停：解锁后保持PAUSED并显示暂停卡（若原先可见），不得自动扫描；通知手动恢复后才扫描。
5. 若锁屏前处于“禁止截屏已停止”ERROR：解锁后仍为ERROR警示卡，不自动重启投影；用户显式重新开启才恢复。
6. 若系统锁屏期间已发送MediaProjection onStop：走现有释放路径，解锁后不保留僵死服务/卡片，需重新开启并系统授权。
7. 动态接收器为ACTION_SCREEN_OFF/ON/USER_PRESENT + RECEIVER_NOT_EXPORTED；帧循环每250ms用PowerManager.isInteractive/KeyguardManager isDeviceLocked/isKeyguardLocked防御。纯状态测试见 LockStateTrackerTest。工程师未在最终包上做真机长测，以上由独立设备测试确认。

## BUG-D-206 静止页面历史重复

1. 开启历史，停在夹具普通商品680静止页至少60秒（覆盖多个旧约18秒周期与状态栏分钟变化）。预期历史只新增1条（price680/minutes598/真实来源或来源未授权），active_price保持680，不因卡片“识别中→结果”、状态栏时钟或微小变化反复写库。可用sqlite查询COUNT/rows并对比prefs与时间戳。
2. 在同一页面改变授权/撤销使用情况访问：不因来源字段改变重复新增同一稳定页面；下一真实确认事件才可使用新来源。
3. 真实换到不同商品页（包括同价但商品名不同或缺失）：新页面确认后应新增一次；同页价格/商品身份确认变化也允许新记录。仅小范围画面动画或单次误读/恢复不应刷重复。
4. 手动暂停后继续/从时价自身回到外部页面视为新确认会话，可在新确认后写一次，但持续稳定运行不得再重复。
5. 实现：采样前先黑掉悬浮卡与顶部4.5%状态栏；大范围布局变化推进pageRevision；HistoryWriteGate(pageRevision, 确认价格+商品名)不依赖短时间窗。纯测试见 HistoryWriteGateTest 与 LumaChangeDetectorTest 新增major/minor用例。实际真机数据库增长仍需设备回归。

## BUG-F-009 横屏商品名

工程师已用 QA R3FixtureProbe 对最终clean类原样复跑：1280×800 41/45均为PRICE680、productName=静音保温杯，48为UNCERTAIN；显式会员价+商品名称返回168且静音保温杯；R3探针8/8。见 R3_FIXTURE_PROBE_OUTPUT.txt。真机输出仍需设备R3确认。
