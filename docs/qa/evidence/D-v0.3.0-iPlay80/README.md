# P03 iPlay80 旧 v0.3.0 用户反馈定向复现记录

- 时间：2026-12-23（设备时钟显示东八区晚间）；性质：**旧包复现证据，不是 v0.4.0 验收**。
- 设备：仅 P03D205093812428（iPlay80/T1057，Android17/API37，800×1280，density160）。未向 M3/J30 发命令，未提交 git。
- 包：用户实际使用 com.timeprice.app 0.3.0/code8；夹具 1.0/code1。默认无障碍 OFF、历史 OFF，用户原工资5000/12h/23.83天/大小周。未清数据、未卸载。

## 只读基线

- preclean/timeprice_preferences.xml：1455B，SHA-256 324e2ed3d4f409661632f0a5322ab947feeee9e95e375b98b055535dea1fa857。
- preclean/timeprice.db：20480B，SHA-256 b1620ed3ecb4fa54beb0ad358ffd6c3b142747d046b663d82ae83c33467efa68；sqlite integrity_check=ok，recognition_history=0。
- 旧设置含 auto_recognition=false、recognition_status=IDLE、foreground_alive=false、overlay_attached=false；原屏超时60000ms。

## 实测时间线

1. 02-v030-home.png/OCR：时价首页正在显示原设置。点击既有自动识别开关后进入系统“要与时价共享屏幕吗”弹窗；先用下拉框选“共享整个屏幕”，再点“共享屏幕”。各阶段的只读 prefs/dumpsys 回读整理于 OBSERVATION_STATE_TIMELINE.txt（原始截图/OCR文件未改写）。
2. 10-service-started-own.png 与 OBSERVATION_STATE_TIMELINE.txt：RUNNING、foreground_alive=true、auto_recognition=true、active_price空，前台自保护；dumpsys media_projection 为 com.timeprice.app TYPE_SCREEN_CAPTURE。
3. 切夹具普通页约3秒：11-normal680-3s.png/OCR，active_price=680.0、active_minutes=2333；原“到手价：¥680”可见，右侧OCR“38小时53分”，底部球“已转换/38小时53分”。无障碍未开，因此这不是原位盖住。
4. 设备02:00:56点击夹具“低价商品”：
   - 12-after-680-to-low100-2s.png/OCR：页面为“场景B·低价商品 / 到手价：¥100”，球“正在识别”；只读 RUNNING、active_price空、overlay_attached=false、消息“正在检查当前画面”。
   - 13-after-680-to-low100-8s.png/OCR：同样清楚¥100，球“未识别到价格”；只读消息“暂未识别到可靠价格”、active_price空、active_minutes=-1。
   - 14-low100-late.png：设备时钟02:02:29（点击后约93秒）只读仍无active_price、active_minutes=-1、消息“暂未识别到可靠价格”，RUNNING。旧 v0.3.0 对普通680→低价100持续漏识别，非仅首帧延迟。
5. 设备02:02:49点击“不明确页”：
   - 15-unclear-after3s.png/OCR：清晰显示活动价¥199、会员价¥168、原价¥299，球“确认价格中”；只读消息“正在确认价格，请保持页面稳定”，active_price空。
   - 16-unclear-after15s.png/OCR：设备时钟02:03:22（约33秒）只读消息“多个价格无法确定，暂不换算”，球“多个价格待确认”，active_price空、active_minutes=-1；未选199/168，未出现工时。
   - 17-unclear-ball-tapped.png/OCR：点球后回到时价首页，首页自保护/服务仍RUNNING；未观察到199/168候选详单。该行为说明旧包最终有专用状态但等待偏长，详情不足以验证v0.4要求。
6. 18-observation-history.db：观察结束历史仍0行（history_enabled=false），未产生歧义/低价历史记录。

## 恢复与设备清理

在用户原有数据备份基础上，用时价自身只读备份恢复并经 run-as 写回；临时 push 文件已删。观察后重新拉取 19-restored-prefs.xml 与 19-restored.db，SHA-256分别与 preclean 完全相同；DB integrity_check=ok、recognition_history=0。设备端只读确认 screen_off_timeout=60000、enabled_accessibility_services为空、accessibility_enabled=0、MediaProjection=null、com.timeprice.app服务无记录。测试期间曾把系统屏超时临时设600000ms以跨过60秒自动休眠取消授权，已恢复60000ms。未改无障碍。夹具数据未清，未触碰其他个人应用。

结论：旧 v0.3.0 在 P03 可复现“先680再低价100后持续未识别”；不明确页约33秒才显示“多个价格待确认”，详情未列候选。两者只作 v0.4.0 工程优先级参考，待 PM 交付固定 v0.4.0 APK 后另建 D-v0.4.0-iPlay80 证据目录验收。
