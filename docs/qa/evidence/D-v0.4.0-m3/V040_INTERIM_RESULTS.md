# v0.4.0 在 M3 的阶段性实测（非最终验收）

- 固定包：TimePrice-v0.4.0-debug.apk，57,221,968B，SHA-256 2055ac…9e2a；设备包0.4.0/code9；证据00-25前缀。
- PASS：M3全新安装；真实UI填写月薪5000、日12h、大小周23.83天；新装默认prefer_in_place_overlay=true、preference_version4；历史默认关。
- PASS：首次开启两级说明清晰；未授权无障碍时选择先用旁注，系统整屏授权后夹具普通页6秒内 active_price680/active_minutes2333，prefs明确“旁注模式不遮挡原价（价格读取未授权）”；截图18原¥680完整可见，OCR旁注38时53分/状态球已转换38时53分。
- PASS：服务页停止后 auto=false、IDLE、overlay_attached=false、MediaProjection=null、服务无残留；停止状态只启用自有PriceAccessibilityReader成功绑定（23记录）。
- 未完成：停旧服务重启后尚未选择v0.4.0整屏确认，未测原位覆盖、680→100、不明确和其余生命周期；PM随后冻结v0.4.1，故停止v0.4.0测试，不把未完成项写成PASS/FAIL。v0.4.1另建证据，M3无需要保留的用户数据但保留迁移设置。
