$ErrorActionPreference = "Continue"
$adb = "D:\SDK\platform-tools\adb.exe"
$s = "J866Z20CQ61128000087"
$ev = "docs\qa\evidence\D-v0.1.1"
& $adb -s $s shell input swipe 640 650 640 240 450
Start-Sleep -Milliseconds 650
& $adb -s $s shell input tap 1210 222
Start-Sleep -Milliseconds 700
& $adb -s $s exec-out screencap -p > "$ev\27-disclosure-clean-first.png"
$env:PYTHONIOENCODING = "utf-8"
& "qa\.ocr-venv\Scripts\python.exe" "qa\device\ocr_image.py" "$ev\27-disclosure-clean-first.png" 2>&1 |
    Select-String -Pattern "开启自动识别前|暂不开启|了解，继续|悬浮窗：|屏幕捕获：|通知：" |
    ForEach-Object { $_.Line }
Write-Output "PRESS BACK TO CANCEL"
& $adb -s $s shell input keyevent KEYCODE_BACK
Start-Sleep -Milliseconds 700
& $adb -s $s exec-out screencap -p > "$ev\27-disclosure-cancelled.png"
& "qa\.ocr-venv\Scripts\python.exe" "qa\device\ocr_image.py" "$ev\27-disclosure-cancelled.png" 2>&1 |
    Tee-Object -FilePath "$ev\27-disclosure-cancelled-ocr.txt" |
    Select-String -Pattern "开启自动识别前|暂不开启|了解，继续|未开启|自动识别已停止|未显示" |
    ForEach-Object { $_.Line }
Write-Output "STATE"
& $adb -s $s shell "run-as com.timeprice.app cat shared_prefs/timeprice_preferences.xml | grep -E 'permission_disclosure_accepted|auto_recognition|recognition_status|recognition_message|overlay_attached|notification_asked'; dumpsys activity services com.timeprice.app | grep -E 'ServiceRecord|isForeground' | head -4; dumpsys window | grep -E 'mCurrentFocus' | head -1" 2>&1 |
    Tee-Object -FilePath "$ev\27-state-after-back-cancel.txt"

