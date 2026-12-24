# v0.4.0 P03 回归中断记录（非最终报告）

- 固定包已核验：TimePrice-v0.4.0-debug.apk，57,221,968 bytes，SHA-256 2055ac32844a2da008e3e99b27a5c92170c8c2a6f6078e6c13661fd545609e2a，v2 true/1 debug signer a17a5fb…285；设备已安装0.4.0/versionCode9。
- 开始时用户prefs/DB设备端hash与PM原始备份一致：prefs 324e2ed3…fa857、DB b1620ed3…efa68。
- 首次冷启迁移 PASS：新增 prefer_in_place_overlay=true、preference_version=4，原工资5000/12h/23.83天、历史关、球坐标等保留。UI显示“金额标注·旁注回退（价格读取未授权）”。
- 未开无障碍：首次开启出现 v0.4 专用说明“让原位覆盖持续识别新价格”，解释遮住后OCR看不到底价、系统价格读取范围、拒绝旁注回退；选择“先用旁注”后系统整屏授权成功。普通¥680约5秒确认 active_price=680、active_minutes=2333；截图07 OCR仍见完整“到手价：¥680”，旁注“38时53分”，球“已转换/38时53分”，prefs消息明确“旁注模式不遮挡原价（价格读取未授权）”。此项 PASS。
- 随后按PM授权用 secure 设置临时启用且仅启用 com.timeprice.app/com.timeprice.app.recognition.PriceAccessibilityReader。08记录 Enabled services 含该组件、accessibility_enabled=1；之后 dumpsys activity services 确认 PriceAccessibilityReader 已绑定，ScreenCaptureService仍运行。

设备侧 USB/ADB 在授权后多次变为 device not found，两次短暂恢复。第一次恢复期间：

- 中间态09截图是低价页“到手价：¥100”，原价仍可见，球“未识别到价格”；同一时刻只读曾为 active_price空、active_minutes=-1。前一次prefs仍残留切换前680旁注消息，说明这是**运行中直接启用无障碍后的中间态**，没有按已授权状态干净重启识别，不能作为v0.4最终FAIL或PASS。
- 之后只读状态变为“正在检查当前画面”、active_price空、overlay_attached=false；准备继续等待截图时设备再次消失。连续约48秒 serial-scoped get-state 均无设备返回。
- 该中断之前未取得“无障碍已授权状态下重启后的普通680原位覆盖”证据；因此核心C/D/E尚未判定。不能把中间态写为缺陷已确认，也不能写为通过。

当前未完成清理（ADB离线，无法执行）：screen_off_timeout=600000ms（原60000）；accessibility_enabled=1且仅启用自有PriceAccessibilityReader（原为空/0）；v0.4时价服务/MediaProjection在最后可见时仍运行；用户prefs已由应用迁移并写入运行时状态，DB原hash尚未改动/历史仍关。PM原始备份在 .temp/user-device-backup-P03D205093812428/，测试侧原始备份在 docs/qa/evidence/D-v0.3.0-iPlay80/preclean/。连接恢复后必须：恢复原屏超时/无障碍，停止自有服务，最终按原始备份恢复用户prefs/DB并核对hash，然后才可继续或交付。
